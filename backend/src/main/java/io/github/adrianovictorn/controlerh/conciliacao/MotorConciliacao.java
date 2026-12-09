package io.github.adrianovictorn.controlerh.conciliacao;

import io.github.adrianovictorn.controlerh.conciliacao.EntradaConciliacao.Lancamento;
import io.github.adrianovictorn.controlerh.conciliacao.EntradaConciliacao.Ocorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.EntradaConciliacao.Servidor;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cruza o que deveria ser pago (folha ou cadastro) com o que o banco devolveu (retorno) para uma competência.
 * Regras em {@code docs/03-modelo-dados-arquitetura.md}, seção 3. Função pura: a mesma entrada gera sempre
 * a mesma saída, ordenada por matrícula.
 */
public final class MotorConciliacao {

    private static final Set<String> PARTICULAS = Set.of("DE", "DA", "DO", "DAS", "DOS", "E");

    private record Esperado(Servidor servidor, Long lancamentoId, Long centroCustoId, BigDecimal valor) {
    }

    public List<ItemConciliacao> conciliar(EntradaConciliacao entrada) {
        Map<String, List<Servidor>> cadastroPorMatriculaBanco = entrada.cadastro().stream()
                .collect(Collectors.groupingBy(s -> Matriculas.paraBanco(s.matricula())));
        Map<Long, Esperado> esperados = esperados(entrada);
        List<Ocorrencia> vigentes = ocorrenciasVigentes(entrada.ocorrencias());

        Set<Long> atendidos = new HashSet<>();
        List<ItemConciliacao> itens = new ArrayList<>();

        for (Ocorrencia oc : vigentes) {
            List<Servidor> candidatos = cadastroPorMatriculaBanco.getOrDefault(oc.matriculaBanco(), List.of());
            if (candidatos.isEmpty()) {
                itens.add(divergente(oc, null, null, null, MotivoDivergencia.SEM_CADASTRO, false));
                continue;
            }
            Servidor servidor = escolher(candidatos, oc, esperados);
            if (servidor == null) {
                candidatos.forEach(s -> atendidos.add(s.id()));
                itens.add(divergente(oc, null, null, null, MotivoDivergencia.MATRICULA_AMBIGUA, false));
                continue;
            }
            atendidos.add(servidor.id());
            boolean alertaNome = alertaNome(servidor.nome(), oc.nomeFavorecido());
            Esperado esperado = esperados.get(servidor.id());
            if (esperado == null) {
                itens.add(divergente(oc, servidor.id(), servidor.centroCustoId(), null,
                        MotivoDivergencia.FORA_DA_FOLHA, alertaNome));
                continue;
            }
            itens.add(comRetorno(esperado, oc, alertaNome));
        }

        boolean haRetorno = !vigentes.isEmpty();
        for (Esperado esperado : esperados.values()) {
            if (atendidos.contains(esperado.servidor().id())) {
                continue;
            }
            itens.add(new ItemConciliacao(
                    Matriculas.paraBanco(esperado.servidor().matricula()),
                    esperado.servidor().id(), esperado.centroCustoId(), esperado.lancamentoId(), null,
                    haRetorno ? StatusConciliacao.DIVERGENTE : StatusConciliacao.PENDENTE,
                    haRetorno ? MotivoDivergencia.SEM_RETORNO : null,
                    false, esperado.valor(), null));
        }

        itens.sort(Comparator.comparing(ItemConciliacao::matriculaBanco)
                .thenComparing(i -> i.servidorId() == null ? Long.MIN_VALUE : i.servidorId()));
        return itens;
    }

    private static Map<Long, Esperado> esperados(EntradaConciliacao entrada) {
        Map<Long, Servidor> porId = entrada.cadastro().stream()
                .collect(Collectors.toMap(Servidor::id, s -> s, (a, b) -> a));
        Map<Long, Esperado> esperados = new LinkedHashMap<>();
        if (!entrada.folha().isEmpty()) {
            for (Lancamento l : entrada.folha()) {
                Servidor s = porId.get(l.servidorId());
                if (s == null) {
                    throw new IllegalArgumentException("lançamento " + l.id() + " aponta para servidor fora do cadastro");
                }
                esperados.putIfAbsent(s.id(), new Esperado(s, l.id(), l.centroCustoId(), l.liquido()));
            }
        } else {
            entrada.cadastro().stream().filter(Servidor::ativo)
                    .forEach(s -> esperados.put(s.id(), new Esperado(s, null, s.centroCustoId(), null)));
        }
        return esperados;
    }

    /** Para cada matrícula, vale o crédito do retorno importado por último (reprocessamento). */
    private static List<Ocorrencia> ocorrenciasVigentes(List<Ocorrencia> ocorrencias) {
        Comparator<Ocorrencia> cronologico = Comparator.comparingLong(Ocorrencia::ordem)
                .thenComparingInt(Ocorrencia::sequencial);
        return ocorrencias.stream()
                .collect(Collectors.toMap(Ocorrencia::matriculaBanco, o -> o,
                        (a, b) -> cronologico.compare(a, b) >= 0 ? a : b))
                .values().stream()
                .sorted(Comparator.comparing(Ocorrencia::matriculaBanco))
                .toList();
    }

    /** Resolve a matrícula truncada; desempata pelo valor previsto. Devolve {@code null} se continuar ambígua. */
    private static Servidor escolher(List<Servidor> candidatos, Ocorrencia oc, Map<Long, Esperado> esperados) {
        if (candidatos.size() == 1) {
            return candidatos.getFirst();
        }
        List<Servidor> mesmoValor = candidatos.stream()
                .filter(s -> {
                    Esperado e = esperados.get(s.id());
                    return e != null && e.valor() != null && e.valor().compareTo(oc.valor()) == 0;
                })
                .toList();
        return mesmoValor.size() == 1 ? mesmoValor.getFirst() : null;
    }

    private static ItemConciliacao comRetorno(Esperado esperado, Ocorrencia oc, boolean alertaNome) {
        StatusConciliacao status;
        MotivoDivergencia motivo = null;
        switch (oc.resultado()) {
            case REJEITADO -> status = StatusConciliacao.REJEITADO;
            case PENDENTE -> status = StatusConciliacao.PENDENTE;
            case PAGO -> {
                if (esperado.valor() != null && esperado.valor().compareTo(oc.valor()) != 0) {
                    status = StatusConciliacao.DIVERGENTE;
                    motivo = MotivoDivergencia.VALOR_DIVERGENTE;
                } else {
                    status = StatusConciliacao.PAGO;
                }
            }
            default -> throw new IllegalStateException("resultado desconhecido: " + oc.resultado());
        }
        return new ItemConciliacao(oc.matriculaBanco(), esperado.servidor().id(), esperado.centroCustoId(),
                esperado.lancamentoId(), oc.id(), status, motivo, alertaNome, esperado.valor(), oc.valor());
    }

    private static ItemConciliacao divergente(Ocorrencia oc, Long servidorId, Long centroCustoId, Long lancamentoId,
                                              MotivoDivergencia motivo, boolean alertaNome) {
        return new ItemConciliacao(oc.matriculaBanco(), servidorId, centroCustoId, lancamentoId, oc.id(),
                StatusConciliacao.DIVERGENTE, motivo, alertaNome, null, oc.valor());
    }

    /**
     * Sinaliza quando o titular da conta parece ser outra pessoa. O banco abrevia ou omite sobrenomes,
     * então basta coincidir o primeiro nome e pelo menos mais um nome significativo.
     */
    static boolean alertaNome(String nomeCadastro, String nomeFavorecido) {
        List<String> cadastro = tokens(nomeCadastro);
        List<String> favorecido = tokens(nomeFavorecido);
        if (cadastro.isEmpty() || favorecido.isEmpty()) {
            return false;
        }
        if (!Objects.equals(cadastro.getFirst(), favorecido.getFirst())) {
            return true;
        }
        if (cadastro.size() == 1 || favorecido.size() == 1) {
            return false;
        }
        Set<String> restoFavorecido = new HashSet<>(favorecido.subList(1, favorecido.size()));
        return cadastro.subList(1, cadastro.size()).stream().noneMatch(restoFavorecido::contains);
    }

    private static List<String> tokens(String nome) {
        if (nome == null) {
            return List.of();
        }
        String semAcento = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return Arrays.stream(semAcento.toUpperCase().split("[^A-Z]+"))
                .filter(t -> t.length() > 1 && !PARTICULAS.contains(t))
                .toList();
    }
}
