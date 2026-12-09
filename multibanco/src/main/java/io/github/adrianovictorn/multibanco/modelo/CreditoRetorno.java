package io.github.adrianovictorn.multibanco.modelo;

import java.math.BigDecimal;
import java.util.List;

/** Um crédito do retorno, igual para todos os bancos. */
public record CreditoRetorno(
        int linha,
        List<Identificador> identificadores,
        String nomeFavorecido,
        String agencia,
        String conta,
        String digitoConta,
        BigDecimal valor,
        List<String> codigosOcorrencia) {

    public CreditoRetorno {
        identificadores = List.copyOf(identificadores);
        codigosOcorrencia = List.copyOf(codigosOcorrencia);
    }

    /** Nunca expõe nome, conta ou identificador. */
    @Override
    public String toString() {
        return "CreditoRetorno[linha=" + linha + ", ocorrencias=" + codigosOcorrencia + "]";
    }
}
