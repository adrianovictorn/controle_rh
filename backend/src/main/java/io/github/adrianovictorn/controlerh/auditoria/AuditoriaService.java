package io.github.adrianovictorn.controlerh.auditoria;

import io.github.adrianovictorn.controlerh.usuario.Usuario;
import io.github.adrianovictorn.controlerh.usuario.UsuarioLogado;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * Trilha de auditoria (LGPD). Quem chama é responsável por não colocar dados pessoais em {@code detalhe}:
 * use apenas ids, contagens, totais e nomes de arquivo. Senhas nunca.
 */
@Service
@RequiredArgsConstructor
public class AuditoriaService {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AuditoriaRepository auditoria;
    private final UsuarioLogado usuarioLogado;
    private final EntityManager em;

    /** Registra em nome do usuário autenticado na requisição atual. */
    @Transactional
    public void registrar(String acao, String entidade, Object entidadeId, Map<String, ?> detalhe) {
        registrarComo(usuarioLogado.login().orElse(null), usuarioLogado.id().orElse(null),
                acao, entidade, entidadeId, detalhe);
    }

    /** Registra em nome de um login explícito (ex.: tentativas de login, ainda sem autenticação). */
    @Transactional
    public void registrarComo(String login, Long usuarioId, String acao, String entidade, Object entidadeId,
                              Map<String, ?> detalhe) {
        Auditoria a = new Auditoria();
        a.setAcao(acao);
        a.setEntidade(entidade);
        a.setEntidadeId(entidadeId == null ? null : String.valueOf(entidadeId));
        a.setDetalhe(detalhe == null || detalhe.isEmpty() ? null : JSON.writeValueAsString(detalhe));
        a.setLogin(login == null ? null : login.substring(0, Math.min(login.length(), 60)));
        if (usuarioId != null) {
            a.setUsuario(em.getReference(Usuario.class, usuarioId));
        }
        a.setIp(ipDaRequisicao());
        auditoria.save(a);
    }

    private static String ipDaRequisicao() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos) {
            return atributos.getRequest().getRemoteAddr();
        }
        return null;
    }
}
