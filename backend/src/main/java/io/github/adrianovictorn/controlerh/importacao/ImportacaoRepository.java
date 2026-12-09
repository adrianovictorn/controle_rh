package io.github.adrianovictorn.controlerh.importacao;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ImportacaoRepository extends JpaRepository<Importacao, Long> {

    boolean existsByHashSha256AndStatus(String hashSha256, StatusImportacao status);

    Optional<Importacao> findFirstByHashSha256AndStatus(String hashSha256, StatusImportacao status);

    @Query("""
            select distinct i.competencia from Importacao i
            where i.status = io.github.adrianovictorn.controlerh.importacao.StatusImportacao.CONCLUIDA
            order by i.competencia
            """)
    List<LocalDate> competenciasConcluidas();

    @EntityGraph(attributePaths = "usuario")
    Page<Importacao> findAllByOrderByImportadoEmDescIdDesc(Pageable pageable);
}
