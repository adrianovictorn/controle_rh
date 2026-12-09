package io.github.adrianovictorn.controlerh.common;

import java.nio.charset.StandardCharsets;

public final class Senhas {

    /** O BCrypt considera no máximo 72 <b>bytes</b>; caracteres acentuados ocupam 2 em UTF-8. */
    public static final int MAX_BYTES = 72;

    private Senhas() {
    }

    public static boolean excedeLimite(String senha) {
        return senha != null && senha.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
    }

    public static void validarNova(String senha) {
        if (excedeLimite(senha)) {
            throw new RequisicaoInvalidaException("a senha excede " + MAX_BYTES
                    + " bytes (caracteres acentuados contam como 2)");
        }
    }
}
