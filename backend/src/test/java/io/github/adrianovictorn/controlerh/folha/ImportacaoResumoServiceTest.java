package io.github.adrianovictorn.controlerh.folha;

import io.github.adrianovictorn.controlerh.TestcontainersConfiguration;
import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.usuario.UsuarioLogado;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCustoRepository;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItem;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItemRepository;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.conciliacao.StatusConciliacao;
import io.github.adrianovictorn.controlerh.servidor.DesligamentoService;
import io.github.adrianovictorn.controlerh.importacao.ArquivoJaImportadoException;
import io.github.adrianovictorn.controlerh.importacao.Importacao;
import io.github.adrianovictorn.controlerh.importacao.ImportacaoRepository;
import io.github.adrianovictorn.controlerh.importacao.ImportacaoRetornoService;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetorno;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetornoRepository;
import io.github.adrianovictorn.controlerh.importacao.RegistroImportacaoRejeitada;
import io.github.adrianovictorn.controlerh.importacao.StatusImportacao;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.servidor.ServidorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, ImportacaoResumoService.class, ImportacaoRetornoService.class,
        ConciliacaoService.class, DesligamentoService.class,
        RegistroImportacaoRejeitada.class, AuditoriaService.class, UsuarioLogado.class})
class ImportacaoResumoServiceTest {

    private static final Path DOCS_REF = Path.of(System.getProperty("docs.ref.dir", "../docs_ref"));
    private static final LocalDate OUTUBRO = LocalDate.of(2026, 10, 1);

    @Autowired ImportacaoResumoService servico;
    @Autowired CentroCustoRepository centros;
    @Autowired ServidorRepository servidores;
    @Autowired LancamentoFolhaRepository lancamentos;
    @Autowired ConciliacaoItemRepository conciliacao;
    @Autowired ImportacaoRepository importacoes;
    @Autowired ImportacaoRetornoService retornos;
    @Autowired OcorrenciaRetornoRepository ocorrencias;

    @Test
    void importaOsDoisResumosReais() throws IOException {
        byte[] efetivo = ler("RESUMO CENTRO DE CUSTO EFETIVO.pdf");
        byte[] professor = ler("RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf");

        ResultadoImportacaoResumo r1 = servico.importar("efetivo.pdf", efetivo, null);
        ResultadoImportacaoResumo r2 = servico.importar("professor.pdf", professor, null);

        assertThat(r1.competencia()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(r1.lancamentos()).isEqualTo(126);
        assertThat(r2.lancamentos()).isEqualTo(91);
        assertThat(r1.servidoresNovos() + r2.servidoresNovos()).isEqualTo(217);
        assertThat(r1.lancamentosSubstituidos() + r2.lancamentosSubstituidos()).isZero();
        assertThat(r1.totalLiquido().add(r2.totalLiquido())).isEqualByComparingTo("661757.75");

        assertThat(centros.count()).isEqualTo(16);
        assertThat(servidores.count()).isEqualTo(217);
        List<LancamentoFolha> folha = lancamentos.findDaCompetencia(OUTUBRO);
        assertThat(folha).hasSize(217);
        assertThat(folha.stream().map(LancamentoFolha::getLiquido).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("661757.75");

        // As 5 matrículas de 7 dígitos ficam prontas para casar com o retorno truncado.
        assertThat(servidores.findAll()).filteredOn(s -> s.getMatricula().length() == 7).hasSize(5)
                .allSatisfy(s -> assertThat(s.getMatriculaBanco()).isEqualTo(s.getMatricula().substring(1)));

        // Sem retorno importado ainda, todos ficam pendentes.
        assertThat(r2.conciliacao().total()).isEqualTo(217);
        assertThat(r2.conciliacao().pendentes()).isEqualTo(217);
        assertThat(conciliacao.filtrar(OUTUBRO, null, StatusConciliacao.PENDENTE)).hasSize(217);
    }

    @Test
    void resumoImportadoDepoisDoRetornoVinculaOsCreditosAosServidores() throws IOException {
        servico.importar("efetivo.pdf", ler("RESUMO CENTRO DE CUSTO EFETIVO.pdf"), null);
        retornos.importar("retorno.txt", ler("FP291001 EFETIVO..txt"), null, null);

        // Na importação do retorno, os 91 professores ainda não estavam cadastrados.
        assertThat(ocorrencias.findDaCompetencia(OUTUBRO)).hasSize(217)
                .filteredOn(o -> o.getServidor() == null).hasSize(91);

        servico.importar("professor.pdf", ler("RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf"), null);

        List<OcorrenciaRetorno> creditos = ocorrencias.findDaCompetencia(OUTUBRO);
        assertThat(creditos).hasSize(217).allSatisfy(o -> {
            assertThat(o.getServidor()).isNotNull();
            assertThat(o.getServidor().getMatriculaBanco()).isEqualTo(o.getMatriculaBanco());
        });
        assertThat(conciliacao.filtrar(OUTUBRO, null, null)).hasSize(217)
                .allSatisfy(i -> assertThat(i.getServidor()).isNotNull());
    }

    @Test
    void mesmoArquivoNaoPodeSerImportadoDuasVezes() {
        byte[] pdf = sintetico("11", "A SILVA", "100.00");
        ResultadoImportacaoResumo r = servico.importar("a.pdf", pdf, null);

        assertThatThrownBy(() -> servico.importar("a-copia.pdf", pdf, null))
                .isInstanceOf(ArquivoJaImportadoException.class)
                .extracting(e -> ((ArquivoJaImportadoException) e).getImportacaoId()).isEqualTo(r.importacaoId());
    }

    @Test
    void resumoCorrigidoSubstituiLancamentoEAtualizaServidor() {
        servico.importar("v1.pdf", sintetico("11", "NOME ANTIGO", "100.00"), null);
        ResultadoImportacaoResumo r = servico.importar("v2.pdf", sintetico("11", "NOME CORRIGIDO", "150.00"), null);

        assertThat(r.servidoresAtualizados()).isEqualTo(1);
        assertThat(r.lancamentosSubstituidos()).isEqualTo(1);
        assertThat(servidores.findByMatricula("11")).get().extracting(Servidor::getNome).isEqualTo("NOME CORRIGIDO");
        assertThat(lancamentos.findDaCompetencia(OUTUBRO)).singleElement()
                .extracting(LancamentoFolha::getLiquido).isEqualTo(new BigDecimal("140.00"));
        assertThat(conciliacao.filtrar(OUTUBRO, null, null)).singleElement()
                .extracting(ConciliacaoItem::getValorPrevisto).isEqualTo(new BigDecimal("140.00"));
    }

    @Test
    void pdfInvalidoERegistradoComoRejeitadoNoHistorico() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "CC").linha("11", "A", "100.00", "10.00").totalFuncionarios(5);
        byte[] conteudo = bytes(pdf);

        assertThatThrownBy(() -> servico.importar("invalido-historico.pdf", conteudo, null))
                .isInstanceOf(ResumoFolhaInvalidoException.class);

        List<Importacao> historico = importacoes.findAll().stream()
                .filter(i -> i.getNomeArquivo().equals("invalido-historico.pdf")).toList();
        assertThat(historico).isNotEmpty().allSatisfy(i -> {
            assertThat(i.getStatus()).isEqualTo(StatusImportacao.REJEITADA);
            assertThat(i.getCompetencia()).isNull();
            assertThat(i.getMensagemErro()).contains("5 funcionários");
        });
        assertThat(servidores.findByMatricula("11")).isEmpty();
    }

    private static byte[] sintetico(String matricula, String nome, String provento) {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "FUNDEB 30% FUNDAMENTAL I").linha(matricula, nome, provento, "10.00");
        return bytes(pdf);
    }

    private static byte[] bytes(ResumoPdfTeste pdf) {
        try (InputStream in = pdf.stream()) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] ler(String arquivo) throws IOException {
        Path p = DOCS_REF.resolve(arquivo);
        assumeTrue(Files.exists(p), "docs_ref ausente");
        return Files.readAllBytes(p);
    }
}
