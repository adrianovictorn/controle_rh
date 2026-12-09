package io.github.adrianovictorn.controlerh.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class UsuarioDto {

    private UsuarioDto() {
    }

    public record Criacao(
            @NotBlank @Size(max = 120) String nome,
            @NotBlank @Pattern(regexp = "[a-zA-Z0-9._-]{3,60}", message = "use de 3 a 60 letras, números, ponto, hífen ou sublinhado") String login,
            @NotBlank @Size(min = 10, max = 72, message = "deve ter entre 10 e 72 caracteres") String senha,
            @NotNull Perfil perfil) {

        @Override
        public String toString() {
            return "Criacao[login=" + login + ", perfil=" + perfil + "]";
        }
    }

    /** {@code novaSenha} opcional: redefinição pelo ADMIN. */
    public record Atualizacao(
            @NotBlank @Size(max = 120) String nome,
            @NotNull Perfil perfil,
            @NotNull Boolean ativo,
            @Size(min = 10, max = 72, message = "deve ter entre 10 e 72 caracteres") String novaSenha) {

        @Override
        public String toString() {
            return "Atualizacao[perfil=" + perfil + ", ativo=" + ativo + "]";
        }
    }

    /** Nunca inclui o hash da senha. */
    public record Resposta(Long id, String nome, String login, Perfil perfil, boolean ativo, Instant criadoEm,
                           Instant ultimoLoginEm) {

        static Resposta de(Usuario u) {
            return new Resposta(u.getId(), u.getNome(), u.getLogin(), u.getPerfil(), u.isAtivo(), u.getCriadoEm(),
                    u.getUltimoLoginEm());
        }
    }
}
