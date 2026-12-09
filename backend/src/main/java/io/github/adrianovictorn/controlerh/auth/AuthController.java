package io.github.adrianovictorn.controlerh.auth;

import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import io.github.adrianovictorn.controlerh.usuario.UsuarioRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService servico;
    private final UsuarioRepository usuarios;

    @PostMapping("/login")
    public AuthDto.Sessao login(@Valid @RequestBody AuthDto.Login req) {
        return servico.login(req);
    }

    /** Dados do usuário do token, para o frontend montar o menu conforme o perfil. */
    @GetMapping("/eu")
    public AuthDto.Eu eu(Authentication auth) {
        return usuarios.findByLoginAndAtivoTrue(auth.getName()).map(AuthDto.Eu::de)
                .orElseThrow(() -> new NaoEncontradoException("Usuário", auth.getName()));
    }

    @PutMapping("/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void trocarSenha(Authentication auth, @Valid @RequestBody AuthDto.TrocaSenha req) {
        servico.trocarSenha(auth.getName(), req);
    }
}
