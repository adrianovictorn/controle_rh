package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.conciliacao.TotaisConciliacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Resumo do que a importação do retorno fez. Sem dados pessoais.
 *
 * @param banco                banco de origem do arquivo (ex.: "237 - Bradesco")
 * @param criterioCompetencia  como a competência foi definida (ex.: "pela folha de 10/2026 (217 de 217 ...)")
 * @param codigosDesconhecidos códigos de ocorrência ausentes da tabela; os créditos com eles ficaram PENDENTE
 */
public record ResultadoImportacaoRetorno(
        Long importacaoId,
        String banco,
        YearMonth competencia,
        String criterioCompetencia,
        LocalDate dataCredito,
        int registros,
        BigDecimal valorTotal,
        List<String> codigosDesconhecidos,
        TotaisConciliacao conciliacao) {
}
