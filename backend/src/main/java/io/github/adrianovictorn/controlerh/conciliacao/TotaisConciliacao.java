package io.github.adrianovictorn.controlerh.conciliacao;

import java.time.LocalDate;
import java.util.List;

/** Contagem por status da conciliação de uma competência. */
public record TotaisConciliacao(LocalDate competencia, int total, int pagos, int rejeitados, int pendentes,
                                int divergentes) {

    static TotaisConciliacao de(LocalDate competencia, List<ItemConciliacao> itens) {
        return new TotaisConciliacao(competencia, itens.size(),
                contar(itens, StatusConciliacao.PAGO), contar(itens, StatusConciliacao.REJEITADO),
                contar(itens, StatusConciliacao.PENDENTE), contar(itens, StatusConciliacao.DIVERGENTE));
    }

    private static int contar(List<ItemConciliacao> itens, StatusConciliacao status) {
        return (int) itens.stream().filter(i -> i.status() == status).count();
    }
}
