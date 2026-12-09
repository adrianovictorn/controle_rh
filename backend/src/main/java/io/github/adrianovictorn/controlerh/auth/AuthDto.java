package io.github.adrianovictorn.controlerh.auth;

import io.github.adrianovictorn.controlerh.usuario.Perfil;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDto {

    private AuthDto() {
    }

    public record Login(@NotBlank @Size(max = 60) String login, @NotBlank @Size(max = 72) String senha) {

        /** Nunca imprime a senha. */
        @Override
        public String toString() {
            return "Login[login=" + login + "]";
        }
    }

    public record TrocaSenha(@NotBlank @Size(max = 200) String senhaAtual,
                             @NotBlank @Size(min = 10, max = 72, message = "deve ter entre 10 e 72 caracteres") String novaSenha) {

        @Override
        public String toString() {
            return "TrocaSenha[***]";
        }
    }

    public record Sessao(String token, String tipo, Instant expiraEm, Eu usuario) {

        /** Nunca imprime o token. */
        @Override
        public String toString() {
            return "Sessao[usuario=" + (usuario == null ? null : usuario.login()) + ", expiraEm=" + expiraEm + "]";
        }
    }

    /** @param trocaSenhaObrigatoria o frontend deve levar direto à troca de senha */
    public record Eu(String login, String nome, Perfil perfil, boolean trocaSenhaObrigatoria) {

        public static Eu de(Usuario u) {
            return new Eu(u.getLogin(), u.getNome(), u.getPerfil(), u.isTrocaSenhaObrigatoria());
        }
    }
}
