package io.github.adrianovictorn.controlerh.common;

/**
 * Mascaramento de dados pessoais para exibição e logs (LGPD).
 */
public final class Mascaramento {

    private Mascaramento() {
    }

    /** {@code 0007430} + dígito {@code 6} → {@code ****4306}. */
    public static String conta(String conta, String digito) {
        String completa = (conta == null ? "" : conta.strip()) + (digito == null ? "" : digito.strip());
        if (completa.length() <= 4) {
            return "****";
        }
        return "****" + completa.substring(completa.length() - 4);
    }

    /** {@code 12345678901} → {@code ***.***.789-**}. */
    public static String cpf(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            return null;
        }
        String digitos = cpf.replaceAll("\\D", "");
        if (digitos.length() != 11) {
            return "***.***.***-**";
        }
        return "***.***." + digitos.substring(6, 9) + "-**";
    }
}
