package io.github.adrianovictorn.controlerh.centrocusto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class CentroCustoDto {

    private CentroCustoDto() {
    }

    public record Requisicao(
            @NotNull @Positive Integer codigo,
            @NotBlank @Size(max = 120) String descricao,
            Boolean ativo) {
    }

    public record Resposta(Long id, Integer codigo, String descricao, boolean ativo) {

        static Resposta de(CentroCusto c) {
            return new Resposta(c.getId(), c.getCodigo(), c.getDescricao(), c.isAtivo());
        }
    }
}
