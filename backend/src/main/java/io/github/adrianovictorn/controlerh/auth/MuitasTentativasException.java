package io.github.adrianovictorn.controlerh.auth;

/** Login bloqueado temporariamente após falhas seguidas (HTTP 429). */
public class MuitasTentativasException extends RuntimeException {

    public MuitasTentativasException(long minutos) {
        super("muitas tentativas de login sem sucesso; tente novamente em até " + minutos + " minutos");
    }
}
