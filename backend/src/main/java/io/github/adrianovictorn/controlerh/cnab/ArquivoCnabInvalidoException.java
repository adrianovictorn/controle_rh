package io.github.adrianovictorn.controlerh.cnab;

/**
 * Arquivo CNAB que não respeita o layout esperado. A mensagem nunca contém dados pessoais.
 */
public class ArquivoCnabInvalidoException extends RuntimeException {

    private final int linha;

    public ArquivoCnabInvalidoException(int linha, String mensagem) {
        super(linha > 0 ? "Linha " + linha + ": " + mensagem : mensagem);
        this.linha = linha;
    }

    /** Número da linha (1-based) onde o erro foi detectado; 0 quando se refere ao arquivo inteiro. */
    public int getLinha() {
        return linha;
    }
}
