package io.github.adrianovictorn.controlerh.folha;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumoFolhaPdfParserTest {

    private final ResumoFolhaPdfParser parser = new ResumoFolhaPdfParser();

    @Test
    void leCabecalhoCentrosDeCustoELinhas() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "FUNDEB 30% FUNDAMENTAL I")
                .linha("900531", "FULANO DE TAL", "2378.43", "492.90")
                .linha("1888001", "BELTRANA DA SILVA", "2350.45", "187.22");
        pdf.pagina(85, "FUNDEB 70% EDUCAÇÃO ESPECIAL - TEMPO INTEGRAL")
                .linha("905", "CICLANO SOUZA", "3258.21", "303.89");

        ResumoFolha r = parser.parse(pdf.stream());

        assertThat(r.competencia()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(r.tipoFolha()).isEqualTo("Normal");
        assertThat(r.numeroFolha()).isEqualTo(1);
        assertThat(r.regime()).isEqualTo("2 - Cargo Efetivo");
        assertThat(r.secoes()).extracting(ResumoFolha.Secao::codigoCentroCusto).containsExactly(58, 85);
        assertThat(r.secoes().get(1).descricaoCentroCusto()).isEqualTo("FUNDEB 70% EDUCAÇÃO ESPECIAL - TEMPO INTEGRAL");
        assertThat(r.avisos()).isEmpty();

        ResumoFolha.Linha l = r.linhas().getFirst();
        assertThat(l.matricula()).isEqualTo("900531");
        assertThat(l.nome()).isEqualTo("FULANO DE TAL");
        assertThat(l.cargo()).isEqualTo("CARGO FICTICIO");
        assertThat(l.cargoExercido()).isEqualTo("CARGO FICTICIO");
        assertThat(l.regime()).isEqualTo("Cargo Efetivo");
        assertThat(l.prevPropria()).isEqualByComparingTo("0.00");
        assertThat(l.prevSocial()).isEqualByComparingTo("10.00");
        assertThat(l.provento()).isEqualByComparingTo("2378.43");
        assertThat(l.desconto()).isEqualByComparingTo("492.90");
        assertThat(l.liquido()).isEqualByComparingTo("1885.53");
        assertThat(r.linhas().get(1).matricula()).isEqualTo("1888001");
        assertThat(r.totalLiquido()).isEqualByComparingTo("7003.08"); // 1885,53 + 2163,23 + 2954,32
    }

    @Test
    void centroDeCustoContinuaNaPaginaSeguinte() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        ResumoPdfTeste.Pagina p1 = pdf.pagina(21, "PAB /PACS").linha("11", "A SILVA", "100.00", "10.00");
        pdf.continuacao(p1).linha("21", "B SILVA", "200.00", "20.00");

        ResumoFolha r = parser.parse(pdf.stream());

        assertThat(r.secoes()).singleElement().satisfies(s -> {
            assertThat(s.linhas()).hasSize(2);
            assertThat(s.totalFuncionarios()).isEqualTo(2);
            assertThat(s.totalLiquido()).isEqualByComparingTo("270.00");
        });
    }

    @Test
    void nomeQuebradoEmDuasLinhasEJuntado() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(29, "LIMPEZA")
                .linhaCrua(new ResumoPdfTeste.LinhaTeste("900611", "NOME MUITO COMPRIDO DE TESTE DA", "SILVA",
                        "100.00", "10.00", "90.00"))
                .linha("21", "OUTRO", "50.00", "5.00");

        ResumoFolha r = parser.parse(pdf.stream());

        assertThat(r.linhas()).extracting(ResumoFolha.Linha::nome)
                .containsExactly("NOME MUITO COMPRIDO DE TESTE DA SILVA", "OUTRO");
    }

    @Test
    void linhaSemNomeGeraAvisoMasNaoImpedeImportacao() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(29, "LIMPEZA")
                .linhaCrua(new ResumoPdfTeste.LinhaTeste("900611", null, null, "100.00", "10.00", "90.00"));

        ResumoFolha r = parser.parse(pdf.stream());

        assertThat(r.linhas()).singleElement().extracting(ResumoFolha.Linha::nome).isNull();
        assertThat(r.avisos()).singleElement().asString().contains("900611");
    }

    @Test
    void recusaQuandoTotalDeFuncionariosNaoFecha() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "CC").linha("11", "A", "100.00", "10.00").totalFuncionarios(2);

        assertThatThrownBy(() -> parser.parse(pdf.stream()))
                .isInstanceOf(ResumoFolhaInvalidoException.class)
                .hasMessageContaining("centro de custo 58")
                .hasMessageContaining("2 funcionários")
                .hasMessageContaining("1 linhas");
    }

    @Test
    void recusaQuandoTotalLiquidoNaoFecha() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "CC").linha("11", "A", "100.00", "10.00").totalLiquido("91.00");

        assertThatThrownBy(() -> parser.parse(pdf.stream()))
                .isInstanceOf(ResumoFolhaInvalidoException.class)
                .hasMessageContaining("total líquido");
    }

    @Test
    void recusaLinhaComLiquidoDiferenteDeProventoMenosDescontoSemExporValores() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "CC").linhaCrua(new ResumoPdfTeste.LinhaTeste("11", "NOME SIGILOSO", null, "100.00", "10.00", "95.00"));

        assertThatThrownBy(() -> parser.parse(pdf.stream()))
                .isInstanceOf(ResumoFolhaInvalidoException.class)
                .hasMessageContaining("matrícula 11")
                .hasMessageNotContaining("NOME SIGILOSO")
                .hasMessageNotContaining("95");
    }

    @Test
    void recusaMatriculaDuplicada() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "CC").linha("11", "A", "100.00", "10.00");
        pdf.pagina(59, "CC2").linha("11", "A", "100.00", "10.00");

        assertThatThrownBy(() -> parser.parse(pdf.stream()))
                .isInstanceOf(ResumoFolhaInvalidoException.class)
                .hasMessageContaining("mais de uma vez");
    }

    @Test
    void recusaCentroDeCustoSemTotais() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "CC").linha("11", "A", "100.00", "10.00").semTotais();

        assertThatThrownBy(() -> parser.parse(pdf.stream()))
                .isInstanceOf(ResumoFolhaInvalidoException.class)
                .hasMessageContaining("sem os totais");
    }

    @Test
    void recusaCompetenciaDiferenteEntrePaginas() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "CC").linha("11", "A", "100.00", "10.00");
        pdf.pagina(59, "CC2").linha("21", "B", "100.00", "10.00").competencia("Novembro / 2026");

        assertThatThrownBy(() -> parser.parse(pdf.stream()))
                .isInstanceOf(ResumoFolhaInvalidoException.class)
                .hasMessageStartingWith("Página 2:")
                .hasMessageContaining("competência 2026-11");
    }

    @Test
    void leCompetenciaComAcento() {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo().competencia("Março / 2027");
        pdf.pagina(58, "CC").linha("11", "A", "100.00", "10.00");

        assertThat(parser.parse(pdf.stream()).competencia()).isEqualTo(YearMonth.of(2027, 3));
    }

    @Test
    void recusaArquivoQueNaoEPdf() {
        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream("nao sou pdf".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(ResumoFolhaInvalidoException.class)
                .hasMessageContaining("PDF válido");
    }

    @Test
    void recusaPdfSemCentroDeCusto() {
        assertThatThrownBy(() -> parser.parse(ResumoPdfTeste.resumo().stream()))
                .isInstanceOf(ResumoFolhaInvalidoException.class);
    }
}
