package io.github.adrianovictorn.multibanco.modelo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Arquivo de retorno já validado, independente do layout de origem. */
public record RetornoPadronizado(
        String layout,
        Convenio convenio,
        LocalDate dataGravacao,
        LocalDate dataCredito,
        List<CreditoRetorno> creditos,
        BigDecimal valorTotal) {

    public RetornoPadronizado {
        creditos = List.copyOf(creditos);
    }
}
