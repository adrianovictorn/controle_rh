package io.github.adrianovictorn.controlerh.cnab;

import java.time.LocalDate;

/**
 * Header (tipo 0) do retorno CNAB 200 Bradesco de crédito em conta.
 */
public record HeaderRetorno(
        String codigoServico,
        String agenciaEmpresa,
        String codigoEmpresa,
        String nomeEmpresa,
        String banco,
        LocalDate dataGravacao,
        LocalDate dataCredito) {
}
