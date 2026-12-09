package io.github.adrianovictorn.multibanco.leitura;

import io.github.adrianovictorn.multibanco.modelo.RetornoPadronizado;

/** Leitor de um layout. Novo banco = nova implementação (ou novo {@link PerfilCnab240}). */
public interface LeitorRetorno {

    String layout();

    /** Decide pelo header. Deve aceitar também a remessa, para {@link #ler} recusá-la com uma mensagem clara. */
    boolean reconhece(Linhas linhas);

    /** @throws ArquivoInvalidoException se algo não fechar; nunca devolve leitura parcial */
    RetornoPadronizado ler(Linhas linhas);
}
