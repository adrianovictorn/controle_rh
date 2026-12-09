package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.cnab.ArquivoRetorno;
import io.github.adrianovictorn.controlerh.cnab.DetalheRetorno;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Decide a competência de um retorno comparando seus créditos com as folhas já importadas.
 *
 * <p>Pontuação por competência: créditos com mesma matrícula <b>e</b> mesmo valor do líquido (principal) e
 * créditos cuja matrícula está na folha (secundária). Empate (salários iguais em meses seguidos) é resolvido
 * pelo mês mais próximo da data do crédito. Função pura, testável sem banco.
 */
public final class DefinicaoCompetencia {

    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MM/yyyy");

    /** Um lançamento da folha reduzido ao necessário para comparar com o retorno. */
    public record LancamentoComparavel(LocalDate competencia, String matriculaBanco, BigDecimal liquido) {
    }

    /** @param criterio frase para o usuário explicando como a competência foi definida */
    public record Resultado(YearMonth competencia, String criterio) {
    }

    private record Pontuacao(YearMonth competencia, int mesmoValor, int mesmaMatricula) {
    }

    private DefinicaoCompetencia() {
    }

    /**
     * @throws RegraNegocioException se a competência informada contradiz as folhas, ou se não há folha
     *                               correspondente e nenhuma competência foi informada
     */
    public static Resultado definir(ArquivoRetorno arquivo, YearMonth informada, List<LancamentoComparavel> folhas) {
        List<DetalheRetorno> creditos = arquivo.detalhes();
        int total = creditos.size();
        Map<YearMonth, Pontuacao> pontos = pontuar(creditos, folhas);
        YearMonth referencia = mesDoCredito(arquivo);

        Pontuacao melhor = pontos.values().stream()
                .filter(p -> p.mesmaMatricula() > 0)
                .min(Comparator.comparingInt((Pontuacao p) -> -p.mesmoValor())
                        .thenComparingInt(p -> -p.mesmaMatricula())
                        .thenComparingLong(p -> distancia(p.competencia(), referencia)))
                .orElse(null);

        if (melhor == null) {
            if (informada != null) {
                return new Resultado(informada, "informada no envio (nenhuma folha importada corresponde a este retorno)");
            }
            throw new RegraNegocioException("nenhum resumo da folha importado corresponde a este retorno. "
                    + "Importe primeiro o resumo (PDF) da competência ou informe a competência no envio.");
        }

        if (informada == null || informada.equals(melhor.competencia())) {
            return new Resultado(melhor.competencia(), "pela folha de " + mes(melhor.competencia()) + " ("
                    + melhor.mesmoValor() + " de " + total + " créditos conferem em matrícula e valor)");
        }

        Pontuacao daInformada = pontos.getOrDefault(informada, new Pontuacao(informada, 0, 0));
        if (daInformada.mesmoValor() >= melhor.mesmoValor()) {
            return new Resultado(informada, "informada no envio (" + daInformada.mesmoValor() + " de " + total
                    + " créditos conferem com a folha de " + mes(informada) + ")");
        }
        throw new RegraNegocioException("a competência informada (" + mes(informada) + ") não corresponde a este retorno: "
                + daInformada.mesmoValor() + " de " + total + " créditos conferem com a folha de " + mes(informada)
                + ", contra " + melhor.mesmoValor() + " com a folha de " + mes(melhor.competencia())
                + ". Deixe a competência em branco para usar " + mes(melhor.competencia()) + ".");
    }

    private static Map<YearMonth, Pontuacao> pontuar(List<DetalheRetorno> creditos, List<LancamentoComparavel> folhas) {
        Map<YearMonth, Set<String>> matriculas = new HashMap<>();
        Map<YearMonth, Set<String>> matriculaValor = new HashMap<>();
        for (LancamentoComparavel l : folhas) {
            YearMonth c = YearMonth.from(l.competencia());
            matriculas.computeIfAbsent(c, k -> new HashSet<>()).add(l.matriculaBanco());
            matriculaValor.computeIfAbsent(c, k -> new HashSet<>()).add(chave(l.matriculaBanco(), l.liquido()));
        }
        Map<YearMonth, Pontuacao> pontos = new HashMap<>();
        for (YearMonth c : matriculas.keySet()) {
            int mesmoValor = 0;
            int mesmaMatricula = 0;
            for (DetalheRetorno d : creditos) {
                if (matriculas.get(c).contains(d.matriculaBanco())) {
                    mesmaMatricula++;
                    if (matriculaValor.get(c).contains(chave(d.matriculaBanco(), d.valor()))) {
                        mesmoValor++;
                    }
                }
            }
            pontos.put(c, new Pontuacao(c, mesmoValor, mesmaMatricula));
        }
        return pontos;
    }

    private static String chave(String matriculaBanco, BigDecimal valor) {
        return matriculaBanco + "|" + valor.stripTrailingZeros().toPlainString();
    }

    private static YearMonth mesDoCredito(ArquivoRetorno arquivo) {
        LocalDate data = arquivo.header().dataCredito() != null ? arquivo.header().dataCredito() : arquivo.header().dataGravacao();
        return data == null ? null : YearMonth.from(data);
    }

    /** Meses entre a competência e o mês do crédito; competências posteriores ao crédito pesam mais. */
    private static long distancia(YearMonth competencia, YearMonth credito) {
        if (credito == null) {
            return 0;
        }
        long meses = ChronoUnit.MONTHS.between(competencia, credito);
        return meses >= 0 ? meses : -meses * 2 + 1;
    }

    private static String mes(YearMonth c) {
        return c.format(MES);
    }
}
