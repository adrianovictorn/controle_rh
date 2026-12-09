package io.github.adrianovictorn.controlerh.cnab;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Monta arquivos de retorno sintéticos (dados fictícios) respeitando o layout CNAB 200 Bradesco.
 */
public final class CnabTeste {

    private final List<char[]> linhas = new ArrayList<>();
    private String literal = "RETORNO";
    private boolean trailerAutomatico = true;
    private BigDecimal totalTrailer;

    public static CnabTeste retorno() {
        return new CnabTeste();
    }

    CnabTeste literal(String literal) {
        this.literal = literal;
        return this;
    }

    CnabTeste totalTrailer(String total) {
        this.totalTrailer = new BigDecimal(total);
        return this;
    }

    CnabTeste semTrailer() {
        this.trailerAutomatico = false;
        return this;
    }

    public CnabTeste detalhe(String matricula6, String nome, String valor, String ocorrencias) {
        char[] l = branco();
        put(l, 1, "1");
        put(l, 63, "01234");
        put(l, 68, "07050");
        put(l, 73, "0001234");
        put(l, 80, "5");
        put(l, 83, String.format("%-38s", nome));
        put(l, 121, matricula6);
        put(l, 127, centavos(new BigDecimal(valor)));
        put(l, 140, "298");
        put(l, 143, ocorrencias);
        linhas.add(l);
        return this;
    }

    public List<String> linhas() {
        List<String> saida = new ArrayList<>();
        char[] h = branco();
        put(h, 1, "01" + literal + "03CREDITO C/C    ");
        put(h, 27, "012340705000099990  12345MUNICIPIO FICTICIO       237BRADESCO       ");
        put(h, 95, "2910202601600BPI29102026 N");
        saida.add(new String(h));
        BigDecimal soma = BigDecimal.ZERO;
        for (char[] d : linhas) {
            saida.add(new String(d));
            soma = soma.add(new BigDecimal(new String(d, 126, 13)).movePointLeft(2));
        }
        if (trailerAutomatico) {
            char[] t = branco();
            put(t, 1, "9");
            put(t, 2, centavos(totalTrailer != null ? totalTrailer : soma));
            saida.add(new String(t));
        }
        for (int i = 0; i < saida.size(); i++) {
            char[] l = saida.get(i).toCharArray();
            put(l, 195, String.format("%06d", i + 1));
            saida.set(i, new String(l));
        }
        return saida;
    }

    public InputStream stream() {
        return stream(linhas());
    }

    static InputStream stream(List<String> linhas) {
        return new ByteArrayInputStream((String.join("\r\n", linhas) + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
    }

    private static String centavos(BigDecimal valor) {
        return String.format("%013d", valor.movePointRight(2).longValueExact());
    }

    private static char[] branco() {
        char[] l = new char[RetornoBradescoCnab200Parser.TAMANHO_LINHA];
        Arrays.fill(l, ' ');
        return l;
    }

    private static void put(char[] linha, int inicio, String valor) {
        valor.getChars(0, valor.length(), linha, inicio - 1);
    }
}
