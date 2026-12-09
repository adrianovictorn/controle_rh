package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.conciliacao.StatusConciliacao;

import java.math.BigDecimal;

/**
 * Uma linha da agregação {@code centro de custo × status}. Centro de custo nulo = crédito sem cadastro.
 *
 * @param somaReferencia soma de {@code coalesce(valor previsto, valor do retorno)}
 */
public record AgregadoStatus(
        Long centroCustoId,
        Integer codigo,
        String descricao,
        StatusConciliacao status,
        Long quantidade,
        BigDecimal somaPrevisto,
        BigDecimal somaRetorno,
        BigDecimal somaReferencia) {
}
