package io.github.adrianovictorn.multibanco.leitura;

import io.github.adrianovictorn.multibanco.modelo.Convenio;
import io.github.adrianovictorn.multibanco.modelo.CreditoRetorno;
import io.github.adrianovictorn.multibanco.modelo.Identificador;
import io.github.adrianovictorn.multibanco.modelo.RetornoPadronizado;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Retorno CNAB 200 do Bradesco (crédito em conta). Layout em {@code docs/01-analise-documentos.md}. */
public final class LeitorBradesco200 implements LeitorRetorno {

    @Override
    public String layout() {
        return "BRADESCO_CNAB200";
    }

    @Override
    public boolean reconhece(Linhas l) {
        return l.total() > 0 && l.tamanho(1) == 200 && l.campo(1, 1, 1).equals("0") && l.campo(1, 77, 79).equals("237");
    }

    @Override
    public RetornoPadronizado ler(Linhas l) {
        l.exigirTamanho(200);
        if (l.campo(1, 3, 9).equals("REMESSA")) {
            throw new ArquivoInvalidoException(1, "este é um arquivo de REMESSA; importe o arquivo de RETORNO");
        }
        if (!l.campo(1, 2, 9).equals("1RETORNO")) {
            throw new ArquivoInvalidoException(1, "header não identifica um arquivo de retorno (pos. 2-9)");
        }
        for (int n = 1; n <= l.total(); n++) {
            if (l.inteiro(n, 195, 200, "sequencial") != n) {
                throw new ArquivoInvalidoException(n, "sequencial fora de ordem, esperado " + n);
            }
        }

        int trailer = l.total();
        List<CreditoRetorno> creditos = new ArrayList<>();
        BigDecimal soma = BigDecimal.ZERO;
        for (int n = 2; n < trailer; n++) {
            exigirTipo(l, n, "1", "detalhe");
            CreditoRetorno c = new CreditoRetorno(n,
                    List.of(Identificador.truncada(l.digitos(n, 121, 126, "matrícula (pos. 121-126)"))),
                    l.campo(n, 83, 120).strip(),
                    l.campo(n, 63, 67), l.campo(n, 73, 79), l.campo(n, 80, 80),
                    l.valor(n, 127, 139, "valor do crédito (pos. 127-139)"),
                    l.ocorrencias(n, 143, 150));
            creditos.add(c);
            soma = soma.add(c.valor());
        }
        exigirTipo(l, trailer, "9", "trailer");
        BigDecimal total = l.valor(trailer, 2, 14, "valor total do trailer");
        if (total.compareTo(soma) != 0) {
            throw new ArquivoInvalidoException(trailer, "valor total do trailer difere da soma dos detalhes");
        }
        return new RetornoPadronizado(layout(), new Convenio("237", l.campo(1, 47, 51).strip()),
                l.data(1, 95, 102, "data de gravação"), l.data(1, 111, 118, "data do crédito"), creditos, total);
    }

    private static void exigirTipo(Linhas l, int n, String tipo, String nome) {
        if (!l.campo(n, 1, 1).equals(tipo)) {
            throw new ArquivoInvalidoException(n, nome + " (tipo " + tipo + ") esperado");
        }
    }
}
