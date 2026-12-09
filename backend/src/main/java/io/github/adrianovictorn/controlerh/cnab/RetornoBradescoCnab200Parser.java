package io.github.adrianovictorn.controlerh.cnab;

import io.github.adrianovictorn.controlerh.common.Bancos;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;

/**
 * Leitor do arquivo de <b>retorno</b> CNAB 200 do Bradesco para crédito em conta (folha de pagamento).
 * Layout documentado em {@code docs/01-analise-documentos.md}.
 *
 * <p>O arquivo inteiro é validado antes de ser devolvido: tamanho das linhas, ordem dos registros,
 * sequenciais e soma do trailer. Classe sem estado e thread-safe.
 */
public class RetornoBradescoCnab200Parser {

    public static final int TAMANHO_LINHA = 200;
    public static final String BANCO_BRADESCO = "237";

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("ddMMuuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    public ArquivoRetorno parse(InputStream entrada) {
        List<String> linhas = lerLinhas(entrada);
        if (!linhas.isEmpty()) {
            recusarOutroLayout(linhas.getFirst());
        }
        if (linhas.size() < 2) {
            throw new ArquivoCnabInvalidoException(0, "arquivo vazio ou sem trailer");
        }
        for (int i = 0; i < linhas.size(); i++) {
            if (linhas.get(i).length() != TAMANHO_LINHA) {
                throw new ArquivoCnabInvalidoException(i + 1,
                        "tamanho " + linhas.get(i).length() + ", esperado " + TAMANHO_LINHA);
            }
            int sequencial = inteiro(linhas.get(i), 195, 200, i + 1, "sequencial");
            if (sequencial != i + 1) {
                throw new ArquivoCnabInvalidoException(i + 1,
                        "sequencial " + sequencial + " fora de ordem, esperado " + (i + 1));
            }
        }

        HeaderRetorno header = lerHeader(linhas.getFirst());

        List<DetalheRetorno> detalhes = new ArrayList<>();
        for (int i = 1; i < linhas.size() - 1; i++) {
            detalhes.add(lerDetalhe(linhas.get(i), i + 1));
        }

        int numeroTrailer = linhas.size();
        String trailer = linhas.getLast();
        if (trailer.charAt(0) != '9') {
            throw new ArquivoCnabInvalidoException(numeroTrailer,
                    "último registro deveria ser o trailer (tipo 9), encontrado tipo " + trailer.charAt(0));
        }
        BigDecimal totalTrailer = valor(trailer, 2, 14, numeroTrailer, "valor total do trailer");
        BigDecimal somaDetalhes = detalhes.stream().map(DetalheRetorno::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalTrailer.compareTo(somaDetalhes) != 0) {
            throw new ArquivoCnabInvalidoException(numeroTrailer,
                    "valor total do trailer (" + totalTrailer + ") difere da soma dos detalhes (" + somaDetalhes + ")");
        }
        return new ArquivoRetorno(header, detalhes, totalTrailer);
    }

    /**
     * Arquivo de outro layout (CNAB 240 ou 400): diz de que banco ele é, em vez de só reclamar do tamanho.
     * No CNAB 240 o banco fica nas posições 1-3; no CNAB 400, como no 200, nas posições 77-79.
     */
    private static void recusarOutroLayout(String header) {
        String banco = switch (header.length()) {
            case 240 -> header.substring(0, 3);
            case 400 -> header.substring(76, 79);
            default -> null;
        };
        if (banco != null && banco.chars().allMatch(Character::isDigit)) {
            throw new ArquivoCnabInvalidoException(1, "arquivo CNAB " + header.length() + " do banco "
                    + Bancos.descricao(banco) + "; por enquanto só o retorno CNAB 200 do "
                    + Bancos.descricao(BANCO_BRADESCO) + " é aceito");
        }
    }

    private HeaderRetorno lerHeader(String l) {
        if (l.charAt(0) != '0') {
            throw new ArquivoCnabInvalidoException(1, "primeiro registro deveria ser o header (tipo 0)");
        }
        String literal = campo(l, 3, 9);
        if ("REMESSA".equals(literal)) {
            throw new ArquivoCnabInvalidoException(1,
                    "este é um arquivo de REMESSA (enviado ao banco); importe o arquivo de RETORNO");
        }
        if (!"RETORNO".equals(literal) || l.charAt(1) != '1') {
            throw new ArquivoCnabInvalidoException(1, "header não identifica um arquivo de retorno (pos. 2-9)");
        }
        String banco = campo(l, 77, 79);
        if (!BANCO_BRADESCO.equals(banco)) {
            throw new ArquivoCnabInvalidoException(1, "arquivo do banco " + Bancos.descricao(banco)
                    + "; por enquanto só o retorno do " + Bancos.descricao(BANCO_BRADESCO) + " é aceito");
        }
        return new HeaderRetorno(
                campo(l, 10, 11),
                campo(l, 27, 31),
                campo(l, 47, 51).strip(),
                campo(l, 52, 76).strip(),
                banco,
                data(l, 95, 102, 1, "data de gravação"),
                data(l, 111, 118, 1, "data do crédito"));
    }

    private DetalheRetorno lerDetalhe(String l, int numero) {
        if (l.charAt(0) != '1') {
            throw new ArquivoCnabInvalidoException(numero,
                    "registro de detalhe (tipo 1) esperado, encontrado tipo " + l.charAt(0));
        }
        String matricula = campo(l, 121, 126);
        exigirDigitos(matricula, numero, "matrícula (pos. 121-126)");
        String ocorrencias = campo(l, 143, 150);
        if (!ocorrencias.isBlank() && !ocorrencias.matches("[0-9A-Z ]{8}")) {
            throw new ArquivoCnabInvalidoException(numero, "códigos de ocorrência inválidos (pos. 143-150)");
        }
        return new DetalheRetorno(
                numero,
                inteiro(l, 195, 200, numero, "sequencial"),
                campo(l, 63, 67),
                campo(l, 68, 72),
                campo(l, 73, 79),
                campo(l, 80, 80),
                campo(l, 83, 120).strip(),
                matricula,
                valor(l, 127, 139, numero, "valor do crédito (pos. 127-139)"),
                campo(l, 140, 142),
                ocorrencias);
    }

    private static List<String> lerLinhas(InputStream entrada) {
        // Arquivos bancários são gravados em ISO-8859-1; cada byte vira exatamente um caractere,
        // então as posições do layout continuam válidas.
        try (BufferedReader leitor = new BufferedReader(new InputStreamReader(entrada, StandardCharsets.ISO_8859_1))) {
            List<String> linhas = new ArrayList<>();
            String linha;
            while ((linha = leitor.readLine()) != null) {
                linhas.add(linha);
            }
            // Tolera linhas em branco ao final do arquivo (ex.: CRLF extra ou caractere de fim de arquivo 0x1A).
            while (!linhas.isEmpty() && linhas.getLast().replace("\u001A", "").isBlank()) {
                linhas.removeLast();
            }
            return linhas;
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao ler arquivo de retorno", e);
        }
    }

    /** Campo por posição 1-based e inclusiva, como nos manuais CNAB. */
    static String campo(String linha, int inicio, int fim) {
        return linha.substring(inicio - 1, fim);
    }

    private static int inteiro(String linha, int inicio, int fim, int numero, String nome) {
        String bruto = campo(linha, inicio, fim);
        exigirDigitos(bruto, numero, nome);
        return Integer.parseInt(bruto);
    }

    private static BigDecimal valor(String linha, int inicio, int fim, int numero, String nome) {
        String bruto = campo(linha, inicio, fim);
        exigirDigitos(bruto, numero, nome);
        return new BigDecimal(new BigInteger(bruto), 2);
    }

    private static LocalDate data(String linha, int inicio, int fim, int numero, String nome) {
        String bruto = campo(linha, inicio, fim);
        if (bruto.isBlank() || bruto.chars().allMatch(c -> c == '0')) {
            return null;
        }
        try {
            return LocalDate.parse(bruto, DATA);
        } catch (DateTimeParseException e) {
            throw new ArquivoCnabInvalidoException(numero, nome + " inválida: " + bruto);
        }
    }

    private static void exigirDigitos(String valor, int numero, String nome) {
        if (valor.isEmpty() || !valor.chars().allMatch(Character::isDigit)) {
            throw new ArquivoCnabInvalidoException(numero, nome + " deveria ser numérico");
        }
    }
}
