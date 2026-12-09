package io.github.adrianovictorn.controlerh.common;

import java.util.Map;

/** Nome dos bancos pelo código de compensação (COMPE), para identificar a origem dos arquivos de retorno. */
public final class Bancos {

    private static final Map<String, String> NOMES = Map.ofEntries(
            Map.entry("001", "Banco do Brasil"),
            Map.entry("004", "Banco do Nordeste"),
            Map.entry("033", "Santander"),
            Map.entry("037", "Banpará"),
            Map.entry("041", "Banrisul"),
            Map.entry("070", "BRB"),
            Map.entry("077", "Inter"),
            Map.entry("104", "Caixa Econômica Federal"),
            Map.entry("237", "Bradesco"),
            Map.entry("260", "Nubank"),
            Map.entry("336", "C6 Bank"),
            Map.entry("341", "Itaú"),
            Map.entry("422", "Safra"),
            Map.entry("745", "Citibank"),
            Map.entry("748", "Sicredi"),
            Map.entry("756", "Sicoob"));

    private Bancos() {
    }

    /** {@code 237} → {@code Bradesco}; código fora da tabela → nulo. */
    public static String nome(String codigo) {
        return codigo == null ? null : NOMES.get(codigo.strip());
    }

    /** {@code 237} → {@code 237 - Bradesco}; código fora da tabela → só o código. */
    public static String descricao(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        String nome = nome(codigo);
        return nome == null ? codigo.strip() : codigo.strip() + " - " + nome;
    }
}
