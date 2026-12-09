package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Grava no histórico (e na auditoria, com IP) uma importação recusada, em transação própria: a transação da
 * importação é desfeita, mas o registro da tentativa precisa permanecer.
 */
@Service
@RequiredArgsConstructor
public class RegistroImportacaoRejeitada {

    private static final int TAMANHO_MAXIMO_MENSAGEM = 2000;

    private final ImportacaoRepository importacoes;
    private final AuditoriaService auditoria;
    private final EntityManager em;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long registrar(TipoImportacao tipo, String nomeArquivo, String hash, Long usuarioId, String motivo) {
        Importacao i = new Importacao();
        i.setTipo(tipo);
        i.setStatus(StatusImportacao.REJEITADA);
        i.setNomeArquivo(nomeArquivo);
        i.setHashSha256(hash);
        i.setMensagemErro(motivo == null ? null
                : motivo.substring(0, Math.min(motivo.length(), TAMANHO_MAXIMO_MENSAGEM)));
        if (usuarioId != null) {
            i.setUsuario(em.getReference(Usuario.class, usuarioId));
        }
        Long id = importacoes.save(i).getId();
        auditoria.registrar("IMPORTACAO_REJEITADA", "importacao", id, Map.of("tipo", tipo));
        return id;
    }
}
