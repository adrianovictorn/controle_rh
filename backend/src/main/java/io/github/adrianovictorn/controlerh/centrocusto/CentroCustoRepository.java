package io.github.adrianovictorn.controlerh.centrocusto;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CentroCustoRepository extends JpaRepository<CentroCusto, Long> {

    Optional<CentroCusto> findByCodigo(Integer codigo);
}
