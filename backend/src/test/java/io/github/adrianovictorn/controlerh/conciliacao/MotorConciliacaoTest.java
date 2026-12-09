package io.github.adrianovictorn.controlerh.conciliacao;

import io.github.adrianovictorn.controlerh.conciliacao.EntradaConciliacao.Lancamento;
import io.github.adrianovictorn.controlerh.conciliacao.EntradaConciliacao.Ocorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.EntradaConciliacao.Servidor;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia.FORA_DA_FOLHA;
import static io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia.MATRICULA_AMBIGUA;
import static io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia.SEM_CADASTRO;
import static io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia.SEM_RETORNO;
import static io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia.VALOR_DIVERGENTE;
import static io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia.PAGO;
import static io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia.PENDENTE;
import static io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia.REJEITADO;
import static org.assertj.core.api.Assertions.assertThat;

class MotorConciliacaoTest {

    private final MotorConciliacao motor = new MotorConciliacao();

    private static Servidor servidor(long id, String matricula, String nome) {
        return new Servidor(id, matricula, nome, 10L + id, true);
    }

    private static Lancamento lanc(long servidorId, String liquido) {
        return new Lancamento(100 + servidorId, servidorId, 10L + servidorId, new BigDecimal(liquido));
    }

    private static Ocorrencia oc(long id, String matriculaBanco, String nome, String valor, ResultadoOcorrencia r) {
        return new Ocorrencia(id, 1, (int) id, matriculaBanco, nome, new BigDecimal(valor), r);
    }

    private List<ItemConciliacao> conciliar(List<Servidor> cadastro, List<Lancamento> folha, List<Ocorrencia> ocs) {
        return motor.conciliar(new EntradaConciliacao(cadastro, folha, ocs));
    }

    @Test
    void pagoQuandoRetornoConfereComFolha() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "9311", "BEATRIZ LIMA COSTA")),
                List.of(lanc(1, "5225.98")),
                List.of(oc(1, "009311", "BEATRIZ LIMA COSTA", "5225.98", PAGO)));

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.PAGO);
            assertThat(i.motivo()).isNull();
            assertThat(i.servidorId()).isEqualTo(1L);
            assertThat(i.centroCustoId()).isEqualTo(11L);
            assertThat(i.lancamentoId()).isEqualTo(101L);
            assertThat(i.ocorrenciaId()).isEqualTo(1L);
            assertThat(i.alertaNome()).isFalse();
        });
    }

    @Test
    void matriculaDeSeteDigitosTruncadaPeloBancoEIdentificada() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "1888001", "FULANO SOUZA")),
                List.of(lanc(1, "2163.23")),
                List.of(oc(1, "888001", "FULANO SOUZA", "2163.23", PAGO)));

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.PAGO);
            assertThat(i.servidorId()).isEqualTo(1L);
        });
    }

    @Test
    void rejeitadoEPendenteVemDaOcorrencia() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA"), servidor(2, "21", "B SILVA")),
                List.of(lanc(1, "10.00"), lanc(2, "20.00")),
                List.of(oc(1, "000011", "A SILVA", "10.00", REJEITADO), oc(2, "000021", "B SILVA", "20.00", PENDENTE)));

        assertThat(itens).extracting(ItemConciliacao::status)
                .containsExactly(StatusConciliacao.REJEITADO, StatusConciliacao.PENDENTE);
    }

    @Test
    void retornoSemCadastroEDivergencia() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA")),
                List.of(lanc(1, "10.00")),
                List.of(oc(1, "000011", "A SILVA", "10.00", PAGO), oc(2, "999999", "DESCONHECIDO", "50.00", PAGO)));

        assertThat(itens).filteredOn(i -> i.motivo() == SEM_CADASTRO).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.DIVERGENTE);
            assertThat(i.servidorId()).isNull();
            assertThat(i.matriculaBanco()).isEqualTo("999999");
            assertThat(i.valorRetorno()).isEqualByComparingTo("50.00");
        });
    }

    @Test
    void folhaSemRetornoEDivergenciaQuandoHaRetornoNaCompetencia() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA"), servidor(2, "21", "B SILVA")),
                List.of(lanc(1, "10.00"), lanc(2, "20.00")),
                List.of(oc(1, "000011", "A SILVA", "10.00", PAGO)));

        assertThat(itens).filteredOn(i -> i.servidorId() == 2L).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.DIVERGENTE);
            assertThat(i.motivo()).isEqualTo(SEM_RETORNO);
            assertThat(i.ocorrenciaId()).isNull();
            assertThat(i.valorPrevisto()).isEqualByComparingTo("20.00");
        });
    }

    @Test
    void folhaSemNenhumRetornoImportadoFicaPendente() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA")), List.of(lanc(1, "10.00")), List.of());

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.PENDENTE);
            assertThat(i.motivo()).isNull();
        });
    }

    @Test
    void valorPagoDiferenteDoLiquidoEDivergencia() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA")),
                List.of(lanc(1, "10.00")),
                List.of(oc(1, "000011", "A SILVA", "9.99", PAGO)));

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.DIVERGENTE);
            assertThat(i.motivo()).isEqualTo(VALOR_DIVERGENTE);
            assertThat(i.valorPrevisto()).isEqualByComparingTo("10.00");
            assertThat(i.valorRetorno()).isEqualByComparingTo("9.99");
        });
    }

    @Test
    void servidorCadastradoForaDaFolhaQueRecebeuEDivergencia() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA"), servidor(2, "21", "B SILVA")),
                List.of(lanc(1, "10.00")),
                List.of(oc(1, "000011", "A SILVA", "10.00", PAGO), oc(2, "000021", "B SILVA", "20.00", PAGO)));

        assertThat(itens).filteredOn(i -> i.servidorId() == 2L).singleElement()
                .extracting(ItemConciliacao::motivo).isEqualTo(FORA_DA_FOLHA);
    }

    @Test
    void matriculaTruncadaAmbiguaDesempataPeloValor() {
        List<Servidor> cadastro = List.of(servidor(1, "888001", "A SILVA"), servidor(2, "1888001", "B SOUZA"));
        List<Lancamento> folha = List.of(lanc(1, "10.00"), lanc(2, "20.00"));

        List<ItemConciliacao> itens = conciliar(cadastro, folha, List.of(oc(1, "888001", "B SOUZA", "20.00", PAGO)));

        assertThat(itens).filteredOn(i -> i.ocorrenciaId() != null).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.PAGO);
            assertThat(i.servidorId()).isEqualTo(2L);
        });
        assertThat(itens).filteredOn(i -> i.servidorId() != null && i.servidorId() == 1L).singleElement()
                .extracting(ItemConciliacao::motivo).isEqualTo(SEM_RETORNO);
    }

    @Test
    void matriculaTruncadaSemDesempateEAmbigua() {
        List<Servidor> cadastro = List.of(servidor(1, "888001", "A SILVA"), servidor(2, "1888001", "B SOUZA"));
        List<Lancamento> folha = List.of(lanc(1, "20.00"), lanc(2, "20.00"));

        List<ItemConciliacao> itens = conciliar(cadastro, folha, List.of(oc(1, "888001", "X", "20.00", PAGO)));

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.DIVERGENTE);
            assertThat(i.motivo()).isEqualTo(MATRICULA_AMBIGUA);
            assertThat(i.servidorId()).isNull();
        });
    }

    @Test
    void reprocessamentoUsaORetornoMaisRecente() {
        Ocorrencia rejeitada = new Ocorrencia(1, 1, 2, "000011", "A SILVA", new BigDecimal("10.00"), REJEITADO);
        Ocorrencia paga = new Ocorrencia(2, 2, 2, "000011", "A SILVA", new BigDecimal("10.00"), PAGO);

        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA")), List.of(lanc(1, "10.00")), List.of(paga, rejeitada));

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.PAGO);
            assertThat(i.ocorrenciaId()).isEqualTo(2L);
        });
    }

    @Test
    void semFolhaImportadaUsaServidoresAtivosComoEsperados() {
        Servidor inativo = new Servidor(2, "21", "B SILVA", 12L, false);
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "11", "A SILVA"), inativo), List.of(),
                List.of(oc(1, "000011", "A SILVA", "10.00", PAGO)));

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.PAGO);
            assertThat(i.valorPrevisto()).isNull();
            assertThat(i.lancamentoId()).isNull();
        });
    }

    @Test
    void alertaDeNomeNaoMudaOStatus() {
        List<ItemConciliacao> itens = conciliar(
                List.of(servidor(1, "25911", "TEREZA NUNES DE SOUZA PRADO")),
                List.of(lanc(1, "10.00")),
                List.of(oc(1, "025911", "OSVALDO ALVES PRADO", "10.00", PAGO)));

        assertThat(itens).singleElement().satisfies(i -> {
            assertThat(i.status()).isEqualTo(StatusConciliacao.PAGO);
            assertThat(i.alertaNome()).isTrue();
        });
    }

    @Test
    void abreviacoesDoBancoNaoGeramAlertaDeNome() {
        assertThat(MotorConciliacao.alertaNome("LUCIA HELENA ROCHA DE PAULA FARIAS", "LUCIA HELENA R DE PAULA FARIAS")).isFalse();
        assertThat(MotorConciliacao.alertaNome("CLARA REGINA DE MOURA DIAS VIEIRA", "CLARA REGINA DE MOURA DIAS")).isFalse();
        assertThat(MotorConciliacao.alertaNome("OTAVIO BRITO LUZ", "OTAVIO BRITO DA LUZ")).isFalse();
        assertThat(MotorConciliacao.alertaNome("JOSÉ ÂNGELO", "JOSE ANGELO")).isFalse();
        assertThat(MotorConciliacao.alertaNome("HELOISA DA PENHA ROCHA", "HELOISA TAVARES BRAGA")).isTrue();
    }

    @Test
    void classificadorPriorizaRejeicaoETrataDesconhecidoComoPendente() {
        ClassificadorOcorrencia c = new ClassificadorOcorrencia(Map.of("00", PAGO, "BD", REJEITADO, "AG", PENDENTE));
        assertThat(c.classificar(List.of("00"))).isEqualTo(PAGO);
        assertThat(c.classificar(List.of("AG", "BD"))).isEqualTo(REJEITADO);
        assertThat(c.classificar(List.of("AG"))).isEqualTo(PENDENTE);
        assertThat(c.classificar(List.of("ZZ"))).isEqualTo(PENDENTE);
        assertThat(c.classificar(List.of())).isEqualTo(PENDENTE);
        assertThat(c.desconhecidos(List.of("00", "ZZ"))).containsExactly("ZZ");
    }

    @Test
    void matriculaParaBanco() {
        assertThat(Matriculas.paraBanco("9311")).isEqualTo("009311");
        assertThat(Matriculas.paraBanco("177701")).isEqualTo("177701");
        assertThat(Matriculas.paraBanco("1888001")).isEqualTo("888001");
        assertThat(Matriculas.paraBanco("009311")).isEqualTo("009311");
        assertThat(Matriculas.normalizar("009311")).isEqualTo("9311");
        assertThat(Matriculas.normalizar("0")).isEqualTo("0");
    }
}
