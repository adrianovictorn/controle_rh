package io.github.adrianovictorn.multibanco.leitura;

import io.github.adrianovictorn.multibanco.modelo.Convenio;
import io.github.adrianovictorn.multibanco.modelo.CreditoRetorno;
import io.github.adrianovictorn.multibanco.modelo.Identificador;
import io.github.adrianovictorn.multibanco.modelo.RetornoPadronizado;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Dados fictícios (banco 999), exceto os testes com {@code docs_ref}, que só verificam agregados. */
class LeitoresTest {

    private static final Path DOCS_REF = Path.of(System.getProperty("docs.ref.dir", "../docs_ref"));

    private final SeletorLeitor seletor = new SeletorLeitor(List.of(
            new LeitorBradesco200(), new LeitorCnab240(PerfilCnab240.comMatricula("999"))));

    @Test
    void bradescoRealFechaOsTotais() throws IOException {
        RetornoPadronizado r = seletor.ler(real("FP291001 EFETIVO..txt"));

        assertThat(r.layout()).isEqualTo("BRADESCO_CNAB200");
        assertThat(r.convenio()).isEqualTo(new Convenio("237", "45567"));
        assertThat(r.dataCredito()).isEqualTo(LocalDate.of(2026, 10, 29));
        assertThat(r.creditos()).hasSize(217).allSatisfy(c -> assertThat(c.codigosOcorrencia()).containsExactly("00"));
        assertThat(r.valorTotal()).isEqualByComparingTo("661757.75");
    }

    @Test
    void remessaRealDoBradescoERecusada() throws IOException {
        byte[] remessa = real("BRADEFETIVO.txt");
        assertThatThrownBy(() -> seletor.ler(remessa)).isInstanceOf(ArquivoInvalidoException.class)
                .hasMessageContaining("REMESSA");
    }

    @Test
    void cnab240LeMatriculaCpfValorEOcorrencias() {
        RetornoPadronizado r = seletor.ler(bytes(cnab240()));

        assertThat(r.layout()).isEqualTo("CNAB240_999");
        assertThat(r.convenio()).isEqualTo(new Convenio("999", "CONV01"));
        assertThat(r.dataCredito()).isEqualTo(LocalDate.of(2026, 10, 29));
        assertThat(r.valorTotal()).isEqualByComparingTo("35.50");
        assertThat(r.creditos()).extracting(CreditoRetorno::identificadores).containsExactly(
                List.of(Identificador.matricula("1888001"), Identificador.cpf("11122233344")),
                List.of(Identificador.matricula("21"), Identificador.cpf("55566677788")));
        assertThat(r.creditos()).extracting(CreditoRetorno::codigosOcorrencia)
                .containsExactly(List.of("00"), List.of("AG", "AN"));
        assertThat(r.creditos().getFirst().conta()).hasSize(12);
    }

    @Test
    void perfilSomenteCpfIgnoraSeuNumero() {
        RetornoPadronizado r = new SeletorLeitor(List.of(new LeitorCnab240(PerfilCnab240.somenteCpf("999"))))
                .ler(bytes(cnab240()));
        assertThat(r.creditos().getFirst().identificadores()).containsExactly(Identificador.cpf("11122233344"));
    }

    @Test
    void cnab240ComTotalErradoERecusado() {
        List<String> l = cnab240();
        l.set(6, por(l.get(6), 24, "000000000000009999"));
        recusa(l, "valor total do lote");
    }

    @Test
    void cnab240ComQuantidadeErradaERecusado() {
        List<String> l = cnab240();
        l.set(6, por(l.get(6), 18, "000009"));
        recusa(l, "quantidade de registros do lote");
        l = cnab240();
        l.set(7, por(l.get(7), 24, "000099"));
        recusa(l, "trailer de arquivo");
    }

    @Test
    void cnab240IncompletoERecusado() {
        List<String> semTrailer = cnab240();
        semTrailer.removeLast();
        recusa(semTrailer, "esperado");
        List<String> semDetalhe = cnab240();
        semDetalhe.remove(3);
        recusa(semDetalhe, "sequencial no lote");
    }

    @Test
    void cnab240DeRemessaOuDeOutroServicoERecusado() {
        List<String> remessa = cnab240();
        remessa.set(0, por(remessa.get(0), 143, "1"));
        recusa(remessa, "REMESSA");
        List<String> fornecedores = cnab240();
        fornecedores.set(1, por(fornecedores.get(1), 10, "20"));
        recusa(fornecedores, "serviço não suportado");
    }

    @Test
    void bancoDesconhecidoELayoutDuplicadoSaoRecusados() {
        assertThatThrownBy(() -> SeletorLeitor.padrao().ler(bytes(cnab240())))
                .hasMessageContaining("não suportado");
        assertThatThrownBy(() -> seletor.ler(new byte[0])).hasMessageContaining("não suportado");
        SeletorLeitor duplicado = new SeletorLeitor(List.of(new LeitorCnab240(PerfilCnab240.comMatricula("999")),
                new LeitorCnab240(PerfilCnab240.somenteCpf("999"))));
        assertThatThrownBy(() -> duplicado.ler(bytes(cnab240()))).hasMessageContaining("mais de um layout");
    }

    @Test
    void textosDeDiagnosticoNaoExpoemDadosPessoais() {
        assertThat(seletor.ler(bytes(cnab240())).toString())
                .doesNotContain("11122233344", "FULANO", "1888001");
    }

    private void recusa(List<String> linhas, String mensagem) {
        assertThatThrownBy(() -> seletor.ler(bytes(linhas))).isInstanceOf(ArquivoInvalidoException.class)
                .hasMessageContaining(mensagem);
    }

    /** Header, lote com 2 créditos (A+B cada), trailer de lote e de arquivo. */
    private static List<String> cnab240() {
        List<String> l = new ArrayList<>();
        l.add(por(por(por(linha("99900000"), 33, "CONV01"), 143, "2"), 144, "29102026"));
        l.add(linha("99900011C30"));
        l.add(segmentoA(1, "1888001", "FULANO SOUZA", "000000000001000", "00"));
        l.add(segmentoB(2, "11122233344"));
        l.add(segmentoA(3, "0000021", "BELTRANA LIMA", "000000000002550", "AGAN"));
        l.add(segmentoB(4, "55566677788"));
        l.add(por(por(linha("99900015"), 18, "000006"), 24, "000000000000003550"));
        l.add(por(por(linha("99999999"), 18, "000001"), 24, "000008"));
        return l;
    }

    private static String segmentoA(int seq, String seuNumero, String nome, String centavos, String ocorrencias) {
        String l = linha("99900013" + String.format("%05d", seq) + "A");
        l = por(por(por(l, 24, "01234"), 30, "000000012345"), 42, "6");
        l = por(por(por(l, 44, nome), 74, seuNumero), 94, "28102026");
        return por(por(por(l, 120, centavos), 155, "29102026"), 231, ocorrencias);
    }

    private static String segmentoB(int seq, String cpf) {
        return por(linha("99900013" + String.format("%05d", seq) + "B"), 18, "1000" + cpf);
    }

    private static String linha(String inicio) {
        return inicio + " ".repeat(240 - inicio.length());
    }

    private static String por(String linha, int inicio, String valor) {
        return linha.substring(0, inicio - 1) + valor + linha.substring(inicio - 1 + valor.length());
    }

    private static byte[] bytes(List<String> linhas) {
        return (String.join("\r\n", linhas) + "\r\n").getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] real(String nome) throws IOException {
        Path p = DOCS_REF.resolve(nome);
        assumeTrue(Files.exists(p), "docs_ref ausente");
        return Files.readAllBytes(p);
    }
}
