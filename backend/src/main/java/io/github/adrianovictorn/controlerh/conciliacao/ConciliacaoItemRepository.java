package io.github.adrianovictorn.controlerh.conciliacao;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface ConciliacaoItemRepository extends JpaRepository<ConciliacaoItem, Long> {

    /** Apaga a conciliação da competência antes de recalculá-la. */
    @Modifying(flushAutomatically = true)
    @Query("delete from ConciliacaoItem c where c.competencia = :competencia")
    int apagarDaCompetencia(LocalDate competencia);

    /** Remove a conciliação de competências que não têm mais nenhuma importação concluída. */
    @Modifying(flushAutomatically = true)
    @Query("delete from ConciliacaoItem c where c.competencia not in :competencias")
    int apagarForaDe(java.util.Collection<LocalDate> competencias);

    @Query("""
            select c from ConciliacaoItem c
              left join fetch c.servidor s
              left join fetch c.centroCusto cc
              left join fetch c.ocorrenciaRetorno
            where c.competencia = :competencia
              and (:centroCustoId is null or cc.id = :centroCustoId)
              and (:status is null or c.status = :status)
            order by cc.codigo nulls last, s.nome nulls last, c.matriculaBanco
            """)
    List<ConciliacaoItem> filtrar(LocalDate competencia, Long centroCustoId, StatusConciliacao status);

    @Query("select distinct c.competencia from ConciliacaoItem c order by c.competencia desc")
    List<LocalDate> competencias();
}
