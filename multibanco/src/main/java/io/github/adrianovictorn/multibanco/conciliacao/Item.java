package io.github.adrianovictorn.multibanco.conciliacao;

import java.math.BigDecimal;
import java.util.List;

/**
 * Uma linha da conciliação. Há um item por servidor; créditos sem servidor geram um item cada.
 *
 * @param valorRetorno   soma dos créditos não rejeitados; se todos foram rejeitados, a soma deles
 * @param alertaConvenio o crédito veio por um convênio diferente do cadastrado para o servidor
 */
public record Item(Long servidorId, Long lancamentoId, List<Long> creditoIds, Status status, Motivo motivo,
                   boolean alertaNome, boolean alertaConvenio, BigDecimal valorPrevisto, BigDecimal valorRetorno) {
}
