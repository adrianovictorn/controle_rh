package io.github.adrianovictorn.multibanco.leitura;

import io.github.adrianovictorn.multibanco.modelo.Convenio;
import io.github.adrianovictorn.multibanco.modelo.CreditoRetorno;
import io.github.adrianovictorn.multibanco.modelo.Identificador;
import io.github.adrianovictorn.multibanco.modelo.RetornoPadronizado;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Retorno de pagamento CNAB 240 no padrão FEBRABAN (segmentos A e B). Base para vários bancos.
 *
 * <p>Ainda não validado com arquivo real de nenhum banco: por isso nenhum perfil está em
 * {@link SeletorLeitor#padrao()}.
 */
public final class LeitorCnab240 implements LeitorRetorno {

    private final PerfilCnab240 perfil;

    public LeitorCnab240(PerfilCnab240 perfil) {
        this.perfil = perfil;
    }

    @Override
    public String layout() {
        return "CNAB240_" + perfil.banco();
    }

    @Override
    public boolean reconhece(Linhas l) {
        return l.total() > 0 && l.tamanho(1) == 240 && l.campo(1, 1, 3).equals(perfil.banco())
                && l.campo(1, 4, 8).equals("00000");
    }

    @Override
    public RetornoPadronizado ler(Linhas l) {
        l.exigirTamanho(240);
        if (l.campo(1, 143, 143).equals("1")) {
            throw new ArquivoInvalidoException(1, "este é um arquivo de REMESSA; importe o arquivo de RETORNO");
        }
        if (!l.campo(1, 143, 143).equals("2")) {
            throw new ArquivoInvalidoException(1, "header não identifica um arquivo de retorno (pos. 143)");
        }
        for (int n = 1; n <= l.total(); n++) {
            if (!l.campo(n, 1, 3).equals(perfil.banco())) {
                throw new ArquivoInvalidoException(n, "banco diferente do header");
            }
        }

        List<CreditoRetorno> creditos = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        LocalDate dataCredito = null;
        int ultima = l.total();
        int lotes = 0;
        int n = 2;
        while (n < ultima) {
            int inicio = n;
            exigirTipo(l, n, "1", "header de lote");
            String lote = l.campo(n, 4, 7);
            if (!l.campo(n, 9, 9).equals("C") || !perfil.servicosAceitos().contains(l.campo(n, 10, 11))) {
                throw new ArquivoInvalidoException(n, "lote com operação ou serviço não suportado (pos. 9-11)");
            }
            BigDecimal somaLote = BigDecimal.ZERO;
            int sequencial = 0;
            n++;
            while (n < ultima && l.campo(n, 8, 8).equals("3")) {
                exigirDetalhe(l, n, lote, ++sequencial);
                if (!l.campo(n, 14, 14).equals("A")) {
                    throw new ArquivoInvalidoException(n, "segmento A esperado");
                }
                int a = n++;
                List<Identificador> ids = new ArrayList<>();
                perfil.seuNumero().apply(l.campo(a, 74, 93)).ifPresent(ids::add);
                while (n < ultima && l.campo(n, 8, 8).equals("3") && !l.campo(n, 14, 14).equals("A")) {
                    exigirDetalhe(l, n, lote, ++sequencial);
                    String segmento = l.campo(n, 14, 14);
                    if (segmento.equals("B")) {
                        lerCpf(l, n, ids);
                    } else if (!segmento.equals("C") && !segmento.equals("Z")) {
                        throw new ArquivoInvalidoException(n, "segmento " + segmento + " não suportado");
                    }
                    n++;
                }
                if (ids.isEmpty()) {
                    throw new ArquivoInvalidoException(a, "crédito sem matrícula nem CPF");
                }
                BigDecimal valor = l.valor(a, 120, 134, "valor do pagamento (pos. 120-134)");
                somaLote = somaLote.add(valor);
                LocalDate efetiva = l.data(a, 155, 162, "data real (pos. 155-162)");
                LocalDate data = efetiva != null ? efetiva : l.data(a, 94, 101, "data do pagamento (pos. 94-101)");
                if (data != null && (dataCredito == null || data.isAfter(dataCredito))) {
                    dataCredito = data;
                }
                creditos.add(new CreditoRetorno(a, ids, l.campo(a, 44, 73).strip(), l.campo(a, 24, 28),
                        l.campo(a, 30, 41), l.campo(a, 42, 42), valor, l.ocorrencias(a, 231, 240)));
            }
            exigirTipo(l, n, "5", "trailer de lote");
            if (!l.campo(n, 4, 7).equals(lote)) {
                throw new ArquivoInvalidoException(n, "trailer não pertence ao lote aberto");
            }
            if (l.inteiro(n, 18, 23, "quantidade de registros do lote") != n - inicio + 1) {
                throw new ArquivoInvalidoException(n, "quantidade de registros do lote não confere");
            }
            if (l.valor(n, 24, 41, "valor total do lote").compareTo(somaLote) != 0) {
                throw new ArquivoInvalidoException(n, "valor total do lote difere da soma dos créditos");
            }
            total = total.add(somaLote);
            lotes++;
            n++;
        }
        exigirTipo(l, ultima, "9", "trailer de arquivo");
        if (n != ultima
                || l.inteiro(ultima, 18, 23, "quantidade de lotes") != lotes
                || l.inteiro(ultima, 24, 29, "quantidade de registros") != ultima) {
            throw new ArquivoInvalidoException(ultima, "totais do trailer de arquivo não conferem");
        }
        return new RetornoPadronizado(layout(), new Convenio(perfil.banco(), l.campo(1, 33, 52).strip()),
                l.data(1, 144, 151, "data de geração"), dataCredito, creditos, total);
    }

    private static void lerCpf(Linhas l, int n, List<Identificador> ids) {
        String inscricao = l.campo(n, 19, 32);
        if (l.campo(n, 18, 18).equals("1") && inscricao.matches("000[0-9]{11}") && !inscricao.matches("0+")) {
            ids.add(Identificador.cpf(inscricao.substring(3)));
        }
    }

    private static void exigirDetalhe(Linhas l, int n, String lote, int sequencial) {
        if (!l.campo(n, 4, 7).equals(lote)) {
            throw new ArquivoInvalidoException(n, "detalhe não pertence ao lote aberto");
        }
        if (l.inteiro(n, 9, 13, "sequencial no lote") != sequencial) {
            throw new ArquivoInvalidoException(n, "sequencial no lote fora de ordem, esperado " + sequencial);
        }
    }

    private static void exigirTipo(Linhas l, int n, String tipo, String nome) {
        if (!l.campo(n, 8, 8).equals(tipo)) {
            throw new ArquivoInvalidoException(n, nome + " (tipo " + tipo + ") esperado");
        }
    }
}
