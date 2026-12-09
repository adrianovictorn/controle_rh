package io.github.adrianovictorn.controlerh.folha;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface LancamentoFolhaRepository extends JpaRepository<LancamentoFolha, Long> {

    @Query("""
            select l from LancamentoFolha l
            where l.competencia = :competencia
              and l.importacao.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            """)
    List<LancamentoFolha> findDaCompetencia(LocalDate competencia);

    /** Lançamentos de todas as folhas importadas para estas matrículas (como o banco as grava). */
    @Query("""
            select new io.github.adrianovictorn.controlerh.importacao.DefinicaoCompetencia$LancamentoComparavel(
                l.competencia, s.matriculaBanco, l.liquido)
            from LancamentoFolha l join l.servidor s
            where s.matriculaBanco in :matriculasBanco
              and l.importacao.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            """)
    List<io.github.adrianovictorn.controlerh.importacao.DefinicaoCompetencia.LancamentoComparavel> comparaveis(
            Collection<String> matriculasBanco);

    /** Lançamentos da mesma folha para estes servidores, que serão substituídos por um resumo mais novo. */
    @Query("""
            select l from LancamentoFolha l
            where l.competencia = :competencia and l.tipoFolha = :tipoFolha and l.numeroFolha = :numeroFolha
              and l.servidor.id in :servidorIds
            """)
    List<LancamentoFolha> findDaMesmaFolha(LocalDate competencia, String tipoFolha, int numeroFolha,
                                           Collection<Long> servidorIds);

    /** Quem esteve em qual folha (regime, tipo e número) de cada competência: base para notar ausências. */
    record PresencaFolha(Long servidorId, LocalDate competencia, String regime, String tipoFolha, int numeroFolha) {
    }

    @Query("""
            select distinct new io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository$PresencaFolha(
                l.servidor.id, l.competencia, i.regime, l.tipoFolha, l.numeroFolha)
            from LancamentoFolha l join l.importacao i
            where i.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            """)
    List<PresencaFolha> presencas();

    record UltimaCompetencia(Long servidorId, LocalDate competencia) {
    }

    /** Competência mais recente em que cada servidor aparece numa folha importada. */
    @Query("""
            select new io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository$UltimaCompetencia(
                l.servidor.id, max(l.competencia))
            from LancamentoFolha l
            where l.servidor.id in :servidorIds
              and l.importacao.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            group by l.servidor.id
            """)
    List<UltimaCompetencia> ultimasCompetencias(Collection<Long> servidorIds);

    /** Lançamentos do servidor, do mais recente para o mais antigo (o primeiro define a lotação atual). */
    @Query("""
            select l from LancamentoFolha l join fetch l.centroCusto
            where l.servidor.id = :servidorId
              and l.importacao.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            order by l.competencia desc, l.importacao.id desc
            """)
    List<LancamentoFolha> doServidorMaisRecentesPrimeiro(Long servidorId);

    boolean existsByServidorIdAndCompetenciaGreaterThanEqual(Long servidorId, LocalDate competencia);

    List<LancamentoFolha> findByImportacaoId(Long importacaoId);
}
