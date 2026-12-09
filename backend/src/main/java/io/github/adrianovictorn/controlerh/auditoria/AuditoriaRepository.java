package io.github.adrianovictorn.controlerh.auditoria;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {

    long countByLoginAndAcaoInAndRegistradoEmAfter(String login, Collection<String> acoes, Instant desde);

    Optional<Auditoria> findFirstByLoginAndAcaoOrderByRegistradoEmDesc(String login, String acao);

    List<Auditoria> findByLoginOrderByIdAsc(String login);

    List<Auditoria> findByAcaoOrderByIdAsc(String acao);
}
