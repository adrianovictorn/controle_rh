package io.github.adrianovictorn.controlerh.usuario;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import io.github.adrianovictorn.controlerh.common.Senhas;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UsuarioService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<UsuarioDto.Resposta> listar() {
        return usuarios.findAll(Sort.by("nome")).stream().map(UsuarioDto.Resposta::de).toList();
    }

    @Transactional
    public UsuarioDto.Resposta criar(UsuarioDto.Criacao req) {
        String login = req.login().strip().toLowerCase(Locale.ROOT);
        if (usuarios.existsByLogin(login)) {
            throw new RegraNegocioException("já existe usuário com o login " + login);
        }
        Senhas.validarNova(req.senha());
        Usuario u = new Usuario();
        u.setNome(req.nome().strip());
        u.setLogin(login);
        u.setSenhaHash(passwordEncoder.encode(req.senha()));
        u.setPerfil(req.perfil());
        u.setTrocaSenhaObrigatoria(true); // senha definida pelo ADMIN
        usuarios.save(u);
        auditoria.registrar("USUARIO_CRIADO", "usuario", u.getId(), Map.of("login", login, "perfil", req.perfil()));
        return UsuarioDto.Resposta.de(u);
    }

    @Transactional
    public UsuarioDto.Resposta atualizar(Long id, UsuarioDto.Atualizacao req) {
        Usuario u = usuarios.findById(id).orElseThrow(() -> new NaoEncontradoException("Usuário", id));
        boolean deixaDeSerAdminAtivo = u.getPerfil() == Perfil.ADMIN && u.isAtivo()
                && (req.perfil() != Perfil.ADMIN || !req.ativo());
        if (deixaDeSerAdminAtivo && usuarios.countByPerfilAndAtivoTrue(Perfil.ADMIN) <= 1) {
            throw new RegraNegocioException("o sistema precisa de pelo menos um ADMIN ativo");
        }
        u.setNome(req.nome().strip());
        u.setPerfil(req.perfil());
        u.setAtivo(req.ativo());
        if (req.novaSenha() != null && !req.novaSenha().isBlank()) {
            Senhas.validarNova(req.novaSenha());
            // Redefinição pelo ADMIN derruba as sessões abertas do usuário.
            u.definirSenha(passwordEncoder.encode(req.novaSenha()));
            u.setTrocaSenhaObrigatoria(true);
        }
        Map<String, Object> detalhe = new LinkedHashMap<>();
        detalhe.put("perfil", req.perfil());
        detalhe.put("ativo", req.ativo());
        detalhe.put("senhaRedefinida", req.novaSenha() != null && !req.novaSenha().isBlank());
        auditoria.registrar("USUARIO_ALTERADO", "usuario", u.getId(), detalhe);
        return UsuarioDto.Resposta.de(u);
    }
}
