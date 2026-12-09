package io.github.adrianovictorn.controlerh.auth;

import io.github.adrianovictorn.controlerh.auditoria.Auditoria;
import io.github.adrianovictorn.controlerh.auditoria.AuditoriaRepository;
import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import io.github.adrianovictorn.controlerh.common.Senhas;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import io.github.adrianovictorn.controlerh.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Login e troca de senha. Os métodos não são transacionais de propósito: os registros de falha precisam
 * ser gravados mesmo quando a operação é recusada.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    static final int MAX_FALHAS = 5;
    static final Duration JANELA_BLOQUEIO = Duration.ofMinutes(15);
    static final String MENSAGEM_FALHA = "login ou senha inválidos";
    static final String LOGIN_FALHA = "LOGIN_FALHA";
    static final String SENHA_ALTERACAO_FALHA = "SENHA_ALTERACAO_FALHA";

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarios;
    private final TokenService tokens;
    private final AuditoriaService auditoria;
    private final AuditoriaRepository registrosAuditoria;
    private final PasswordEncoder passwordEncoder;

    /**
     * Mesma resposta para login inexistente, senha errada ou usuário inativo, para não revelar quais logins existem.
     * O texto digitado como login só vai para a auditoria se o login existir (o usuário pode ter digitado a senha nele).
     */
    public AuthDto.Sessao login(AuthDto.Login req) {
        String login = normalizar(req.login());
        boolean existe = usuarios.existsByLogin(login);
        String loginAuditado = existe ? login : null;

        if (existe && bloqueado(login)) {
            auditoria.registrarComo(login, null, "LOGIN_BLOQUEADO", "usuario", null, null);
            throw new MuitasTentativasException(JANELA_BLOQUEIO.toMinutes());
        }
        try {
            if (Senhas.excedeLimite(req.senha())) {
                throw new BadCredentialsException("senha acima do limite do BCrypt");
            }
            authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(login, req.senha()));
        } catch (AuthenticationException e) {
            auditoria.registrarComo(loginAuditado, null, LOGIN_FALHA, "usuario", null,
                    existe ? Map.of("motivo", e.getClass().getSimpleName()) : Map.of("loginDesconhecido", true));
            throw new BadCredentialsException(MENSAGEM_FALHA);
        }
        Usuario u = usuarios.findByLoginAndAtivoTrue(login).orElseThrow(() -> new BadCredentialsException(MENSAGEM_FALHA));
        u.setUltimoLoginEm(Instant.now());
        usuarios.save(u);
        auditoria.registrarComo(login, u.getId(), "LOGIN_SUCESSO", "usuario", u.getId(), null);

        TokenService.Token token = tokens.emitir(u);
        return new AuthDto.Sessao(token.valor(), "Bearer", token.expiraEm(), AuthDto.Eu.de(u));
    }

    /** Errar a senha atual conta para o mesmo bloqueio do login (protege contra token roubado). */
    public void trocarSenha(String login, AuthDto.TrocaSenha req) {
        Usuario u = usuarios.findByLoginAndAtivoTrue(login).orElseThrow(() -> new BadCredentialsException(MENSAGEM_FALHA));
        if (bloqueado(login)) {
            auditoria.registrarComo(login, u.getId(), "LOGIN_BLOQUEADO", "usuario", u.getId(), null);
            throw new MuitasTentativasException(JANELA_BLOQUEIO.toMinutes());
        }
        if (Senhas.excedeLimite(req.senhaAtual()) || !passwordEncoder.matches(req.senhaAtual(), u.getSenhaHash())) {
            auditoria.registrarComo(login, u.getId(), SENHA_ALTERACAO_FALHA, "usuario", u.getId(), null);
            throw new RegraNegocioException("senha atual incorreta");
        }
        Senhas.validarNova(req.novaSenha());
        u.definirSenha(passwordEncoder.encode(req.novaSenha()));
        u.setTrocaSenhaObrigatoria(false);
        usuarios.save(u);
        auditoria.registrarComo(login, u.getId(), "SENHA_ALTERADA", "usuario", u.getId(), null);
    }

    /** Bloqueia após {@value #MAX_FALHAS} falhas na janela, contando só as posteriores ao último sucesso. */
    private boolean bloqueado(String login) {
        Instant desde = Instant.now().minus(JANELA_BLOQUEIO);
        Instant ultimoSucesso = registrosAuditoria.findFirstByLoginAndAcaoOrderByRegistradoEmDesc(login, "LOGIN_SUCESSO")
                .map(Auditoria::getRegistradoEm).orElse(Instant.EPOCH);
        if (ultimoSucesso.isAfter(desde)) {
            desde = ultimoSucesso;
        }
        return registrosAuditoria.countByLoginAndAcaoInAndRegistradoEmAfter(login,
                List.of(LOGIN_FALHA, SENHA_ALTERACAO_FALHA), desde) >= MAX_FALHAS;
    }

    public static String normalizar(String login) {
        return login == null ? "" : login.strip().toLowerCase(Locale.ROOT);
    }
}
