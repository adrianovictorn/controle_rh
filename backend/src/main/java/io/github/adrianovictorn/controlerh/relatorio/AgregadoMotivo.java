package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia;

import java.math.BigDecimal;

/** Itens divergentes agrupados por motivo. Somas nulas quando o grupo não tem valores. */
public record AgregadoMotivo(MotivoDivergencia motivo, Long quantidade, BigDecimal somaPrevisto, BigDecimal somaRetorno) {
}
