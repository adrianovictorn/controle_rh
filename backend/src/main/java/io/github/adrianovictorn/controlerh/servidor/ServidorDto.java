package io.github.adrianovictorn.controlerh.servidor;

import io.github.adrianovictorn.controlerh.common.Cpf;
import io.github.adrianovictorn.controlerh.common.Mascaramento;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.YearMonth;

public final class ServidorDto {

    private ServidorDto() {
    }

    public record Requisicao(
            @NotBlank @Pattern(regexp = "0*[1-9]\\d{0,9}", message = "deve conter apenas dígitos") String matricula,
            @NotBlank @Size(max = 120) String nome,
            String cpf,
            @Size(max = 120) String cargo,
            @Size(max = 120) String cargoExercido,
            @Size(max = 60) String regime,
            @NotNull Long centroCustoId,
            Boolean ativo,
            /* Na edição, CPF vazio mantém o atual (a API só devolve o CPF mascarado); true remove o CPF. */
            Boolean removerCpf) {

        @AssertTrue(message = "CPF inválido")
        public boolean isCpfValido() {
            return cpf == null || cpf.isBlank() || Cpf.valido(cpf);
        }

        @Override
        public String toString() {
            return "Requisicao[matricula=" + matricula + ", cpf=" + Mascaramento.cpf(cpf) + "]";
        }
    }

    /** CPF sempre mascarado. */
    public record Resposta(
            Long id,
            String matricula,
            String matriculaBanco,
            String nome,
            String cpf,
            String cargo,
            String cargoExercido,
            String regime,
            CentroCustoResumo centroCusto,
            boolean ativo,
            /* Primeira competência fora da folha, se o desligamento foi confirmado. */
            YearMonth desligadoEm) {

        static Resposta de(Servidor s) {
            return new Resposta(s.getId(), s.getMatricula(), s.getMatriculaBanco(), s.getNome(),
                    Mascaramento.cpf(s.getCpf()), s.getCargo(), s.getCargoExercido(), s.getRegime(),
                    new CentroCustoResumo(s.getCentroCusto().getId(), s.getCentroCusto().getCodigo(),
                            s.getCentroCusto().getDescricao()),
                    s.isAtivo(), s.getDesligadoEm() == null ? null : YearMonth.from(s.getDesligadoEm()));
        }
    }

    public record CentroCustoResumo(Long id, Integer codigo, String descricao) {
    }

    /** Competência de um desligamento ou de uma ausência vista ({@code 2026-12}). */
    public record Competencia(@NotNull YearMonth competencia) {
    }
}
