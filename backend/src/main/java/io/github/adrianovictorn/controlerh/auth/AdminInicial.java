package io.github.adrianovictorn.controlerh.auth;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.usuario.Perfil;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import io.github.adrianovictorn.controlerh.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cria o primeiro ADMIN a partir de APP_ADMIN_LOGIN / APP_ADMIN_SENHA quando ainda não há nenhum usuário.
 * Depois disso as variáveis são ignoradas: a senha deve ser trocada pelo próprio ADMIN.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInicial implements ApplicationRunner {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final PropriedadesApp propriedades;
    private final AuditoriaService auditoria;

    @Override
    public void run(ApplicationArguments args) {
        criarSeNecessario();
    }

    @Transactional
    public boolean criarSeNecessario() {
        if (usuarios.count() > 0) {
            return false;
        }
        PropriedadesApp.AdminInicial cfg = propriedades.adminInicial();
        String login = cfg == null ? null : cfg.login();
        String senha = cfg == null ? null : cfg.senha();
        if (login == null || login.isBlank() || senha == null || senha.isBlank()) {
            log.warn("Nenhum usuário cadastrado. Defina APP_ADMIN_LOGIN e APP_ADMIN_SENHA para criar o primeiro ADMIN.");
            return false;
        }
        if (senha.length() < 10 || senha.length() > 72) {
            throw new IllegalStateException("APP_ADMIN_SENHA deve ter entre 10 e 72 caracteres");
        }
        Usuario admin = new Usuario();
        admin.setNome("Administrador");
        admin.setLogin(AuthService.normalizar(login));
        admin.setSenhaHash(passwordEncoder.encode(senha));
        admin.setPerfil(Perfil.ADMIN);
        admin.setTrocaSenhaObrigatoria(true); // a senha está numa variável de ambiente
        usuarios.save(admin);
        auditoria.registrarComo(admin.getLogin(), admin.getId(), "ADMIN_INICIAL_CRIADO", "usuario", admin.getId(), null);
        log.info("ADMIN inicial '{}' criado. Troque a senha no primeiro acesso.", admin.getLogin());
        return true;
    }
}
