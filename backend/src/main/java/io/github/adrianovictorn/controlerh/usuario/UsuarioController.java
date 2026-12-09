package io.github.adrianovictorn.controlerh.usuario;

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

/** Cadastro de usuários do sistema. Restrito a ADMIN (ver {@code SegurancaConfig}). */
@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService servico;

    @GetMapping
    public List<UsuarioDto.Resposta> listar() {
        return servico.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioDto.Resposta criar(@Valid @RequestBody UsuarioDto.Criacao req) {
        return servico.criar(req);
    }

    @PutMapping("/{id}")
    public UsuarioDto.Resposta atualizar(@PathVariable Long id, @Valid @RequestBody UsuarioDto.Atualizacao req) {
        return servico.atualizar(id, req);
    }
}
