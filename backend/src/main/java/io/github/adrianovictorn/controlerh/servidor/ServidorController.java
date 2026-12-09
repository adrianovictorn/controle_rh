package io.github.adrianovictorn.controlerh.servidor;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/servidores")
@RequiredArgsConstructor
public class ServidorController {

    private final ServidorService servico;
    private final DesligamentoService desligamentos;

    @GetMapping
    public Page<ServidorDto.Resposta> pesquisar(@RequestParam(required = false) Long centroCustoId,
                                                @RequestParam(required = false) Boolean ativo,
                                                @RequestParam(required = false) String busca,
                                                @PageableDefault(size = 50, sort = "nome") Pageable pageable) {
        return servico.pesquisar(centroCustoId, ativo, busca, pageable);
    }

    /** Servidores que sumiram da folha mais recente do seu regime e aguardam confirmação do ADMIN. */
    @GetMapping("/ausencias")
    public List<DesligamentoService.Ausencia> ausencias() {
        return desligamentos.pendentes();
    }

    /** Confirma o desligamento (ADMIN, por ser POST em /api/servidores/**). */
    @PostMapping("/{id}/desligamento")
    public ServidorDto.Resposta desligar(@PathVariable Long id, @Valid @RequestBody ServidorDto.Competencia req) {
        return desligamentos.desligar(id, req.competencia());
    }

    /** Mantém ativo apesar da ausência na competência informada (ADMIN). */
    @PostMapping("/{id}/manter-ativo")
    public ServidorDto.Resposta manterAtivo(@PathVariable Long id, @Valid @RequestBody ServidorDto.Competencia req) {
        return desligamentos.manterAtivo(id, req.competencia());
    }

    @GetMapping("/{id}")
    public ServidorDto.Resposta buscar(@PathVariable Long id) {
        return servico.buscar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ServidorDto.Resposta criar(@Valid @RequestBody ServidorDto.Requisicao req) {
        return servico.criar(req);
    }

    @PutMapping("/{id}")
    public ServidorDto.Resposta atualizar(@PathVariable Long id, @Valid @RequestBody ServidorDto.Requisicao req) {
        return servico.atualizar(id, req);
    }
}
