package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.common.Bancos;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

public final class ImportacaoDto {

    private ImportacaoDto() {
    }

    /**
     * Linha do histórico: quem importou, quando, quantos registros e quantas divergências.
     *
     * @param banco  banco de origem do retorno (ex.: "237 - Bradesco"); nulo no resumo da folha
     * @param regime regime do resumo da folha (ex.: "14 - Efetivo Professores"); nulo no retorno
     */
    public record Historico(
            Long id,
            TipoImportacao tipo,
            StatusImportacao status,
            String nomeArquivo,
            String banco,
            String regime,
            YearMonth competencia,
            LocalDate dataCredito,
            int totalRegistros,
            BigDecimal valorTotal,
            int qtdPagos,
            int qtdRejeitados,
            int qtdPendentes,
            int qtdDivergencias,
            String mensagemErro,
            String usuario,
            Instant importadoEm,
            Instant excluidaEm,
            String excluidaPor) {

        static Historico de(Importacao i) {
            return new Historico(i.getId(), i.getTipo(), i.getStatus(), i.getNomeArquivo(),
                    Bancos.descricao(i.getBanco()), i.getRegime(),
                    i.getCompetencia() == null ? null : YearMonth.from(i.getCompetencia()),
                    i.getDataCredito(), i.getTotalRegistros(), i.getValorTotal(), i.getQtdPagos(),
                    i.getQtdRejeitados(), i.getQtdPendentes(), i.getQtdDivergencias(), i.getMensagemErro(),
                    i.getUsuario() == null ? null : i.getUsuario().getLogin(), i.getImportadoEm(),
                    i.getExcluidaEm(), i.getExcluidaPor() == null ? null : i.getExcluidaPor().getLogin());
        }
    }
}
