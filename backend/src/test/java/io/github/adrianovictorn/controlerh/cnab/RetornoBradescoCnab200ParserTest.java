package io.github.adrianovictorn.controlerh.cnab;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RetornoBradescoCnab200ParserTest {

    private final RetornoBradescoCnab200Parser parser = new RetornoBradescoCnab200Parser();

    @Test
    void leHeaderDetalhesETrailer() {
        ArquivoRetorno arquivo = parser.parse(CnabTeste.retorno()
                .detalhe("177701", "FULANO DE TAL", "1133.23", "00000000")
                .detalhe("009311", "BELTRANA SILVA", "5225.98", "00000000")
                .stream());

        assertThat(arquivo.header().banco()).isEqualTo("237");
        assertThat(arquivo.header().codigoServico()).isEqualTo("03");
        assertThat(arquivo.header().codigoEmpresa()).isEqualTo("12345");
        assertThat(arquivo.header().dataCredito()).isEqualTo(LocalDate.of(2026, 10, 29));
        assertThat(arquivo.valorTotal()).isEqualByComparingTo("6359.21");
        assertThat(arquivo.detalhes()).hasSize(2);

        DetalheRetorno d = arquivo.detalhes().getFirst();
        assertThat(d.linha()).isEqualTo(2);
        assertThat(d.sequencial()).isEqualTo(2);
        assertThat(d.matriculaBanco()).isEqualTo("177701");
        assertThat(d.nomeFavorecido()).isEqualTo("FULANO DE TAL");
        assertThat(d.valor()).isEqualByComparingTo("1133.23");
        assertThat(d.valor().scale()).isEqualTo(2);
        assertThat(d.agencia()).isEqualTo("01234");
        assertThat(d.razaoConta()).isEqualTo("07050");
        assertThat(d.conta()).isEqualTo("0001234");
        assertThat(d.digitoConta()).isEqualTo("5");
        assertThat(d.codigoLancamento()).isEqualTo("298");
        assertThat(d.codigos()).containsExactly("00");
    }

    @Test
    void codigosDeOcorrenciaIgnoramPreenchimentoComZeros() {
        ArquivoRetorno arquivo = parser.parse(CnabTeste.retorno()
                .detalhe("000001", "A", "1.00", "BD000000")
                .detalhe("000002", "B", "1.00", "        ")
                .detalhe("000003", "C", "1.00", "0012AB00")
                .stream());
        assertThat(arquivo.detalhes().get(0).codigos()).containsExactly("BD");
        assertThat(arquivo.detalhes().get(1).codigos()).isEmpty();
        assertThat(arquivo.detalhes().get(2).codigos()).containsExactly("12", "AB");
    }

    @Test
    void recusaArquivoDeRemessaComMensagemClara() {
        assertThatThrownBy(() -> parser.parse(CnabTeste.retorno().literal("REMESSA")
                .detalhe("000001", "A", "1.00", "        ").stream()))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageContaining("REMESSA");
    }

    @Test
    void identificaOBancoDeUmArquivoCnab240NaoSuportado() {
        String header = "00100000" + " ".repeat(232);
        String detalhe = "00100013" + " ".repeat(232);
        assertThatThrownBy(() -> parser.parse(CnabTeste.stream(List.of(header, detalhe))))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageContaining("CNAB 240 do banco 001 - Banco do Brasil")
                .hasMessageContaining("237 - Bradesco");
    }

    @Test
    void identificaOBancoDeUmRetornoCnab200DeOutroBanco() {
        List<String> linhas = new ArrayList<>(CnabTeste.retorno().detalhe("000001", "A", "1.00", "00000000").linhas());
        String h = linhas.getFirst();
        linhas.set(0, h.substring(0, 76) + "341" + h.substring(79));
        assertThatThrownBy(() -> parser.parse(CnabTeste.stream(linhas)))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageContaining("arquivo do banco 341 - Itaú");
    }

    @Test
    void recusaLinhaComTamanhoErrado() {
        List<String> linhas = new ArrayList<>(CnabTeste.retorno().detalhe("000001", "A", "1.00", "00000000").linhas());
        linhas.set(1, linhas.get(1).substring(0, 199));
        assertThatThrownBy(() -> parser.parse(CnabTeste.stream(linhas)))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageStartingWith("Linha 2:")
                .hasMessageContaining("tamanho 199");
    }

    @Test
    void recusaTrailerComSomaDivergente() {
        assertThatThrownBy(() -> parser.parse(CnabTeste.retorno().totalTrailer("2.00")
                .detalhe("000001", "A", "1.00", "00000000").stream()))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageContaining("difere da soma");
    }

    @Test
    void recusaArquivoSemTrailer() {
        assertThatThrownBy(() -> parser.parse(CnabTeste.retorno().semTrailer()
                .detalhe("000001", "A", "1.00", "00000000")
                .detalhe("000002", "B", "1.00", "00000000").stream()))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageContaining("trailer");
    }

    @Test
    void recusaSequencialForaDeOrdem() {
        List<String> linhas = new ArrayList<>(CnabTeste.retorno()
                .detalhe("000001", "A", "1.00", "00000000")
                .detalhe("000002", "B", "1.00", "00000000").linhas());
        String trocada = linhas.get(1);
        linhas.set(1, linhas.get(2));
        linhas.set(2, trocada);
        assertThatThrownBy(() -> parser.parse(CnabTeste.stream(linhas)))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageContaining("sequencial");
    }

    @Test
    void recusaValorNaoNumericoSemExporDadosPessoais() {
        List<String> linhas = new ArrayList<>(CnabTeste.retorno().detalhe("000001", "NOME SIGILOSO", "1.00", "00000000").linhas());
        char[] l = linhas.get(1).toCharArray();
        l[130] = 'X';
        linhas.set(1, new String(l));
        assertThatThrownBy(() -> parser.parse(CnabTeste.stream(linhas)))
                .isInstanceOf(ArquivoCnabInvalidoException.class)
                .hasMessageContaining("valor do crédito")
                .hasMessageNotContaining("NOME SIGILOSO");
    }

    @Test
    void toStringDoDetalheMascaraConta() {
        DetalheRetorno d = parser.parse(CnabTeste.retorno()
                .detalhe("000001", "NOME SIGILOSO", "1.00", "00000000").stream()).detalhes().getFirst();
        assertThat(d.toString()).contains("****2345").doesNotContain("0001234").doesNotContain("NOME SIGILOSO");
    }

    @Test
    void valoresGrandesNaoPerdemPrecisao() {
        ArquivoRetorno arquivo = parser.parse(CnabTeste.retorno()
                .detalhe("000001", "A", "99999999999.99", "00000000").stream());
        assertThat(arquivo.valorTotal()).isEqualTo(new BigDecimal("99999999999.99"));
    }
}
