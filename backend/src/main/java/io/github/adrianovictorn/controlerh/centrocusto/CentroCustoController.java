package io.github.adrianovictorn.controlerh.centrocusto;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/centros-custo")
@RequiredArgsConstructor
public class CentroCustoController {

    private final CentroCustoService servico;

    @GetMapping
    public List<CentroCustoDto.Resposta> listar() {
        return servico.listar();
    }

    @GetMapping("/{id}")
    public CentroCustoDto.Resposta buscar(@PathVariable Long id) {
        return servico.buscar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CentroCustoDto.Resposta criar(@Valid @RequestBody CentroCustoDto.Requisicao req) {
        return servico.criar(req);
    }

    @PutMapping("/{id}")
    public CentroCustoDto.Resposta atualizar(@PathVariable Long id, @Valid @RequestBody CentroCustoDto.Requisicao req) {
        return servico.atualizar(id, req);
    }
}
