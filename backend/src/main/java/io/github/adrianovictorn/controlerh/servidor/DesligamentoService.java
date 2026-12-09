package io.github.adrianovictorn.controlerh.servidor;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository.PresencaFolha;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Nota servidores que saíram da folha e registra a decisão do ADMIN.
 * <p>
 * A folha de um mês chega em vários resumos, um por regime (efetivos, professores...). Por isso a ausência é
 * medida dentro de cada folha (regime, tipo e número): quem estava na penúltima competência importada daquela
 * folha e não aparece na última, nem em nenhuma outra folha do mesmo mês, é um possível desligamento. O sistema
 * só sinaliza; quem confirma é o ADMIN, porque um resumo ainda não importado também causaria a ausência.
 */
@Service
@RequiredArgsConstructor
public class DesligamentoService {

    private final ServidorRepository servidores;
    private final LancamentoFolhaRepository lancamentos;
    private final ConciliacaoService conciliacao;
    private final AuditoriaService auditoria;

    /**
     * @param ultimaCompetencia  última competência em que o servidor apareceu naquela folha
     * @param competenciaAusente competência da folha em que ele não aparece
     */
    public record Ausencia(Long servidorId, String matricula, String nome, ServidorDto.CentroCustoResumo centroCusto,
                           String regime, YearMonth ultimaCompetencia, YearMonth competenciaAusente) {

        @Override
        public String toString() {
            return "Ausencia[servidorId=" + servidorId + ", competenciaAusente=" + competenciaAusente + "]";
        }
    }

    private record Folha(String regime, String tipo, int numero) {
    }

    private record Candidato(Folha folha, LocalDate anterior, LocalDate ausente) {
    }

    /** Ausências ainda sem decisão, da competência mais recente para a mais antiga e depois por nome. */
    @Transactional(readOnly = true)
    public List<Ausencia> pendentes() {
        List<PresencaFolha> presencas = lancamentos.presencas();

        Map<LocalDate, Set<Long>> presentesNoMes = new HashMap<>();
        Map<Folha, TreeMap<LocalDate, Set<Long>>> porFolha = new HashMap<>();
        for (PresencaFolha p : presencas) {
            presentesNoMes.computeIfAbsent(p.competencia(), c -> new HashSet<>()).add(p.servidorId());
            if (p.regime() == null) {
                continue; // importado antes de o regime ser gravado: não dá para comparar com segurança
            }
            porFolha.computeIfAbsent(new Folha(p.regime(), p.tipoFolha(), p.numeroFolha()), f -> new TreeMap<>())
                    .computeIfAbsent(p.competencia(), c -> new HashSet<>()).add(p.servidorId());
        }

        // Por servidor, fica a ausência mais recente.
        Map<Long, Candidato> candidatos = new LinkedHashMap<>();
        porFolha.forEach((folha, meses) -> {
            if (meses.size() < 2) {
                return;
            }
            LocalDate ultima = meses.lastKey();
            LocalDate anterior = meses.lowerKey(ultima);
            Set<Long> presentesAgora = presentesNoMes.getOrDefault(ultima, Set.of());
            for (Long id : meses.get(anterior)) {
                if (presentesAgora.contains(id)) {
                    continue;
                }
                Candidato atual = candidatos.get(id);
                if (atual == null || atual.ausente().isBefore(ultima)) {
                    candidatos.put(id, new Candidato(folha, anterior, ultima));
                }
            }
        });
        if (candidatos.isEmpty()) {
            return List.of();
        }

        return servidores.findAllById(candidatos.keySet()).stream()
                .filter(Servidor::isAtivo)
                .filter(s -> s.getAusenciaIgnoradaAte() == null
                        || s.getAusenciaIgnoradaAte().isBefore(candidatos.get(s.getId()).ausente()))
                .map(s -> {
                    Candidato c = candidatos.get(s.getId());
                    return new Ausencia(s.getId(), s.getMatricula(), s.getNome(),
                            new ServidorDto.CentroCustoResumo(s.getCentroCusto().getId(),
                                    s.getCentroCusto().getCodigo(), s.getCentroCusto().getDescricao()),
                            c.folha().regime(), YearMonth.from(c.anterior()), YearMonth.from(c.ausente()));
                })
                .sorted(Comparator.comparing(Ausencia::competenciaAusente).reversed().thenComparing(Ausencia::nome))
                .toList();
    }

    /** Quantas ausências pendentes há numa competência (mostrado logo após importar o resumo). */
    @Transactional(readOnly = true)
    public int pendentesNa(YearMonth competencia) {
        return (int) pendentes().stream().filter(a -> a.competenciaAusente().equals(competencia)).count();
    }

    /**
     * Confirma o desligamento: o servidor fica inativo a partir de {@code competencia} e deixa de ser esperado
     * nas conciliações seguintes. Se voltar num resumo dessa competência em diante, é reativado na importação.
     */
    @Transactional
    public ServidorDto.Resposta desligar(Long id, YearMonth competencia) {
        Servidor s = obter(id);
        LocalDate inicio = competencia.atDay(1);
        if (lancamentos.existsByServidorIdAndCompetenciaGreaterThanEqual(id, inicio)) {
            throw new RegraNegocioException("o servidor consta em folha importada de " + formatar(competencia)
                    + " ou posterior; exclua essa importação ou escolha uma competência seguinte");
        }
        s.setAtivo(false);
        s.setDesligadoEm(inicio);
        s.setAusenciaIgnoradaAte(null);
        servidores.saveAndFlush(s);
        conciliacao.recalcularTodas();
        auditoria.registrar("SERVIDOR_DESLIGADO", "servidor", s.getId(),
                Map.of("matricula", s.getMatricula(), "competencia", competencia.toString()));
        return ServidorDto.Resposta.de(s);
    }

    /** "Manter ativo": a ausência em {@code competencia} (licença, folha ainda não importada...) foi vista. */
    @Transactional
    public ServidorDto.Resposta manterAtivo(Long id, YearMonth competencia) {
        Servidor s = obter(id);
        s.setAusenciaIgnoradaAte(competencia.atDay(1));
        servidores.saveAndFlush(s);
        auditoria.registrar("SERVIDOR_AUSENCIA_IGNORADA", "servidor", s.getId(),
                Map.of("matricula", s.getMatricula(), "competencia", competencia.toString()));
        return ServidorDto.Resposta.de(s);
    }

    private Servidor obter(Long id) {
        return servidores.findById(id).orElseThrow(() -> new NaoEncontradoException("Servidor", id));
    }

    private static String formatar(YearMonth competencia) {
        return "%02d/%d".formatted(competencia.getMonthValue(), competencia.getYear());
    }
}
