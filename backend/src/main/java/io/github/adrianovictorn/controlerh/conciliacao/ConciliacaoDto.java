package io.github.adrianovictorn.controlerh.conciliacao;

import io.github.adrianovictorn.controlerh.cnab.DetalheRetorno;
import io.github.adrianovictorn.controlerh.common.ContaBancaria;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetorno;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

public final class ConciliacaoDto {

    private ConciliacaoDto() {
    }

    public record Consulta(YearMonth competencia, Totais totais, List<Item> itens) {
    }

    /** Totais do conjunto filtrado. */
    public record Totais(int itens, int pagos, int rejeitados, int pendentes, int divergentes,
                         BigDecimal valorPrevisto, BigDecimal valorPago, BigDecimal valorRejeitado) {
    }

    /**
     * Uma linha da tela de conciliação. Agência e conta completas só para o ADMIN; para o OPERADOR a agência
     * não é enviada e a conta sai mascarada. O nome do favorecido (titular da conta no banco)
     * só é enviado quando ajuda a investigar: alerta de nome ou matrícula sem cadastro.
     */
    public record Item(
            Long id,
            String matricula,
            String matriculaBanco,
            Long servidorId,
            String nome,
            CentroCusto centroCusto,
            StatusConciliacao status,
            MotivoDivergencia motivo,
            boolean alertaNome,
            String nomeFavorecido,
            BigDecimal valorPrevisto,
            BigDecimal valorRetorno,
            String agencia,
            String conta,
            List<String> codigosOcorrencia) {

        static Item de(ConciliacaoItem c, boolean contaCompleta) {
            OcorrenciaRetorno o = c.getOcorrenciaRetorno();
            boolean mostrarFavorecido = o != null && (c.isAlertaNome() || c.getServidor() == null);
            return new Item(
                    c.getId(),
                    c.getServidor() != null ? c.getServidor().getMatricula() : c.getMatriculaBanco(),
                    c.getMatriculaBanco(),
                    c.getServidor() != null ? c.getServidor().getId() : null,
                    c.getServidor() != null ? c.getServidor().getNome() : null,
                    c.getCentroCusto() == null ? null : new CentroCusto(c.getCentroCusto().getId(),
                            c.getCentroCusto().getCodigo(), c.getCentroCusto().getDescricao()),
                    c.getStatus(),
                    c.getMotivo(),
                    c.isAlertaNome(),
                    mostrarFavorecido ? o.getNomeFavorecido() : null,
                    c.getValorPrevisto(),
                    c.getValorRetorno(),
                    o == null || !contaCompleta ? null : ContaBancaria.agencia(o.getAgencia()),
                    o == null ? null : contaCompleta ? ContaBancaria.conta(o.getConta(), o.getDigitoConta())
                            : o.contaMascarada(),
                    o == null ? List.of() : DetalheRetorno.separarCodigos(o.getCodigosOcorrencia()));
        }

        /** Sem nome nem valores. */
        @Override
        public String toString() {
            return "Item[id=" + id + ", matriculaBanco=" + matriculaBanco + ", status=" + status + ", motivo=" + motivo + "]";
        }
    }

    public record CentroCusto(Long id, Integer codigo, String descricao) {
    }
}
