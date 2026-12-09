package io.github.adrianovictorn.controlerh.cnab;

import java.math.BigDecimal;
import java.util.List;

/**
 * Arquivo de retorno já validado: header, detalhes e trailer consistentes entre si.
 */
public record ArquivoRetorno(HeaderRetorno header, List<DetalheRetorno> detalhes, BigDecimal valorTotal) {

    public ArquivoRetorno {
        detalhes = List.copyOf(detalhes);
    }
}
