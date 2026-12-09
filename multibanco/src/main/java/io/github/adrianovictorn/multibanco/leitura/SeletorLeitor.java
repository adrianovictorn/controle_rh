package io.github.adrianovictorn.multibanco.leitura;

import io.github.adrianovictorn.multibanco.modelo.RetornoPadronizado;

import java.util.List;

/** Escolhe o leitor pelo conteúdo; o usuário não informa o banco. */
public final class SeletorLeitor {

    private final List<LeitorRetorno> leitores;

    public SeletorLeitor(List<LeitorRetorno> leitores) {
        this.leitores = List.copyOf(leitores);
    }

    /** Só layouts confirmados com arquivo real. */
    public static SeletorLeitor padrao() {
        return new SeletorLeitor(List.of(new LeitorBradesco200()));
    }

    public RetornoPadronizado ler(byte[] conteudo) {
        Linhas linhas = Linhas.de(conteudo);
        List<LeitorRetorno> aptos = leitores.stream().filter(l -> l.reconhece(linhas)).toList();
        if (aptos.isEmpty()) {
            throw new ArquivoInvalidoException(0, "banco ou layout de retorno não suportado");
        }
        if (aptos.size() > 1) {
            throw new ArquivoInvalidoException(0, "mais de um layout reconhece o arquivo: "
                    + aptos.stream().map(LeitorRetorno::layout).toList());
        }
        return aptos.getFirst().ler(linhas);
    }
}
