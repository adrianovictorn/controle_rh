package io.github.adrianovictorn.controlerh.ocorrencia;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/codigos-ocorrencia")
@RequiredArgsConstructor
public class CodigoOcorrenciaController {

    private final CodigoOcorrenciaService servico;

    @GetMapping("/{banco}")
    public List<CodigoOcorrenciaDto.Resposta> listar(@PathVariable String banco) {
        return servico.listar(banco);
    }

    @PutMapping("/{banco}/{codigo}")
    public CodigoOcorrenciaDto.Alteracao salvar(@PathVariable String banco, @PathVariable String codigo,
                                                @Valid @RequestBody CodigoOcorrenciaDto.Requisicao req) {
        return servico.salvar(banco, codigo.toUpperCase(), req);
    }
}
