package io.github.adrianovictorn.controlerh.servidor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServidorRepository extends JpaRepository<Servidor, Long> {

    Optional<Servidor> findByMatricula(String matricula);

    boolean existsByCpf(String cpf);

    boolean existsByCpfAndIdNot(String cpf, Long id);

    List<Servidor> findByMatriculaIn(Collection<String> matriculas);

    /** Pode retornar mais de um servidor: matrículas de 7 dígitos colidem após o truncamento do banco. */
    List<Servidor> findByMatriculaBanco(String matriculaBanco);

    /** {@code busca}: parte do nome (sem diferenciar maiúsculas) ou matrícula exata. */
    @Query(value = """
            select s from Servidor s join fetch s.centroCusto cc
            where (:centroCustoId is null or cc.id = :centroCustoId)
              and (:ativo is null or s.ativo = :ativo)
              and (:busca is null or upper(s.nome) like upper(concat('%', :busca, '%')) or s.matricula = :busca)
            """,
            countQuery = """
            select count(s) from Servidor s
            where (:centroCustoId is null or s.centroCusto.id = :centroCustoId)
              and (:ativo is null or s.ativo = :ativo)
              and (:busca is null or upper(s.nome) like upper(concat('%', :busca, '%')) or s.matricula = :busca)
            """)
    Page<Servidor> pesquisar(Long centroCustoId, Boolean ativo, String busca, Pageable pageable);
}
