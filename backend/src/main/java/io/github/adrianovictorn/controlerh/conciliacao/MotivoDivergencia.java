package io.github.adrianovictorn.controlerh.conciliacao;

/** Por que um item ficou DIVERGENTE. */
public enum MotivoDivergencia {
    /** Crédito no retorno cuja matrícula não existe no cadastro. */
    SEM_CADASTRO,
    /** Servidor esperado na folha sem crédito no retorno da competência. */
    SEM_RETORNO,
    /** Servidor cadastrado recebeu crédito, mas não consta na folha da competência. */
    FORA_DA_FOLHA,
    /** Crédito pago com valor diferente do líquido previsto. */
    VALOR_DIVERGENTE,
    /** Matrícula truncada pelo banco coincide com mais de um servidor. */
    MATRICULA_AMBIGUA
}
