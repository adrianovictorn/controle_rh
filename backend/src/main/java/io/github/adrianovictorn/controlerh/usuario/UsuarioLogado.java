package io.github.adrianovictorn.controlerh.usuario;

import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Resolve o usuário autenticado da requisição atual. */
@Component
@RequiredArgsConstructor
public class UsuarioLogado {

    private final UsuarioRepository usuarios;

    public Optional<String> login() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return Optional.ofNullable(auth.getName());
    }

    /** Id do usuário cadastrado; vazio se não houver autenticação ou o login não existir na tabela {@code usuario}. */
    public Optional<Long> id() {
        return login().flatMap(usuarios::findByLoginAndAtivoTrue).map(Usuario::getId);
    }
}
