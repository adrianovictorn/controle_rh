package io.github.adrianovictorn.controlerh.ocorrencia;

import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.YearMonth;
import java.util.List;

public final class CodigoOcorrenciaDto {

    private CodigoOcorrenciaDto() {
    }

    public record Requisicao(
            @NotBlank @Size(max = 200) String descricao,
            @NotNull ResultadoOcorrencia resultado,
            boolean confirmado) {
    }

    public record Resposta(String banco, String codigo, String descricao, ResultadoOcorrencia resultado,
                           boolean confirmado) {

        static Resposta de(CodigoOcorrencia c) {
            return new Resposta(c.getId().getBanco(), c.getId().getCodigo(), c.getDescricao(), c.getResultado(),
                    c.isConfirmado());
        }
    }

    /** Efeito da alteração: quantos créditos mudaram de resultado e quais competências foram reconciliadas. */
    public record Alteracao(Resposta codigo, int creditosReclassificados, List<YearMonth> competenciasRecalculadas) {
    }
}
