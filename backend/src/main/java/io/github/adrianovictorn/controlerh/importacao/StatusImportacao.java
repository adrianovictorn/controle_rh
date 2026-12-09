package io.github.adrianovictorn.controlerh.importacao;

public enum StatusImportacao {
    CONCLUIDA,
    /** O arquivo foi recusado na validação; nenhum dado dele foi gravado. */
    REJEITADA,
    /** Excluída pelo ADMIN por ter sido importada por engano: os dados dela foram apagados; a linha fica no histórico. */
    EXCLUIDA
}
