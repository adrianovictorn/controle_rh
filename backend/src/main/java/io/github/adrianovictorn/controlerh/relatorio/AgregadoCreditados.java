package io.github.adrianovictorn.controlerh.relatorio;

import java.math.BigDecimal;

/** Créditos que o banco deu como pagos. Soma nula quando não há nenhum. */
public record AgregadoCreditados(Long quantidade, BigDecimal soma) {
}
