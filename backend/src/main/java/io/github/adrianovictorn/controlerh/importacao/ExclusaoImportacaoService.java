package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItemRepository;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolha;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Exclui uma importação feita por engano (arquivo errado, mês errado). Apaga os lançamentos ou créditos dela,
 * devolve a lotação dos servidores à da folha mais recente que sobrou e recalcula a conciliação. A linha fica no
 * histórico como EXCLUIDA, e o mesmo arquivo pode ser importado de novo.
 * <p>
 * Não desfaz o cadastro: servidores e centros de custo criados por ela continuam (podem ter sido editados depois).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExclusaoImportacaoService {

    private final ImportacaoRepository importacoes;
    private final LancamentoFolhaRepository lancamentos;
    private final OcorrenciaRetornoRepository ocorrencias;
    private final ConciliacaoItemRepository conciliacaoItens;
    private final ConciliacaoService conciliacao;
    private final AuditoriaService auditoria;
    private final EntityManager em;

    @Transactional
    public ImportacaoDto.Historico excluir(Long id, Long usuarioId) {
        Importacao i = importacoes.findById(id).orElseThrow(() -> new NaoEncontradoException("Importação", id));
        if (i.getStatus() != StatusImportacao.CONCLUIDA) {
            throw new RegraNegocioException("só uma importação concluída pode ser excluída; esta está "
                    + i.getStatus().name().toLowerCase());
        }

        // A conciliação referencia lançamentos e créditos: sai antes e é refeita no fim.
        conciliacaoItens.apagarDaCompetencia(i.getCompetencia());

        int removidos;
        int lotacoesRevistas = 0;
        if (i.getTipo() == TipoImportacao.RESUMO_FOLHA) {
            List<LancamentoFolha> dela = lancamentos.findByImportacaoId(id);
            Set<Servidor> afetados = new LinkedHashSet<>();
            dela.forEach(l -> afetados.add(l.getServidor()));
            lancamentos.deleteAllInBatch(dela);
            lancamentos.flush();
            removidos = dela.size();
            // A lotação volta a ser a da folha mais recente que restou.
            for (Servidor s : afetados) {
                List<LancamentoFolha> restantes = lancamentos.doServidorMaisRecentesPrimeiro(s.getId());
                if (!restantes.isEmpty() && !restantes.getFirst().getCentroCusto().getId().equals(s.getCentroCusto().getId())) {
                    s.setCentroCusto(restantes.getFirst().getCentroCusto());
                    lotacoesRevistas++;
                }
            }
        } else {
            removidos = ocorrencias.apagarDaImportacao(id);
        }

        i.setStatus(StatusImportacao.EXCLUIDA);
        i.setExcluidaEm(Instant.now());
        if (usuarioId != null) {
            i.setExcluidaPor(em.getReference(Usuario.class, usuarioId));
        }
        importacoes.saveAndFlush(i);

        conciliacao.recalcularTodas();

        Map<String, Object> detalhe = new LinkedHashMap<>();
        detalhe.put("tipo", i.getTipo().name());
        detalhe.put("competencia", YearMonth.from(i.getCompetencia()).toString());
        detalhe.put("registrosRemovidos", removidos);
        detalhe.put("lotacoesRevistas", lotacoesRevistas);
        auditoria.registrar("IMPORTACAO_EXCLUIDA", "importacao", i.getId(), detalhe);
        log.info("Importação {} excluída: {} registros removidos, {} lotações revistas", id, removidos, lotacoesRevistas);
        return ImportacaoDto.Historico.de(i);
    }
}
