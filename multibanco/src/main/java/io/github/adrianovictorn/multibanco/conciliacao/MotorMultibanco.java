package io.github.adrianovictorn.multibanco.conciliacao;

import io.github.adrianovictorn.multibanco.conciliacao.Entrada.Credito;
import io.github.adrianovictorn.multibanco.conciliacao.Entrada.Lancamento;
import io.github.adrianovictorn.multibanco.conciliacao.Entrada.Servidor;
import io.github.adrianovictorn.multibanco.modelo.Convenio;
import io.github.adrianovictorn.multibanco.modelo.Identificador;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Conciliação com vários convênios. Função pura. */
public final class MotorMultibanco {

    private static final Set<String> PARTICULAS = Set.of("DE", "DA", "DO", "DAS", "DOS", "E");

    private record Esperado(Servidor servidor, Long lancamentoId, BigDecimal valor) {
    }

    /** Candidatos a dono do crédito; {@code conflito} quando matrícula e CPF se contradizem. */
    private record Busca(Credito credito, List<Servidor> candidatos, boolean conflito) {
    }

    private record Chave(Convenio convenio, Object quem) {
    }

    public List<Item> conciliar(Entrada entrada) {
        Map<Long, Esperado> esperados = esperados(entrada);
        List<Item> itens = new ArrayList<>();
        Map<Servidor, List<Credito>> porServidor = new TreeMap<>(Comparator.comparingLong(Servidor::id));
        Set<Long> atendidos = new HashSet<>();

        for (Busca b : vigentes(entrada)) {
            Servidor dono = b.conflito() || b.candidatos().isEmpty() ? null : escolher(b, esperados);
            if (dono != null) {
                atendidos.add(dono.id());
                porServidor.computeIfAbsent(dono, k -> new ArrayList<>()).add(b.credito());
                continue;
            }
            // Não se sabe quem recebeu: não acusar falta de retorno de nenhum dos candidatos.
            b.candidatos().forEach(s -> atendidos.add(s.id()));
            itens.add(semServidor(b.credito(), b.conflito() ? Motivo.IDENTIFICADORES_CONFLITANTES
                    : b.candidatos().isEmpty() ? Motivo.SEM_CADASTRO : Motivo.MATRICULA_AMBIGUA));
        }
        porServidor.forEach((s, creditos) -> itens.add(comCreditos(s, creditos, esperados.get(s.id()))));

        Set<Convenio> comRetorno = entrada.creditos().stream().map(Credito::convenio).collect(Collectors.toSet());
        for (Esperado e : esperados.values()) {
            if (!atendidos.contains(e.servidor().id())) {
                boolean falta = deveriaTerRetorno(e.servidor(), entrada.convenios(), comRetorno);
                itens.add(new Item(e.servidor().id(), e.lancamentoId(), List.of(),
                        falta ? Status.DIVERGENTE : Status.PENDENTE, falta ? Motivo.SEM_RETORNO : null,
                        false, false, e.valor(), null));
            }
        }
        itens.sort(Comparator.comparingLong((Item i) -> i.servidorId() == null ? Long.MIN_VALUE : i.servidorId())
                .thenComparingLong(i -> i.creditoIds().isEmpty() ? 0L : i.creditoIds().getFirst()));
        return itens;
    }

    /** Convênio conhecido: basta o retorno dele. Desconhecido: só quando todos os ativos já retornaram. */
    private static boolean deveriaTerRetorno(Servidor s, Set<Convenio> ativos, Set<Convenio> comRetorno) {
        if (s.convenio() != null) {
            return comRetorno.contains(s.convenio());
        }
        return !comRetorno.isEmpty() && comRetorno.containsAll(ativos);
    }

    private static Map<Long, Esperado> esperados(Entrada entrada) {
        Map<Long, Servidor> porId = entrada.cadastro().stream().collect(Collectors.toMap(Servidor::id, s -> s));
        Map<Long, Esperado> esperados = new LinkedHashMap<>();
        if (entrada.folha().isEmpty()) {
            entrada.cadastro().stream().filter(Servidor::ativo)
                    .forEach(s -> esperados.put(s.id(), new Esperado(s, null, null)));
            return esperados;
        }
        for (Lancamento l : entrada.folha()) {
            Servidor s = porId.get(l.servidorId());
            if (s == null) {
                throw new IllegalArgumentException("lançamento " + l.id() + " aponta para servidor fora do cadastro");
            }
            esperados.putIfAbsent(s.id(), new Esperado(s, l.id(), l.liquido()));
        }
        return esperados;
    }

    /**
     * Um reprocessamento substitui só os créditos anteriores do mesmo convênio e servidor. Créditos do mesmo
     * arquivo são todos mantidos. Quando o servidor é incerto, o valor entra na chave para não misturar pessoas.
     */
    private static List<Busca> vigentes(Entrada entrada) {
        Map<Chave, List<Busca>> grupos = new LinkedHashMap<>();
        for (Credito c : entrada.creditos()) {
            Busca b = buscar(c, entrada.cadastro());
            Object quem;
            if (!b.conflito() && b.candidatos().size() == 1) {
                quem = b.candidatos().getFirst().id();
            } else if (b.candidatos().isEmpty()) {
                quem = c.identificadores();
            } else {
                quem = List.of(c.identificadores(), c.valor().stripTrailingZeros());
            }
            grupos.computeIfAbsent(new Chave(c.convenio(), quem), k -> new ArrayList<>()).add(b);
        }
        List<Busca> vigentes = new ArrayList<>();
        for (List<Busca> grupo : grupos.values()) {
            long ultima = grupo.stream().mapToLong(b -> b.credito().ordem()).max().orElseThrow();
            grupo.stream().filter(b -> b.credito().ordem() == ultima).forEach(vigentes::add);
        }
        vigentes.sort(Comparator.comparingLong(b -> b.credito().id()));
        return vigentes;
    }

    private static Busca buscar(Credito c, List<Servidor> cadastro) {
        List<Identificador> matriculas = c.identificadores().stream()
                .filter(i -> i.tipo() != Identificador.Tipo.CPF).toList();
        String cpf = c.identificadores().stream().filter(i -> i.tipo() == Identificador.Tipo.CPF)
                .map(Identificador::valor).findFirst().orElse(null);
        List<Servidor> doCpf = cpf == null ? List.of() : cadastro.stream().filter(s -> cpf.equals(s.cpf())).toList();
        if (matriculas.isEmpty()) {
            return new Busca(c, doCpf, false);
        }
        List<Servidor> daMatricula = cadastro.stream()
                .filter(s -> matriculas.stream().allMatch(m -> m.correspondeMatricula(s.matricula()))).toList();
        if (daMatricula.isEmpty()) {
            // CPF conhecido com matrícula desconhecida: não ligar em silêncio a outro vínculo da pessoa.
            return new Busca(c, doCpf, !doCpf.isEmpty());
        }
        List<Servidor> confirmados = daMatricula.stream().filter(doCpf::contains).toList();
        if (!confirmados.isEmpty()) {
            return new Busca(c, confirmados, false);
        }
        List<Servidor> compativeis = daMatricula.stream()
                .filter(s -> cpf == null || (s.cpf() == null && doCpf.isEmpty())).toList();
        return compativeis.isEmpty() ? new Busca(c, daMatricula, true) : new Busca(c, compativeis, false);
    }

    /** Desempata pelo convênio e depois pelo valor previsto; nulo se continuar ambíguo. */
    private static Servidor escolher(Busca b, Map<Long, Esperado> esperados) {
        List<Servidor> candidatos = b.candidatos();
        Convenio convenio = b.credito().convenio();
        if (candidatos.size() > 1 && candidatos.stream().anyMatch(s -> convenio.equals(s.convenio()))) {
            // Quem não tem convênio cadastrado também pode ser o dono.
            candidatos = candidatos.stream().filter(s -> s.convenio() == null || convenio.equals(s.convenio())).toList();
        }
        if (candidatos.size() == 1) {
            return candidatos.getFirst();
        }
        List<Servidor> mesmoValor = candidatos.stream().filter(s -> {
            Esperado e = esperados.get(s.id());
            return e != null && e.valor() != null && e.valor().compareTo(b.credito().valor()) == 0;
        }).toList();
        return mesmoValor.size() == 1 ? mesmoValor.getFirst() : null;
    }

    private static Item comCreditos(Servidor s, List<Credito> creditos, Esperado esperado) {
        List<Credito> validos = creditos.stream().filter(c -> c.resultado() != Resultado.REJEITADO).toList();
        List<Credito> considerados = validos.isEmpty() ? creditos : validos;
        BigDecimal valor = considerados.stream().map(Credito::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal previsto = esperado == null ? null : esperado.valor();

        Status status = Status.DIVERGENTE;
        Motivo motivo = null;
        if (esperado == null) {
            motivo = Motivo.FORA_DA_FOLHA;
        } else if (validos.size() > 1) {
            motivo = Motivo.PAGAMENTO_MULTIPLO;
        } else if (validos.isEmpty()) {
            status = Status.REJEITADO;
        } else if (validos.getFirst().resultado() == Resultado.PENDENTE) {
            status = Status.PENDENTE;
        } else if (previsto != null && previsto.compareTo(valor) != 0) {
            motivo = Motivo.VALOR_DIVERGENTE;
        } else {
            status = Status.PAGO;
        }
        return new Item(s.id(), esperado == null ? null : esperado.lancamentoId(),
                creditos.stream().map(Credito::id).toList(), status, motivo,
                creditos.stream().anyMatch(c -> alertaNome(s.nome(), c.nomeFavorecido())),
                s.convenio() != null && considerados.stream().anyMatch(c -> !c.convenio().equals(s.convenio())),
                previsto, valor);
    }

    private static Item semServidor(Credito c, Motivo motivo) {
        return new Item(null, null, List.of(c.id()), Status.DIVERGENTE, motivo, false, false, null, c.valor());
    }

    /** Mesma regra do backend: basta coincidir o primeiro nome e mais um nome significativo. */
    static boolean alertaNome(String nomeCadastro, String nomeFavorecido) {
        List<String> cadastro = nomes(nomeCadastro);
        List<String> favorecido = nomes(nomeFavorecido);
        if (cadastro.isEmpty() || favorecido.isEmpty()) {
            return false;
        }
        if (!cadastro.getFirst().equals(favorecido.getFirst())) {
            return true;
        }
        if (cadastro.size() == 1 || favorecido.size() == 1) {
            return false;
        }
        Set<String> resto = new HashSet<>(favorecido.subList(1, favorecido.size()));
        return cadastro.subList(1, cadastro.size()).stream().noneMatch(resto::contains);
    }

    private static List<String> nomes(String nome) {
        if (nome == null) {
            return List.of();
        }
        String semAcento = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return Arrays.stream(semAcento.toUpperCase(Locale.ROOT).split("[^A-Z]+"))
                .filter(t -> t.length() > 1 && !PARTICULAS.contains(t)).toList();
    }
}
