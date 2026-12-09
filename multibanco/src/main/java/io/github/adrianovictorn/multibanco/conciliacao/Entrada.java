package io.github.adrianovictorn.multibanco.conciliacao;

import io.github.adrianovictorn.multibanco.modelo.Convenio;
import io.github.adrianovictorn.multibanco.modelo.Identificador;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Dados de uma competência.
 *
 * @param convenios convênios ativos, isto é, de quem se espera retorno
 * @param folha     se vazia, os servidores ativos são o conjunto esperado
 */
public record Entrada(Set<Convenio> convenios, List<Servidor> cadastro, List<Lancamento> folha, List<Credito> creditos) {

    public Entrada {
        convenios = Set.copyOf(convenios);
        cadastro = List.copyOf(cadastro);
        folha = List.copyOf(folha);
        creditos = List.copyOf(creditos);
    }

    /**
     * @param cpf      opcional
     * @param convenio por onde o servidor recebe; nulo quando desconhecido
     */
    public record Servidor(long id, String matricula, String nome, String cpf, Convenio convenio, boolean ativo) {
        @Override
        public String toString() {
            return "Servidor[id=" + id + "]";
        }
    }

    public record Lancamento(long id, long servidorId, BigDecimal liquido) {
        @Override
        public String toString() {
            return "Lancamento[id=" + id + "]";
        }
    }

    /** @param ordem posição cronológica da importação (maior = mais recente) */
    public record Credito(long id, long ordem, Convenio convenio, List<Identificador> identificadores,
                          String nomeFavorecido, BigDecimal valor, Resultado resultado) {
        public Credito {
            identificadores = List.copyOf(identificadores);
        }

        @Override
        public String toString() {
            return "Credito[id=" + id + ", resultado=" + resultado + "]";
        }
    }
}
