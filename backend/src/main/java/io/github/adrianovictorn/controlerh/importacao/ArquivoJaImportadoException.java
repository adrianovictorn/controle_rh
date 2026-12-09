package io.github.adrianovictorn.controlerh.importacao;

/** O mesmo arquivo (mesmo SHA-256) já foi importado com sucesso. */
public class ArquivoJaImportadoException extends RuntimeException {

    private final Long importacaoId;

    public ArquivoJaImportadoException(Long importacaoId) {
        super("este arquivo já foi importado (importação " + importacaoId + ")");
        this.importacaoId = importacaoId;
    }

    public Long getImportacaoId() {
        return importacaoId;
    }
}
