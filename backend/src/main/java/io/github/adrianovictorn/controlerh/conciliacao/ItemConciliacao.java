package io.github.adrianovictorn.controlerh.conciliacao;

import java.math.BigDecimal;

/**
 * Uma linha da tela de conciliação. Campos de id ficam nulos quando o lado correspondente não existe
 * (ex.: {@code servidorId} nulo em SEM_CADASTRO; {@code ocorrenciaId} nulo em SEM_RETORNO).
 */
public record ItemConciliacao(
        String matriculaBanco,
        Long servidorId,
        Long centroCustoId,
        Long lancamentoId,
        Long ocorrenciaId,
        StatusConciliacao status,
        MotivoDivergencia motivo,
        boolean alertaNome,
        BigDecimal valorPrevisto,
        BigDecimal valorRetorno) {
}
