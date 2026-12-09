package io.github.adrianovictorn.controlerh.conciliacao;

import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolha;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository;
import io.github.adrianovictorn.controlerh.importacao.ImportacaoRepository;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetorno;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetornoRepository;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.servidor.ServidorRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Recalcula e persiste a conciliação de uma competência a partir do cadastro, da folha e dos retornos.
 * Idempotente: apaga os itens da competência e grava o resultado do {@link MotorConciliacao}.
 */
@Service
@RequiredArgsConstructor
public class ConciliacaoService {

    private final MotorConciliacao motor = new MotorConciliacao();

    private final ServidorRepository servidores;
    private final LancamentoFolhaRepository lancamentos;
    private final OcorrenciaRetornoRepository ocorrencias;
    private final ConciliacaoItemRepository itens;
    private final ImportacaoRepository importacoes;
    private final EntityManager em;

    @Transactional
    public TotaisConciliacao recalcular(LocalDate competencia) {
        LocalDate mes = competencia.withDayOfMonth(1);

        List<EntradaConciliacao.Servidor> cadastro = servidores.findAll().stream()
                .map(s -> new EntradaConciliacao.Servidor(s.getId(), s.getMatricula(), s.getNome(),
                        s.getCentroCusto().getId(), s.isAtivo()))
                .toList();
        List<EntradaConciliacao.Lancamento> folha = lancamentos.findDaCompetencia(mes).stream()
                .map(l -> new EntradaConciliacao.Lancamento(l.getId(), l.getServidor().getId(),
                        l.getCentroCusto().getId(), l.getLiquido()))
                .toList();
        List<OcorrenciaRetorno> ocorrenciasDoMes = ocorrencias.findDaCompetencia(mes);
        List<EntradaConciliacao.Ocorrencia> creditos = ocorrenciasDoMes.stream()
                // O id da importação cresce com o tempo: serve de ordem cronológica para reprocessamentos.
                .map(o -> new EntradaConciliacao.Ocorrencia(o.getId(), o.getImportacao().getId(), o.getSequencial(),
                        o.getMatriculaBanco(), o.getNomeFavorecido(), o.getValor(), o.getResultado()))
                .toList();

        List<ItemConciliacao> resultado = motor.conciliar(new EntradaConciliacao(cadastro, folha, creditos));
        vincularServidores(ocorrenciasDoMes, resultado);

        itens.apagarDaCompetencia(mes);
        itens.saveAll(resultado.stream().map(i -> paraEntidade(mes, i)).toList());
        return TotaisConciliacao.de(mes, resultado);
    }

    /**
     * Recalcula todas as competências que têm alguma importação concluída e apaga a conciliação das que não
     * têm mais nenhuma. Usado quando o cadastro muda (resumo importado, servidor criado/alterado), porque um
     * retorno de outra competência pode passar a encontrar seus servidores.
     */
    @Transactional
    public Map<LocalDate, TotaisConciliacao> recalcularTodas() {
        List<LocalDate> competencias = importacoes.competenciasConcluidas();
        itens.apagarForaDe(competencias.isEmpty() ? List.of(LocalDate.of(1900, 1, 1)) : competencias);
        Map<LocalDate, TotaisConciliacao> totais = new LinkedHashMap<>();
        for (LocalDate c : competencias) {
            totais.put(c, recalcular(c));
        }
        return totais;
    }

    @Transactional(readOnly = true)
    public ConciliacaoDto.Consulta consultar(YearMonth competencia, Long centroCustoId, StatusConciliacao status,
                                             boolean contaCompleta) {
        List<ConciliacaoDto.Item> lista = itens.filtrar(competencia.atDay(1), centroCustoId, status).stream()
                .map(c -> ConciliacaoDto.Item.de(c, contaCompleta)).toList();
        return new ConciliacaoDto.Consulta(competencia, totais(lista), lista);
    }

    @Transactional(readOnly = true)
    public List<YearMonth> competencias() {
        return itens.competencias().stream().map(YearMonth::from).toList();
    }

    private static ConciliacaoDto.Totais totais(List<ConciliacaoDto.Item> lista) {
        return new ConciliacaoDto.Totais(lista.size(),
                contar(lista, StatusConciliacao.PAGO), contar(lista, StatusConciliacao.REJEITADO),
                contar(lista, StatusConciliacao.PENDENTE), contar(lista, StatusConciliacao.DIVERGENTE),
                somar(lista.stream().map(ConciliacaoDto.Item::valorPrevisto)),
                somar(lista.stream().filter(i -> i.status() == StatusConciliacao.PAGO).map(ConciliacaoDto.Item::valorRetorno)),
                somar(lista.stream().filter(i -> i.status() == StatusConciliacao.REJEITADO).map(ConciliacaoDto.Item::valorRetorno)));
    }

    private static int contar(List<ConciliacaoDto.Item> lista, StatusConciliacao status) {
        return (int) lista.stream().filter(i -> i.status() == status).count();
    }

    private static BigDecimal somar(Stream<BigDecimal> valores) {
        return valores.filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Atualiza o servidor de cada crédito vigente com o que a conciliação identificou. O vínculo gravado na
     * importação do retorno fica desatualizado quando o resumo do servidor é importado depois do retorno.
     */
    private void vincularServidores(List<OcorrenciaRetorno> ocorrenciasDoMes, List<ItemConciliacao> resultado) {
        Map<Long, OcorrenciaRetorno> porId = new HashMap<>();
        ocorrenciasDoMes.forEach(o -> porId.put(o.getId(), o));
        for (ItemConciliacao i : resultado) {
            OcorrenciaRetorno o = i.ocorrenciaId() == null ? null : porId.get(i.ocorrenciaId());
            if (o == null) {
                continue;
            }
            Long atual = o.getServidor() == null ? null : o.getServidor().getId();
            if (!Objects.equals(atual, i.servidorId())) {
                o.setServidor(referencia(Servidor.class, i.servidorId()));
            }
        }
    }

    private ConciliacaoItem paraEntidade(LocalDate competencia, ItemConciliacao i) {
        ConciliacaoItem e = new ConciliacaoItem();
        e.setCompetencia(competencia);
        e.setMatriculaBanco(i.matriculaBanco());
        e.setServidor(referencia(Servidor.class, i.servidorId()));
        e.setCentroCusto(referencia(CentroCusto.class, i.centroCustoId()));
        e.setLancamentoFolha(referencia(LancamentoFolha.class, i.lancamentoId()));
        e.setOcorrenciaRetorno(referencia(OcorrenciaRetorno.class, i.ocorrenciaId()));
        e.setStatus(i.status());
        e.setMotivo(i.motivo());
        e.setAlertaNome(i.alertaNome());
        e.setValorPrevisto(i.valorPrevisto());
        e.setValorRetorno(i.valorRetorno());
        return e;
    }

    private <T> T referencia(Class<T> tipo, Long id) {
        return id == null ? null : em.getReference(tipo, id);
    }
}
