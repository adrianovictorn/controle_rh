package io.github.adrianovictorn.controlerh;

import io.github.adrianovictorn.controlerh.cnab.CnabTeste;
import io.github.adrianovictorn.controlerh.folha.ResumoPdfTeste;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.servidor.ServidorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Vida do servidor entre competências (transferência, desligamento, retorno), banco de origem do retorno e
 * exclusão de importações. Dados fictícios.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
@WithMockUser(username = "admin", roles = "ADMIN")
class CicloServidorTest {

    private static final String EFETIVO = "2 - Cargo Efetivo";
    private static final String PROFESSOR = "14 - Efetivo Professores";

    @Autowired MockMvc mvc;
    @Autowired ServidorRepository servidores;

    @Test
    void transferenciaAtualizaALotacaoEUmResumoAntigoNaoDesfaz() throws Exception {
        resumo("Outubro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA").andExpect(jsonPath("$.transferencias").isEmpty());

        resumo("Novembro / 2026", EFETIVO, 85, "11", "JOAO DA SILVA")
                .andExpect(jsonPath("$.transferencias", hasSize(1)))
                .andExpect(jsonPath("$.transferencias[0].matricula").value("11"))
                .andExpect(jsonPath("$.transferencias[0].de").value("58 - CENTRO 58"))
                .andExpect(jsonPath("$.transferencias[0].para").value("85 - CENTRO 85"));
        assertThat(servidor("11").getCentroCusto().getCodigo()).isEqualTo(85);

        // Setembro importado depois: grava a folha de setembro, mas a lotação continua a de novembro.
        resumo("Setembro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA").andExpect(jsonPath("$.transferencias").isEmpty());
        assertThat(servidor("11").getCentroCusto().getCodigo()).isEqualTo(85);

        // A conciliação de outubro continua no centro de outubro.
        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10"))
                .andExpect(jsonPath("$.itens[0].centroCusto.codigo").value(58));
    }

    @Test
    void ausenciaNaFolhaDoMesmoRegimePedeConfirmacaoEODesligadoVoltaSeReaparecer() throws Exception {
        resumo("Outubro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA", "21", "MARIA SOUZA");
        resumo("Outubro / 2026", PROFESSOR, 70, "31", "ANA PROFESSORA");

        // Novembro: só o resumo de efetivos, sem a Maria. A professora não conta como ausente.
        resumo("Novembro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA")
                .andExpect(jsonPath("$.possiveisDesligamentos").value(1));
        mvc.perform(get("/api/servidores/ausencias"))
                .andExpect(jsonPath("$[*].matricula", contains("21")))
                .andExpect(jsonPath("$[0].ultimaCompetencia").value("2026-10"))
                .andExpect(jsonPath("$[0].competenciaAusente").value("2026-11"))
                .andExpect(jsonPath("$[0].regime").value(EFETIVO));

        Long maria = servidor("21").getId();
        mvc.perform(post("/api/servidores/" + maria + "/desligamento").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"competencia\":\"2026-11\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false))
                .andExpect(jsonPath("$.desligadoEm").value("2026-11"));
        mvc.perform(get("/api/servidores/ausencias")).andExpect(jsonPath("$").isEmpty());

        // Readmitida em dezembro: o resumo a reativa.
        resumo("Dezembro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA", "21", "MARIA SOUZA")
                .andExpect(jsonPath("$.reativados[*].matricula", contains("21")));
        Servidor s = servidor("21");
        assertThat(s.isAtivo()).isTrue();
        assertThat(s.getDesligadoEm()).isNull();
    }

    @Test
    void servidorQueMudouDeRegimeNaoEAusenteEManterAtivoSilenciaAAusencia() throws Exception {
        resumo("Outubro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA", "21", "MARIA SOUZA");
        resumo("Novembro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA");
        mvc.perform(get("/api/servidores/ausencias")).andExpect(jsonPath("$[*].matricula", contains("21")));

        // Maria passou para a folha de professores em novembro: deixa de ser ausência.
        resumo("Novembro / 2026", PROFESSOR, 70, "21", "MARIA SOUZA");
        mvc.perform(get("/api/servidores/ausencias")).andExpect(jsonPath("$").isEmpty());

        // João some em dezembro, mas está de licença: o ADMIN mantém ativo.
        resumo("Dezembro / 2026", EFETIVO, 58, "41", "OUTRO SERVIDOR");
        Long joao = servidor("11").getId();
        mvc.perform(post("/api/servidores/" + joao + "/manter-ativo").contentType(MediaType.APPLICATION_JSON)
                .content("{\"competencia\":\"2026-12\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/servidores/ausencias")).andExpect(jsonPath("$[*].matricula").value(org.hamcrest.Matchers.not(
                org.hamcrest.Matchers.hasItem("11"))));
        assertThat(servidor("11").isAtivo()).isTrue();
    }

    @Test
    void naoDeixaDesligarAntesDaUltimaFolha() throws Exception {
        resumo("Outubro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA");
        mvc.perform(post("/api/servidores/" + servidor("11").getId() + "/desligamento")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"competencia\":\"2026-10\"}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void retornoInformaOBancoDeOrigemNaImportacaoENoHistorico() throws Exception {
        resumo("Outubro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA");
        retorno().andExpect(jsonPath("$.banco").value("237 - Bradesco"));
        mvc.perform(get("/api/importacoes"))
                .andExpect(jsonPath("$.content[0].tipo").value("RETORNO_BANCARIO"))
                .andExpect(jsonPath("$.content[0].banco").value("237 - Bradesco"))
                .andExpect(jsonPath("$.content[1].regime").value(EFETIVO));
    }

    @Test
    void excluirResumoDevolveALotacaoRecalculaEPermiteImportarDeNovo() throws Exception {
        resumo("Outubro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA");
        byte[] novembro = pdf("Novembro / 2026", EFETIVO, 85, "11", "JOAO DA SILVA");
        Long id = idDa(enviar("/api/importacoes/resumo", novembro));
        assertThat(servidor("11").getCentroCusto().getCodigo()).isEqualTo(85);

        mvc.perform(delete("/api/importacoes/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXCLUIDA"))
                .andExpect(jsonPath("$.excluidaEm").isNotEmpty());
        assertThat(servidor("11").getCentroCusto().getCodigo()).isEqualTo(58);
        mvc.perform(get("/api/conciliacao/competencias")).andExpect(jsonPath("$", contains("2026-10")));

        mvc.perform(delete("/api/importacoes/" + id)).andExpect(status().isUnprocessableContent());
        enviar("/api/importacoes/resumo", novembro).andExpect(status().isCreated()); // mesmo arquivo, de novo
    }

    @Test
    void excluirRetornoApagaOsCreditos() throws Exception {
        resumo("Outubro / 2026", EFETIVO, 58, "11", "JOAO DA SILVA");
        Long id = idDa(retorno());
        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10")).andExpect(jsonPath("$.totais.pagos").value(1));

        mvc.perform(delete("/api/importacoes/" + id)).andExpect(status().isOk());
        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10"))
                .andExpect(jsonPath("$.totais.pagos").value(0))
                .andExpect(jsonPath("$.totais.itens").value(1));
    }

    @Test
    @WithMockUser(username = "operador", roles = "OPERADOR")
    void operadorNaoExcluiImportacaoNemConfirmaDesligamento() throws Exception {
        mvc.perform(delete("/api/importacoes/1")).andExpect(status().isForbidden());
        mvc.perform(post("/api/servidores/1/desligamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"competencia\":\"2026-11\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/servidores/1/manter-ativo").contentType(MediaType.APPLICATION_JSON)
                .content("{\"competencia\":\"2026-11\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/servidores/ausencias")).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------------------------ apoio

    /** Resumo de um centro com pares matrícula/nome; provento 1000, desconto 100. */
    private ResultActions resumo(String competencia, String regime, int centro, String... matriculaENome) throws Exception {
        return enviar("/api/importacoes/resumo", pdf(competencia, regime, centro, matriculaENome))
                .andExpect(status().isCreated());
    }

    private static byte[] pdf(String competencia, String regime, int centro, String... matriculaENome) throws Exception {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo().competencia(competencia).regime(regime);
        ResumoPdfTeste.Pagina pagina = pdf.pagina(centro, "CENTRO " + centro);
        for (int i = 0; i < matriculaENome.length; i += 2) {
            pagina.linha(matriculaENome[i], matriculaENome[i + 1], "1000.00", "100.00");
        }
        return pdf.stream().readAllBytes();
    }

    /** Retorno de outubro pagando a matrícula 11 (900,00). */
    private ResultActions retorno() throws Exception {
        return enviar("/api/importacoes/retorno", CnabTeste.retorno()
                .detalhe("000011", "JOAO DA SILVA", "900.00", "00000000").stream().readAllBytes())
                .andExpect(status().isCreated());
    }

    private ResultActions enviar(String url, byte[] conteudo) throws Exception {
        return mvc.perform(multipart(url).file(new MockMultipartFile("arquivo", "arquivo", "application/octet-stream", conteudo)));
    }

    private static Long idDa(ResultActions r) throws Exception {
        String json = r.andReturn().getResponse().getContentAsString();
        return Long.valueOf(json.replaceAll("(?s).*\"importacaoId\":(\\d+).*", "$1"));
    }

    private Servidor servidor(String matricula) {
        return servidores.findByMatricula(matricula).orElseThrow();
    }
}
