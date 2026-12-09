package io.github.adrianovictorn.controlerh.common;

public final class Cpf {

    private Cpf() {
    }

    /** Valida formato e dígitos verificadores. Aceita com ou sem pontuação. */
    public static boolean valido(String cpf) {
        if (cpf == null) {
            return false;
        }
        String d = cpf.replaceAll("[.\\-\\s]", "");
        if (!d.matches("\\d{11}") || d.chars().distinct().count() == 1) {
            return false;
        }
        return digito(d, 9) == d.charAt(9) - '0' && digito(d, 10) == d.charAt(10) - '0';
    }

    private static int digito(String d, int posicao) {
        int soma = 0;
        for (int i = 0; i < posicao; i++) {
            soma += (d.charAt(i) - '0') * (posicao + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
