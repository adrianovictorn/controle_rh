package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItem;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDate;
import java.util.List;

/** Única consulta de relatório com dados individuais; usada só pela relação nominal (ADMIN). */
public interface RelatorioNominalRepository extends Repository<ConciliacaoItem, Long> {

    @Query("""
            select new io.github.adrianovictorn.controlerh.relatorio.ServidorNominal(
                cc.codigo, s.matricula, s.nome, o.agencia, o.conta, o.digitoConta, l.provento, l.desconto, c.valorPrevisto, c.valorRetorno,
                o.resultado, c.status)
            from ConciliacaoItem c join c.centroCusto cc join c.servidor s
                left join c.lancamentoFolha l left join c.ocorrenciaRetorno o
            where c.competencia = :competencia
            order by s.nome, s.matricula
            """)
    List<ServidorNominal> servidores(LocalDate competencia);
}
