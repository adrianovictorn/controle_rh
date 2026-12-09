package io.github.adrianovictorn.controlerh.common;

/**
 * Requisição inválida com mensagem pensada para o usuário (HTTP 400). Outras {@link IllegalArgumentException}
 * recebem resposta genérica, porque sua mensagem pode vir de bibliotecas e conter dados internos.
 */
public class RequisicaoInvalidaException extends RuntimeException {

    public RequisicaoInvalidaException(String mensagem) {
        super(mensagem);
    }
}
