package io.github.adrianovictorn.multibanco.leitura;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;

/** Linhas do arquivo com acesso por posição 1-based e inclusiva, como nos manuais CNAB. */
public final class Linhas {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("ddMMuuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    /** Alguns sistemas gravam este caractere no fim do arquivo. */
    private static final String FIM_DE_ARQUIVO = String.valueOf((char) 0x1A);

    private final List<String> linhas;

    private Linhas(List<String> linhas) {
        this.linhas = linhas;
    }

    public static Linhas de(byte[] conteudo) {
        // ISO-8859-1: cada byte vira um caractere, então as posições continuam válidas.
        List<String> lidas = new ArrayList<>(new String(conteudo, StandardCharsets.ISO_8859_1).lines().toList());
        while (!lidas.isEmpty() && lidas.getLast().replace(FIM_DE_ARQUIVO, "").isBlank()) {
            lidas.removeLast();
        }
        return new Linhas(lidas);
    }

    public int total() {
        return linhas.size();
    }

    /** @param numero 1-based */
    public int tamanho(int numero) {
        return linhas.get(numero - 1).length();
    }

    public void exigirTamanho(int tamanho) {
        if (total() < 2) {
            throw new ArquivoInvalidoException(0, "arquivo vazio ou sem trailer");
        }
        for (int n = 1; n <= total(); n++) {
            if (tamanho(n) != tamanho) {
                throw new ArquivoInvalidoException(n, "tamanho " + tamanho(n) + ", esperado " + tamanho);
            }
        }
    }

    public String campo(int numero, int inicio, int fim) {
        return linhas.get(numero - 1).substring(inicio - 1, fim);
    }

    public String digitos(int numero, int inicio, int fim, String nome) {
        String bruto = campo(numero, inicio, fim);
        if (!bruto.matches("[0-9]+")) {
            throw new ArquivoInvalidoException(numero, nome + " deveria ser numérico");
        }
        return bruto;
    }

    public int inteiro(int numero, int inicio, int fim, String nome) {
        return Integer.parseInt(digitos(numero, inicio, fim, nome));
    }

    public BigDecimal valor(int numero, int inicio, int fim, String nome) {
        return new BigDecimal(new BigInteger(digitos(numero, inicio, fim, nome)), 2);
    }

    /** Nulo quando o campo está em branco ou zerado. */
    public LocalDate data(int numero, int inicio, int fim, String nome) {
        String bruto = campo(numero, inicio, fim);
        if (bruto.isBlank() || bruto.matches("0+")) {
            return null;
        }
        try {
            return LocalDate.parse(bruto, DATA);
        } catch (DateTimeParseException e) {
            throw new ArquivoInvalidoException(numero, nome + " inválida");
        }
    }

    /**
     * Separa códigos de ocorrência de 2 posições. {@code 00} só vale quando não há outro código, pois
     * nas demais posições é preenchimento.
     */
    public List<String> ocorrencias(int numero, int inicio, int fim) {
        String bruto = campo(numero, inicio, fim);
        if (!bruto.matches("[0-9A-Z ]*")) {
            throw new ArquivoInvalidoException(numero, "códigos de ocorrência inválidos (pos. " + inicio + "-" + fim + ")");
        }
        List<String> codigos = new ArrayList<>();
        for (int i = 0; i + 2 <= bruto.length(); i += 2) {
            String codigo = bruto.substring(i, i + 2).strip();
            if (!codigo.isEmpty()) {
                codigos.add(codigo);
            }
        }
        List<String> significativos = codigos.stream().filter(c -> !"00".equals(c)).distinct().toList();
        if (!significativos.isEmpty()) {
            return significativos;
        }
        return codigos.isEmpty() ? List.of() : List.of("00");
    }
}
