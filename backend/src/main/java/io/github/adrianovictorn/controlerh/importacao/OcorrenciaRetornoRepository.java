package io.github.adrianovictorn.controlerh.importacao;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface OcorrenciaRetornoRepository extends JpaRepository<OcorrenciaRetorno, Long> {

    /** Créditos de todos os retornos concluídos da competência, para a conciliação. */
    @Query("""
            select o from OcorrenciaRetorno o join fetch o.importacao i
            where i.competencia = :competencia and i.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            """)
    List<OcorrenciaRetorno> findDaCompetencia(LocalDate competencia);

    @Query("""
            select o from OcorrenciaRetorno o join fetch o.importacao i
            where i.banco = :banco and i.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            """)
    List<OcorrenciaRetorno> findDoBanco(String banco);

    /** Apaga os créditos de um retorno excluído (a conciliação que os referencia deve ser apagada antes). */
    @Modifying(flushAutomatically = true)
    @Query("delete from OcorrenciaRetorno o where o.importacao.id = :importacaoId")
    int apagarDaImportacao(Long importacaoId);
}
