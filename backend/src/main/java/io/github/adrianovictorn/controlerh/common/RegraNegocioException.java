package io.github.adrianovictorn.controlerh.common;

/** Violação de regra de negócio que o usuário pode corrigir (HTTP 422). */
public class RegraNegocioException extends RuntimeException {

    public RegraNegocioException(String mensagem) {
        super(mensagem);
    }
}
