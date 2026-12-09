package io.github.adrianovictorn.multibanco.conciliacao;

import io.github.adrianovictorn.multibanco.conciliacao.Entrada.Credito;
import io.github.adrianovictorn.multibanco.conciliacao.Entrada.Lancamento;
import io.github.adrianovictorn.multibanco.conciliacao.Entrada.Servidor;
import io.github.adrianovictorn.multibanco.modelo.Convenio;
import io.github.adrianovictorn.multibanco.modelo.Identificador;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.adrianovictorn.multibanco.conciliacao.Resultado.PAGO;
import static io.github.adrianovictorn.multibanco.conciliacao.Resultado.REJEITADO;
import static io.github.adrianovictorn.multibanco.modelo.Identificador.cpf;
import static io.github.adrianovictorn.multibanco.modelo.Identificador.matricula;
import static io.github.adrianovictorn.multibanco.modelo.Identificador.truncada;
import static org.assertj.core.api.Assertions.assertThat;

class MotorMultibancoTest {

    private static final Convenio A = new Convenio("237", "1");
    private static final Convenio B = new Convenio("999", "1");
    private static final String CPF1 = "11122233344";
    private static final String CPF2 = "55566677788";

    private static Servidor s(long id, String matricula, String cpf, Convenio convenio) {
        return new Servidor(id, matricula, "FULANO SOUZA", cpf, convenio, true);
    }

    private static Lancamento l(long servidorId, String liquido) {
        return new Lancamento(100 + servidorId, servidorId, new BigDecimal(liquido));
    }

    private static Credito c(long id, long ordem, Convenio convenio, String valor, Resultado r, Identificador... ids) {
        return new Credito(id, ordem, convenio, List.of(ids), "FULANO SOUZA", new BigDecimal(valor), r);
    }

    private static List<Item> conciliar(List<Servidor> cadastro, List<Lancamento> folha, Credito... creditos) {
        return new MotorMultibanco().conciliar(new Entrada(Set.of(A, B), cadastro, folha, List.of(creditos)));
    }

    private static Item de(List<Item> itens, long servidorId) {
        return itens.stream().filter(i -> i.servidorId() != null && i.servidorId() == servidorId).findFirst().orElseThrow();
    }

    @Test
    void retornoDeUmBancoNaoAcusaFaltaDeQuemRecebePorOutro() {
        List<Servidor> cadastro = List.of(s(1, "11", null, A), s(2, "21", null, B), s(3, "31", null, A));
        List<Lancamento> folha = List.of(l(1, "10"), l(2, "20"), l(3, "30"));
        Credito soA = c(1, 1, A, "10", PAGO, truncada("000011"));

        List<Item> parcial = conciliar(cadastro, folha, soA);
        assertThat(de(parcial, 1).status()).isEqualTo(Status.PAGO);
        assertThat(de(parcial, 2).status()).isEqualTo(Status.PENDENTE);
        assertThat(de(parcial, 3).motivo()).isEqualTo(Motivo.SEM_RETORNO);

        List<Item> completo = conciliar(cadastro, folha, soA, c(2, 2, B, "20", PAGO, matricula("21")));
        assertThat(de(completo, 2).status()).isEqualTo(Status.PAGO);
    }

    @Test
    void convenioDesconhecidoSoViraFaltaQuandoTodosRetornaram() {
        List<Servidor> cadastro = List.of(s(1, "11", null, null), s(2, "21", null, null), s(3, "31", null, null));
        List<Lancamento> folha = List.of(l(1, "10"), l(2, "20"), l(3, "30"));
        Credito a = c(1, 1, A, "10", PAGO, truncada("000011"));

        assertThat(de(conciliar(cadastro, folha, a), 3).status()).isEqualTo(Status.PENDENTE);
        assertThat(de(conciliar(cadastro, folha, a, c(2, 2, B, "20", PAGO, matricula("21"))), 3).motivo())
                .isEqualTo(Motivo.SEM_RETORNO);
    }

    @Test
    void mesmoServidorPagoPorDoisBancosEDivergencia() {
        Item i = de(conciliar(List.of(s(1, "11", null, A)), List.of(l(1, "10")),
                c(1, 1, A, "10", PAGO, truncada("000011")), c(2, 2, B, "10", PAGO, matricula("11"))), 1);

        assertThat(i.motivo()).isEqualTo(Motivo.PAGAMENTO_MULTIPLO);
        assertThat(i.valorRetorno()).isEqualByComparingTo("20");
        assertThat(i.creditoIds()).containsExactly(1L, 2L);
    }

    @Test
    void doisCreditosNoMesmoArquivoNaoSaoPerdidos() {
        Item i = de(conciliar(List.of(s(1, "11", null, A)), List.of(l(1, "10")),
                c(1, 1, A, "10", PAGO, truncada("000011")), c(2, 1, A, "10", PAGO, truncada("000011"))), 1);
        assertThat(i.motivo()).isEqualTo(Motivo.PAGAMENTO_MULTIPLO);
    }

    @Test
    void rejeitadoNumBancoEPagoEmOutroFicaPagoComAlertaDeConvenio() {
        Item i = de(conciliar(List.of(s(1, "11", null, A)), List.of(l(1, "10")),
                c(1, 1, A, "10", REJEITADO, truncada("000011")), c(2, 2, B, "10", PAGO, matricula("11"))), 1);

        assertThat(i.status()).isEqualTo(Status.PAGO);
        assertThat(i.valorRetorno()).isEqualByComparingTo("10");
        assertThat(i.alertaConvenio()).isTrue();
    }

    @Test
    void reprocessamentoSubstituiSoNoMesmoConvenio() {
        Item i = de(conciliar(List.of(s(1, "11", null, A)), List.of(l(1, "10")),
                c(1, 1, A, "10", REJEITADO, truncada("000011")), c(2, 2, A, "10", PAGO, truncada("000011"))), 1);
        assertThat(i.status()).isEqualTo(Status.PAGO);
        assertThat(i.creditoIds()).containsExactly(2L);
    }

    @Test
    void matriculaTruncadaDesempataPeloConvenioEPeloValor() {
        List<Servidor> bancosDiferentes = List.of(s(1, "888001", null, B), s(2, "1888001", null, A));
        assertThat(de(conciliar(bancosDiferentes, List.of(l(1, "10"), l(2, "10")),
                c(1, 1, A, "10", PAGO, truncada("888001"))), 2).status()).isEqualTo(Status.PAGO);

        List<Servidor> mesmoBanco = List.of(s(1, "888001", null, A), s(2, "1888001", null, A));
        List<Item> itens = conciliar(mesmoBanco, List.of(l(1, "10"), l(2, "20")),
                c(1, 1, A, "10", PAGO, truncada("888001")), c(2, 1, A, "20", PAGO, truncada("888001")));
        assertThat(itens).extracting(Item::status).containsExactly(Status.PAGO, Status.PAGO);

        assertThat(conciliar(mesmoBanco, List.of(l(1, "10"), l(2, "10")),
                c(1, 1, A, "10", PAGO, truncada("888001")))).singleElement()
                .extracting(Item::motivo).isEqualTo(Motivo.MATRICULA_AMBIGUA);
    }

    @Test
    void cpfDeQuemTemDuasMatriculasDesempataPeloValor() {
        List<Servidor> cadastro = List.of(s(1, "11", CPF1, B), s(2, "21", CPF1, B));
        List<Item> itens = conciliar(cadastro, List.of(l(1, "10"), l(2, "20")), c(1, 1, B, "20", PAGO, cpf(CPF1)));
        assertThat(de(itens, 2).status()).isEqualTo(Status.PAGO);
        assertThat(de(itens, 1).motivo()).isEqualTo(Motivo.SEM_RETORNO);
    }

    @Test
    void matriculaECpfContraditoriosNuncaViramPago() {
        List<Servidor> cadastro = List.of(s(1, "11", CPF1, B), s(2, "21", CPF2, B));
        List<Lancamento> folha = List.of(l(1, "10"), l(2, "10"));
        for (Identificador m : List.of(matricula("11"), matricula("99"))) {
            assertThat(conciliar(cadastro, folha, c(1, 1, B, "10", PAGO, m, cpf(CPF2))))
                    .noneMatch(i -> i.status() == Status.PAGO)
                    .anyMatch(i -> i.motivo() == Motivo.IDENTIFICADORES_CONFLITANTES);
        }
    }

    @Test
    void cpfAusenteNoCadastroNaoImpedeLigacaoPelaMatricula() {
        assertThat(de(conciliar(List.of(s(1, "11", null, B)), List.of(l(1, "10")),
                c(1, 1, B, "10", PAGO, matricula("11"), cpf(CPF1))), 1).status()).isEqualTo(Status.PAGO);
    }

    @Test
    void demaisDivergencias() {
        List<Servidor> cadastro = List.of(s(1, "11", null, A), s(2, "21", null, A));
        List<Item> itens = conciliar(cadastro, List.of(l(1, "10")),
                c(1, 1, A, "9.99", PAGO, truncada("000011")),
                c(2, 1, A, "20", PAGO, truncada("000021")),
                c(3, 1, A, "30", PAGO, truncada("999999")));
        assertThat(itens).extracting(Item::motivo).containsExactlyInAnyOrder(
                Motivo.VALOR_DIVERGENTE, Motivo.FORA_DA_FOLHA, Motivo.SEM_CADASTRO);
    }

    @Test
    void codigoSoValeParaOBancoDele() {
        ClassificadorOcorrencia k = new ClassificadorOcorrencia(Map.of(
                "237", Map.of("00", PAGO, "AG", PAGO), "999", Map.of("00", PAGO, "AG", REJEITADO)));
        assertThat(k.classificar("237", List.of("AG"))).isEqualTo(PAGO);
        assertThat(k.classificar("999", List.of("AG"))).isEqualTo(REJEITADO);
        assertThat(k.classificar("001", List.of("00"))).isEqualTo(Resultado.PENDENTE);
        assertThat(k.classificar("999", List.of())).isEqualTo(Resultado.PENDENTE);
    }
}
