package io.github.adrianovictorn.controlerh.conciliacao;

import java.math.BigDecimal;
import java.util.List;

/**
 * Dados de uma competência para o motor de conciliação. Ids são opacos para o motor (vêm do banco de dados).
 *
 * @param cadastro    servidores cadastrados (ativos ou não), usados para identificar a matrícula do retorno
 * @param folha       lançamentos da folha da competência; se vazio, os servidores ativos são o conjunto esperado
 * @param ocorrencias créditos de todos os retornos importados para a competência
 */
public record EntradaConciliacao(List<Servidor> cadastro, List<Lancamento> folha, List<Ocorrencia> ocorrencias) {

    public EntradaConciliacao {
        cadastro = List.copyOf(cadastro);
        folha = List.copyOf(folha);
        ocorrencias = List.copyOf(ocorrencias);
    }

    @Override
    public String toString() {
        return "EntradaConciliacao[cadastro=" + cadastro.size() + ", folha=" + folha.size()
                + ", ocorrencias=" + ocorrencias.size() + "]";
    }

    public record Servidor(long id, String matricula, String nome, Long centroCustoId, boolean ativo) {

        @Override
        public String toString() {
            return "Servidor[id=" + id + ", matricula=" + matricula + "]";
        }
    }

    public record Lancamento(long id, long servidorId, Long centroCustoId, BigDecimal liquido) {

        @Override
        public String toString() {
            return "Lancamento[id=" + id + ", servidorId=" + servidorId + "]";
        }
    }

    /**
     * @param ordem posição cronológica da importação (maior = mais recente); desempata reprocessamentos
     */
    public record Ocorrencia(long id, long ordem, int sequencial, String matriculaBanco, String nomeFavorecido,
                             BigDecimal valor, ResultadoOcorrencia resultado) {

        @Override
        public String toString() {
            return "Ocorrencia[id=" + id + ", matriculaBanco=" + matriculaBanco + ", resultado=" + resultado + "]";
        }
    }
}
