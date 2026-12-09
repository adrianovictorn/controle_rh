package io.github.adrianovictorn.controlerh.ocorrencia;

import io.github.adrianovictorn.controlerh.conciliacao.ClassificadorOcorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public interface CodigoOcorrenciaRepository extends JpaRepository<CodigoOcorrencia, CodigoOcorrenciaId> {

    List<CodigoOcorrencia> findByIdBanco(String banco);

    /** Monta o classificador usado pelo motor de conciliação a partir da tabela do banco informado. */
    default ClassificadorOcorrencia classificador(String banco) {
        Map<String, ResultadoOcorrencia> tabela = findByIdBanco(banco).stream()
                .collect(Collectors.toMap(c -> c.getId().getCodigo(), CodigoOcorrencia::getResultado));
        return new ClassificadorOcorrencia(tabela);
    }
}
