package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia;
import io.github.adrianovictorn.controlerh.conciliacao.StatusConciliacao;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Formatação pt-BR dos relatórios. */
final class Formatos {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", PT_BR);
    private static final DateTimeFormatter COMPETENCIA = DateTimeFormatter.ofPattern("MM/yyyy", PT_BR);

    private Formatos() {
    }

    /** {@code 1133.23} → {@code R$ 1.133,23} (espaço comum, para caber em qualquer fonte). */
    static String moeda(BigDecimal valor) {
        DecimalFormat f = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(PT_BR));
        return "R$ " + f.format(valor);
    }

    static String motivo(MotivoDivergencia motivo) {
        return switch (motivo) {
            case SEM_CADASTRO -> "Crédito sem servidor cadastrado";
            case SEM_RETORNO -> "Sem crédito no retorno";
            case FORA_DA_FOLHA -> "Recebeu sem estar na folha";
            case VALOR_DIVERGENTE -> "Valor diferente do líquido";
            case MATRICULA_AMBIGUA -> "Matrícula ambígua";
        };
    }

    static String situacao(StatusConciliacao status) {
        return switch (status) {
            case PAGO -> "Pago";
            case REJEITADO -> "Rejeitado";
            case PENDENTE -> "Pendente";
            case DIVERGENTE -> "Divergente";
        };
    }

    static String inteiro(int valor) {
        return new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(PT_BR)).format(valor);
    }

    static String competencia(YearMonth competencia) {
        return competencia.format(COMPETENCIA);
    }

    static String dataHora(Instant instante) {
        return DATA_HORA.format(instante.atZone(FUSO));
    }
}
