package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

/**
 * Totais pagos e rejeitados por centro de custo em uma competência. Só agregados: sem nomes, contas ou CPF.
 *
 * @param entidade       município emissor (app.relatorio.entidade); nulo se não configurado
 * @param semCentroCusto créditos do retorno sem servidor cadastrado (divergência SEM_CADASTRO); nulo se não houver
 * @param impedimentos   por que o documento ainda não pode ir ao TCM; vazio quando a competência está fechada
 */
public record RelatorioTotais(
        String entidade,
        YearMonth competencia,
        Instant geradoEm,
        List<Linha> centrosCusto,
        Linha semCentroCusto,
        Linha total,
        Conferencia conferencia,
        List<Divergencia> divergencias,
        List<String> impedimentos) {

    public RelatorioTotais {
        centrosCusto = List.copyOf(centrosCusto);
        divergencias = List.copyOf(divergencias);
        impedimentos = List.copyOf(impedimentos);
    }

    /** Com impedimentos, os arquivos saem marcados como prévia e trazem a conferência interna. */
    boolean ehPrevia() {
        return !impedimentos.isEmpty();
    }

    String avisoPrevia() {
        return "PRÉVIA — NÃO ENVIAR AO TCM: " + String.join("; ", impedimentos) + ".";
    }

    /**
     * Confronto entre a folha e o banco, independente do status de cada item.
     *
     * @param valorFolha             soma dos líquidos dos resumos importados, direto dos lançamentos
     * @param valorCreditado         soma dos créditos que o banco deu como pagos, inclusive os divergentes
     * @param diferenca              creditado menos folha
     * @param valorForaDaConciliacao parte da folha sem item na conciliação (matrícula ambígua ou segunda folha do
     *                               servidor no mês); por isso o previsto por centro de custo pode ser menor
     */
    public record Conferencia(BigDecimal valorFolha, int creditados, BigDecimal valorCreditado, BigDecimal diferenca,
                              BigDecimal valorForaDaConciliacao) {
    }

    public record Divergencia(MotivoDivergencia motivo, int quantidade, BigDecimal valorPrevisto, BigDecimal valorRetorno) {
    }

    /**
     * @param registros     itens da conciliação (servidores + créditos sem cadastro)
     * @param valorPrevisto soma dos líquidos da folha
     * @param valorPendente soma do valor previsto (ou do retorno, se não houver previsto) dos pendentes
     */
    public record Linha(
            Integer codigo,
            String descricao,
            int registros,
            int pagos,
            BigDecimal valorPago,
            int rejeitados,
            BigDecimal valorRejeitado,
            int pendentes,
            BigDecimal valorPendente,
            int divergentes,
            BigDecimal valorDivergente,
            BigDecimal valorPrevisto) {

        static Linha vazia(Integer codigo, String descricao) {
            return new Linha(codigo, descricao, 0, 0, BigDecimal.ZERO, 0, BigDecimal.ZERO, 0, BigDecimal.ZERO,
                    0, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        Linha somar(Linha o) {
            return new Linha(codigo, descricao, registros + o.registros, pagos + o.pagos, valorPago.add(o.valorPago),
                    rejeitados + o.rejeitados, valorRejeitado.add(o.valorRejeitado), pendentes + o.pendentes,
                    valorPendente.add(o.valorPendente), divergentes + o.divergentes,
                    valorDivergente.add(o.valorDivergente), valorPrevisto.add(o.valorPrevisto));
        }
    }
}
