package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.cnab.ArquivoRetorno;
import io.github.adrianovictorn.controlerh.cnab.DetalheRetorno;
import io.github.adrianovictorn.controlerh.cnab.HeaderRetorno;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import io.github.adrianovictorn.controlerh.importacao.DefinicaoCompetencia.LancamentoComparavel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefinicaoCompetenciaTest {

    private static final YearMonth SET = YearMonth.of(2026, 9);
    private static final YearMonth OUT = YearMonth.of(2026, 10);
    private static final YearMonth NOV = YearMonth.of(2026, 11);

    /** Retorno com crédito em 29/10/2026 para as matrículas 000011 (100,00) e 000021 (200,00). */
    private static ArquivoRetorno retorno(LocalDate dataCredito) {
        HeaderRetorno h = new HeaderRetorno("03", "01234", "12345", "MUNICIPIO", "237", dataCredito, dataCredito);
        return new ArquivoRetorno(h, List.of(
                detalhe(2, "000011", "100.00"),
                detalhe(3, "000021", "200.00")), new BigDecimal("300.00"));
    }

    private static DetalheRetorno detalhe(int seq, String matricula, String valor) {
        return new DetalheRetorno(seq, seq, "01234", "07050", "0001234", "5", "FICTICIO", matricula,
                new BigDecimal(valor), "298", "00000000");
    }

    private static LancamentoComparavel l(YearMonth c, String matricula, String liquido) {
        return new LancamentoComparavel(c.atDay(1), matricula, new BigDecimal(liquido));
    }

    @Test
    void semCompetenciaInformadaUsaAFolhaQueConfere() {
        var r = DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 10, 29)), null,
                List.of(l(OUT, "000011", "100.00"), l(OUT, "000021", "200.00")));

        assertThat(r.competencia()).isEqualTo(OUT);
        assertThat(r.criterio()).contains("folha de 10/2026").contains("2 de 2");
    }

    @Test
    void recusaCompetenciaInformadaQueContradizAFolha() {
        // O caso real: retorno de outubro enviado com a competência do mês corrente (novembro).
        assertThatThrownBy(() -> DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 10, 29)), NOV,
                List.of(l(OUT, "000011", "100.00"), l(OUT, "000021", "200.00"))))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("11/2026")
                .hasMessageContaining("Deixe a competência em branco para usar 10/2026");
    }

    @Test
    void valorDecideEntreFolhasComOsMesmosServidores() {
        // Setembro e outubro têm os mesmos servidores; só outubro tem os mesmos líquidos.
        var r = DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 11, 5)), null, List.of(
                l(SET, "000011", "95.00"), l(SET, "000021", "190.00"),
                l(OUT, "000011", "100.00"), l(OUT, "000021", "200.00")));

        assertThat(r.competencia()).isEqualTo(OUT);
    }

    @Test
    void empateDeValoresFicaComOMesMaisProximoDoCreditoSemPassarDele() {
        // Salários iguais em setembro e outubro: vale o mês mais próximo da data do crédito.
        var folhas = List.of(
                l(SET, "000011", "100.00"), l(SET, "000021", "200.00"),
                l(OUT, "000011", "100.00"), l(OUT, "000021", "200.00"));
        assertThat(DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 10, 29)), null, folhas).competencia())
                .isEqualTo(OUT);
        assertThat(DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 9, 30)), null, folhas).competencia())
                .isEqualTo(SET);
    }

    @Test
    void competenciaInformadaEmpatadaComAMelhorEAceita() {
        var folhas = List.of(
                l(SET, "000011", "100.00"), l(SET, "000021", "200.00"),
                l(OUT, "000011", "100.00"), l(OUT, "000021", "200.00"));

        var r = DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 10, 29)), SET, folhas);

        assertThat(r.competencia()).isEqualTo(SET);
        assertThat(r.criterio()).contains("informada");
    }

    @Test
    void semNenhumaFolhaPedeOResumoOuACompetencia() {
        assertThatThrownBy(() -> DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 10, 29)), null, List.of()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Importe primeiro o resumo");

        var r = DefinicaoCompetencia.definir(retorno(LocalDate.of(2026, 10, 29)), OUT, List.of());
        assertThat(r.competencia()).isEqualTo(OUT);
        assertThat(r.criterio()).contains("nenhuma folha");
    }
}
