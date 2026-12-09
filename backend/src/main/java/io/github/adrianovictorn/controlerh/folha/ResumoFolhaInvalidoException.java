package io.github.adrianovictorn.controlerh.folha;

/**
 * PDF de resumo que não pôde ser lido ou cujos totais não fecham. A mensagem nunca contém nomes ou valores individuais.
 */
public class ResumoFolhaInvalidoException extends RuntimeException {

    private final int pagina;

    public ResumoFolhaInvalidoException(int pagina, String mensagem) {
        super(pagina > 0 ? "Página " + pagina + ": " + mensagem : mensagem);
        this.pagina = pagina;
    }

    /** Página (1-based) onde o problema foi detectado; 0 quando se refere ao arquivo inteiro. */
    public int getPagina() {
        return pagina;
    }
}
