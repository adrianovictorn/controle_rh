package io.github.adrianovictorn.controlerh.folha;

import io.github.adrianovictorn.controlerh.conciliacao.TotaisConciliacao;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Resumo do que a importação do PDF fez, para a tela. Transferências e reativações trazem matrícula e nome (os
 * mesmos já exibidos na conciliação); a auditoria grava só as quantidades.
 *
 * @param transferencias          servidores cuja lotação mudou com este resumo
 * @param reativados              servidores inativos ou desligados que voltaram a constar na folha
 * @param possiveisDesligamentos  servidores que estavam na folha anterior deste regime e não estão nesta;
 *                                aguardam confirmação em Servidores
 * @param lancamentosSubstituidos lançamentos da mesma folha que existiam (de um resumo anterior) e foram trocados
 */
public record ResultadoImportacaoResumo(
        Long importacaoId,
        YearMonth competencia,
        String regime,
        int centrosCusto,
        int centrosCustoNovos,
        int servidoresNovos,
        int servidoresAtualizados,
        int lancamentos,
        int lancamentosSubstituidos,
        BigDecimal totalLiquido,
        TotaisConciliacao conciliacao,
        List<String> avisos,
        List<Transferencia> transferencias,
        List<ServidorAfetado> reativados,
        int possiveisDesligamentos) {

    public record Transferencia(String matricula, String nome, String de, String para) {

        @Override
        public String toString() {
            return "Transferencia[de=" + de + ", para=" + para + "]";
        }
    }

    public record ServidorAfetado(String matricula, String nome) {

        @Override
        public String toString() {
            return "ServidorAfetado[]";
        }
    }
}
