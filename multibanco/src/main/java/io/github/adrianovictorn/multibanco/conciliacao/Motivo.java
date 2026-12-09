package io.github.adrianovictorn.multibanco.conciliacao;

public enum Motivo {
    SEM_CADASTRO, SEM_RETORNO, FORA_DA_FOLHA, VALOR_DIVERGENTE, MATRICULA_AMBIGUA,
    /** Novo: matrícula e CPF do crédito apontam para pessoas diferentes. */
    IDENTIFICADORES_CONFLITANTES,
    /** Novo: mais de um crédito não rejeitado para o mesmo servidor, no mesmo banco ou em bancos diferentes. */
    PAGAMENTO_MULTIPLO
}
