package io.github.adrianovictorn.controlerh;

import io.github.adrianovictorn.controlerh.cnab.CnabTeste;
import io.github.adrianovictorn.controlerh.folha.ResumoPdfTeste;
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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fluxo completo pela API: importar resumo → importar retorno → consultar conciliação.
 * Cada teste roda em transação desfeita ao final. Usa um ADMIN simulado; login real e matriz de
 * permissões são testados em {@link SegurancaTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
@WithMockUser(username = "admin", roles = "ADMIN")
class ApiFluxoTest {

    private static final Path DOCS_REF = Path.of(System.getProperty("docs.ref.dir", "../docs_ref"));

    @Autowired MockMvc mvc;

    @Test
    void fluxoCompletoComOsArquivosReais() throws Exception {
        assumeTrue(Files.isDirectory(DOCS_REF), "docs_ref ausente");

        upload("/api/importacoes/resumo", "RESUMO CENTRO DE CUSTO EFETIVO.pdf").andExpect(status().isCreated())
                .andExpect(jsonPath("$.lancamentos").value(126));
        upload("/api/importacoes/resumo", "RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf").andExpect(status().isCreated())
                .andExpect(jsonPath("$.lancamentos").value(91))
                .andExpect(jsonPath("$.conciliacao.pendentes").value(217));

        upload("/api/importacoes/retorno", "FP291001 EFETIVO..txt").andExpect(status().isCreated())
                .andExpect(jsonPath("$.competencia").value("2026-10"))
                .andExpect(jsonPath("$.dataCredito").value("2026-10-29"))
                .andExpect(jsonPath("$.registros").value(217))
                .andExpect(jsonPath("$.valorTotal").value(661757.75))
                .andExpect(jsonPath("$.codigosDesconhecidos").isEmpty())
                .andExpect(jsonPath("$.conciliacao.pagos").value(217))
                .andExpect(jsonPath("$.conciliacao.divergentes").value(0));

        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totais.itens").value(217))
                .andExpect(jsonPath("$.totais.pagos").value(217))
                .andExpect(jsonPath("$.totais.valorPago").value(661757.75))
                .andExpect(jsonPath("$.totais.valorPrevisto").value(661757.75))
                // ADMIN: agência e conta completas.
                .andExpect(jsonPath("$.itens[*].conta", everyItem(matchesPattern("\\d{7}-\\w"))))
                .andExpect(jsonPath("$.itens[*].agencia", everyItem(matchesPattern("\\d{4,5}"))))
                // As 5 matrículas de 7 dígitos casaram com o retorno truncado e estão pagas.
                .andExpect(jsonPath("$.itens[?(@.matricula =~ /\\d{7}/)].status", org.hamcrest.Matchers.contains(
                        "PAGO", "PAGO", "PAGO", "PAGO", "PAGO")))
                // Conta em nome de terceiro: pago, mas sinalizado.
                .andExpect(jsonPath("$.itens[?(@.alertaNome == true)].status", everyItem(matchesPattern("PAGO"))))
                .andExpect(jsonPath("$.itens[?(@.alertaNome == false)].nomeFavorecido", everyItem(org.hamcrest.Matchers.nullValue())));

        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10").param("status", "DIVERGENTE"))
                .andExpect(jsonPath("$.itens").isEmpty());
        mvc.perform(get("/api/conciliacao/competencias")).andExpect(jsonPath("$[0]").value("2026-10"));
        mvc.perform(get("/api/centros-custo")).andExpect(jsonPath("$.length()").value(16));
        mvc.perform(get("/api/servidores").param("size", "500")).andExpect(jsonPath("$.page.totalElements").value(217));

        mvc.perform(get("/api/importacoes"))
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].tipo").value("RETORNO_BANCARIO"))
                .andExpect(jsonPath("$.content[0].qtdPagos").value(217))
                .andExpect(jsonPath("$.content[0].qtdDivergencias").value(0));

        // Reenvio do mesmo retorno e envio da remessa por engano.
        upload("/api/importacoes/retorno", "FP291001 EFETIVO..txt").andExpect(status().isConflict())
                .andExpect(jsonPath("$.importacaoId").isNumber());
        upload("/api/importacoes/retorno", "BRADEFETIVO.txt").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("REMESSA")));
    }

    @Test
    void divergenciasEReclassificacaoDeCodigoDeOcorrencia() throws Exception {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "FUNDEB 30% FUNDAMENTAL I")
                .linha("11", "SERVIDOR PAGO", "110.00", "10.00")
                .linha("21", "SERVIDOR VALOR ERRADO", "220.00", "20.00")
                .linha("31", "SERVIDOR REJEITADO", "330.00", "30.00")
                .linha("41", "SERVIDOR SEM CREDITO", "440.00", "40.00");
        enviar("/api/importacoes/resumo", "resumo.pdf", bytes(pdf.stream())).andExpect(status().isCreated());

        CnabTeste retorno = CnabTeste.retorno()
                .detalhe("000011", "SERVIDOR PAGO", "100.00", "00000000")
                .detalhe("000021", "SERVIDOR VALOR ERRADO", "150.00", "00000000")
                .detalhe("000031", "SERVIDOR REJEITADO", "300.00", "BD000000")
                .detalhe("999999", "PESSOA SEM CADASTRO", "50.00", "00000000");
        enviar("/api/importacoes/retorno", "retorno.ret", bytes(retorno.stream())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigosDesconhecidos[0]").value("BD"))
                .andExpect(jsonPath("$.conciliacao.pagos").value(1))
                .andExpect(jsonPath("$.conciliacao.pendentes").value(1))
                .andExpect(jsonPath("$.conciliacao.divergentes").value(3));

        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10"))
                .andExpect(jsonPath("$.itens[?(@.matricula == '11')].status").value("PAGO"))
                .andExpect(jsonPath("$.itens[?(@.matricula == '21')].motivo").value("VALOR_DIVERGENTE"))
                .andExpect(jsonPath("$.itens[?(@.matricula == '31')].status").value("PENDENTE"))
                .andExpect(jsonPath("$.itens[?(@.matricula == '41')].motivo").value("SEM_RETORNO"))
                .andExpect(jsonPath("$.itens[?(@.matriculaBanco == '999999')].motivo").value("SEM_CADASTRO"))
                .andExpect(jsonPath("$.itens[?(@.matriculaBanco == '999999')].nomeFavorecido").value("PESSOA SEM CADASTRO"))
                .andExpect(jsonPath("$.itens[?(@.matricula == '11')].nomeFavorecido").value(hasItem(org.hamcrest.Matchers.nullValue())));

        // O ADMIN cadastra o código BD como rejeição: o crédito já importado é reclassificado.
        mvc.perform(put("/api/codigos-ocorrencia/237/bd").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"descricao": "Conta inexistente (teste)", "resultado": "REJEITADO", "confirmado": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo.codigo").value("BD"))
                .andExpect(jsonPath("$.creditosReclassificados").value(1))
                .andExpect(jsonPath("$.competenciasRecalculadas[0]").value("2026-10"));

        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10").param("status", "REJEITADO"))
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].matricula").value("31"))
                .andExpect(jsonPath("$.itens[0].codigosOcorrencia[0]").value("BD"))
                .andExpect(jsonPath("$.totais.valorRejeitado").value(300.00));
    }

    /** Reproduz o problema relatado no teste manual: retorno de outubro enviado com a competência de novembro. */
    @Test
    void competenciaDoRetornoEConferidaContraAFolha() throws Exception {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "FUNDEB 30% FUNDAMENTAL I").linha("11", "SERVIDOR A", "110.00", "10.00").linha("21", "SERVIDOR B", "220.00", "20.00");
        byte[] retorno = bytes(CnabTeste.retorno()
                .detalhe("000011", "SERVIDOR A", "100.00", "00000000")
                .detalhe("000021", "SERVIDOR B", "200.00", "00000000").stream());

        // Sem resumo importado e sem competência: pede o resumo primeiro.
        enviar("/api/importacoes/retorno", "retorno.ret", retorno).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("Importe primeiro o resumo")));

        enviar("/api/importacoes/resumo", "resumo.pdf", bytes(pdf.stream())).andExpect(status().isCreated());

        // Competência que contradiz a folha: recusada, indicando a correta.
        mvc.perform(multipart("/api/importacoes/retorno").file(new MockMultipartFile("arquivo", "retorno.ret",
                        MediaType.APPLICATION_OCTET_STREAM_VALUE, retorno)).param("competencia", "2026-11").with(csrf()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("usar 10/2026")));

        // Em branco: usa a folha correspondente e cruza tudo.
        enviar("/api/importacoes/retorno", "retorno.ret", retorno).andExpect(status().isCreated())
                .andExpect(jsonPath("$.competencia").value("2026-10"))
                .andExpect(jsonPath("$.criterioCompetencia", containsString("2 de 2")))
                .andExpect(jsonPath("$.conciliacao.pagos").value(2));
        mvc.perform(get("/api/conciliacao/competencias")).andExpect(jsonPath("$.length()").value(1));
    }

    /** Retorno com competência informada antes do resumo: quando o resumo chega, o retorno passa a cruzar. */
    @Test
    void resumoImportadoDepoisReconciliaORetornoJaImportado() throws Exception {
        byte[] retorno = bytes(CnabTeste.retorno().detalhe("000011", "SERVIDOR A", "100.00", "00000000").stream());
        mvc.perform(multipart("/api/importacoes/retorno").file(new MockMultipartFile("arquivo", "retorno.ret",
                        MediaType.APPLICATION_OCTET_STREAM_VALUE, retorno)).param("competencia", "2026-10").with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conciliacao.divergentes").value(1)); // sem cadastro ainda

        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "FUNDEB 30% FUNDAMENTAL I").linha("11", "SERVIDOR A", "110.00", "10.00");
        enviar("/api/importacoes/resumo", "resumo.pdf", bytes(pdf.stream())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.conciliacao.pagos").value(1));

        mvc.perform(get("/api/conciliacao").param("competencia", "2026-10"))
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].status").value("PAGO"))
                .andExpect(jsonPath("$.itens[0].centroCusto.codigo").value(58));
    }

    @Test
    void cadastroDeCentroDeCustoEServidor() throws Exception {
        String cc = mvc.perform(post("/api/centros-custo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\": 901, \"descricao\": \"CENTRO TESTE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(true))
                .andReturn().getResponse().getContentAsString();
        String ccId = cc.replaceAll(".*\"id\":(\\d+).*", "$1");

        mvc.perform(post("/api/centros-custo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\": 901, \"descricao\": \"DUPLICADO\"}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/centros-custo").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\": -1, \"descricao\": \"\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/servidores").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\": \"9001\", \"nome\": \"TESTE\", \"cpf\": \"111.111.111-11\", \"centroCustoId\": " + ccId + "}"))
                .andExpect(status().isBadRequest());

        // CPF fictício com dígitos verificadores válidos.
        mvc.perform(post("/api/servidores").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\": \"0001754999\", \"nome\": \"SERVIDOR TESTE\", \"cpf\": \"529.982.247-25\", \"centroCustoId\": " + ccId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.matricula").value("1754999"))
                .andExpect(jsonPath("$.matriculaBanco").value("754999"))
                .andExpect(jsonPath("$.cpf").value("***.***.247-**"))
                .andExpect(jsonPath("$.centroCusto.codigo").value(901));

        // Edição sem CPF mantém o atual (a tela só conhece o valor mascarado); removerCpf apaga.
        String servidorId = mvc.perform(get("/api/servidores").param("busca", "1754999"))
                .andReturn().getResponse().getContentAsString().replaceAll("(?s).*?\"id\":(\\d+).*", "$1");
        mvc.perform(put("/api/servidores/" + servidorId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\": \"1754999\", \"nome\": \"SERVIDOR TESTE EDITADO\", \"centroCustoId\": " + ccId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpf").value("***.***.247-**"));
        mvc.perform(put("/api/servidores/" + servidorId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\": \"1754999\", \"nome\": \"SERVIDOR TESTE EDITADO\", \"centroCustoId\": " + ccId + ", \"removerCpf\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpf").doesNotExist());
        mvc.perform(put("/api/servidores/" + servidorId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\": \"1754999\", \"nome\": \"SERVIDOR TESTE\", \"cpf\": \"529.982.247-25\", \"centroCustoId\": " + ccId + "}"))
                .andExpect(status().isOk());

        // CPF duplicado: recusado antes de chegar ao banco e sem repetir os dígitos na resposta.
        mvc.perform(post("/api/servidores").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\": \"9002\", \"nome\": \"OUTRO\", \"cpf\": \"52998224725\", \"centroCustoId\": " + ccId + "}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("o CPF informado já pertence a outro servidor"));

        mvc.perform(get("/api/servidores").param("busca", "servidor teste"))
                .andExpect(jsonPath("$.content[0].matricula").value("1754999"));
        mvc.perform(get("/api/servidores").param("busca", "01754999"))
                .andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/servidores/999999999")).andExpect(status().isNotFound());
        mvc.perform(post("/api/servidores").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\": \"1\", \"nome\": \"X\", \"centroCustoId\": 999999999}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void arquivoVazioERecusado() throws Exception {
        enviar("/api/importacoes/retorno", "vazio.ret", new byte[0]).andExpect(status().isBadRequest());
    }

    private ResultActions upload(String url, String arquivoReal) throws Exception {
        return enviar(url, arquivoReal, Files.readAllBytes(DOCS_REF.resolve(arquivoReal)));
    }

    private ResultActions enviar(String url, String nome, byte[] conteudo) throws Exception {
        return mvc.perform(multipart(url).file(new MockMultipartFile("arquivo", nome, MediaType.APPLICATION_OCTET_STREAM_VALUE, conteudo))
                .with(csrf()));
    }

    private static byte[] bytes(InputStream in) throws IOException {
        try (in) {
            return in.readAllBytes();
        }
    }
}
