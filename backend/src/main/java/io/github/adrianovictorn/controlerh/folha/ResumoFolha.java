package io.github.adrianovictorn.controlerh.folha;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Conteúdo validado do PDF "Servidores Provento X Desconto X Líquido" (resumo por centro de custo).
 *
 * @param regime regime informado no cabeçalho do relatório (ex.: "2 - Cargo Efetivo")
 * @param avisos situações que não impedem a importação (ex.: linha sem nome do servidor)
 */
public record ResumoFolha(
        YearMonth competencia,
        String tipoFolha,
        int numeroFolha,
        String regime,
        List<Secao> secoes,
        List<String> avisos) {

    public ResumoFolha {
        secoes = List.copyOf(secoes);
        avisos = List.copyOf(avisos);
    }

    public List<Linha> linhas() {
        return secoes.stream().flatMap(s -> s.linhas().stream()).toList();
    }

    public BigDecimal totalLiquido() {
        return secoes.stream().map(Secao::totalLiquido).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Um centro de custo com seus servidores e os totais impressos no rodapé. */
    public record Secao(
            int codigoCentroCusto,
            String descricaoCentroCusto,
            List<Linha> linhas,
            int totalFuncionarios,
            BigDecimal totalProvento,
            BigDecimal totalDesconto,
            BigDecimal totalLiquido) {

        public Secao {
            linhas = List.copyOf(linhas);
        }
    }

    /**
     * Uma linha de servidor.
     *
     * @param nome nulo quando o relatório não imprimiu o nome (acontece com nomes longos)
     */
    public record Linha(
            int pagina,
            int codigoCentroCusto,
            String matricula,
            String nome,
            String cargo,
            String cargoExercido,
            String regime,
            BigDecimal prevPropria,
            BigDecimal prevSocial,
            BigDecimal provento,
            BigDecimal desconto,
            BigDecimal liquido) {

        /** Não expõe nome nem valores. */
        @Override
        public String toString() {
            return "Linha[pagina=" + pagina + ", centroCusto=" + codigoCentroCusto + ", matricula=" + matricula + "]";
        }
    }
}
