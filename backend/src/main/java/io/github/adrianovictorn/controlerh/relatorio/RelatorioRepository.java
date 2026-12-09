package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItem;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Consultas agregadas sobre a conciliação: o relatório nunca carrega dados individuais. */
public interface RelatorioRepository extends Repository<ConciliacaoItem, Long> {

    @Query("""
            select new io.github.adrianovictorn.controlerh.relatorio.AgregadoStatus(
                cc.id, cc.codigo, cc.descricao, c.status, count(c),
                sum(c.valorPrevisto), sum(c.valorRetorno), sum(coalesce(c.valorPrevisto, c.valorRetorno)))
            from ConciliacaoItem c left join c.centroCusto cc
            where c.competencia = :competencia
            group by cc.id, cc.codigo, cc.descricao, c.status
            """)
    List<AgregadoStatus> agregarPorCentroCustoEStatus(LocalDate competencia);

    @Query("""
            select new io.github.adrianovictorn.controlerh.relatorio.AgregadoMotivo(
                c.motivo, count(c), sum(c.valorPrevisto), sum(c.valorRetorno))
            from ConciliacaoItem c
            where c.competencia = :competencia and c.motivo is not null
            group by c.motivo
            """)
    List<AgregadoMotivo> agregarPorMotivo(LocalDate competencia);

    /** Créditos que o banco deu como pagos, mesmo os divergentes. */
    @Query("""
            select new io.github.adrianovictorn.controlerh.relatorio.AgregadoCreditados(count(c), sum(c.valorRetorno))
            from ConciliacaoItem c join c.ocorrenciaRetorno o
            where c.competencia = :competencia
              and o.resultado = io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia.PAGO
            """)
    AgregadoCreditados creditados(LocalDate competencia);

    /** Direto dos lançamentos: inclui servidores que não viraram item da conciliação. */
    @Query("""
            select sum(l.liquido) from LancamentoFolha l
            where l.competencia = :competencia
              and l.importacao.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            """)
    BigDecimal totalDaFolha(LocalDate competencia);
}
