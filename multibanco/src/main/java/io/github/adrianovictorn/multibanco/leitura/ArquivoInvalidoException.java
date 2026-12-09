package io.github.adrianovictorn.multibanco.leitura;

/** Arquivo fora do layout esperado. A mensagem nunca contém dados pessoais. */
public class ArquivoInvalidoException extends RuntimeException {

    public ArquivoInvalidoException(int linha, String mensagem) {
        super(linha > 0 ? "Linha " + linha + ": " + mensagem : mensagem);
    }
}
