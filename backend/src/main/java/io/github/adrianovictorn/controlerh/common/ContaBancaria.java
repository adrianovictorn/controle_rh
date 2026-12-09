package io.github.adrianovictorn.controlerh.common;

/**
 * Conta bancária completa para documentos e telas restritos ao ADMIN (dado pessoal, LGPD).
 * Para logs e para o perfil OPERADOR, use {@link Mascaramento#conta(String, String)}.
 */
public final class ContaBancaria {

    private ContaBancaria() {
    }

    /** Agência como veio do banco, sem brancos; nulo se não houver crédito no retorno. */
    public static String agencia(String agencia) {
        return vazio(agencia) ? null : agencia.strip();
    }

    /** {@code 0007430} + dígito {@code 6} → {@code 0007430-6}; nulo se não houver crédito no retorno. */
    public static String conta(String conta, String digito) {
        if (vazio(conta)) {
            return null;
        }
        return vazio(digito) ? conta.strip() : conta.strip() + "-" + digito.strip();
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}
