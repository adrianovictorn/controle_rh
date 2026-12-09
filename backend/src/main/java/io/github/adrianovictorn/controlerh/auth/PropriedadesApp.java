package io.github.adrianovictorn.controlerh.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/** Propriedades {@code app.*} de application.properties (valores sensíveis vêm de variáveis de ambiente). */
@ConfigurationProperties(prefix = "app")
public record PropriedadesApp(Jwt jwt, AdminInicial adminInicial, Cors cors) {

    /** @param secret chave HMAC em Base64 (≥ 32 bytes); vazia gera chave aleatória por execução (proibido no profile prod) */
    public record Jwt(String secret, Duration expiracao) {

        @Override
        public String toString() {
            return "Jwt[secret=" + (secret == null || secret.isBlank() ? "<vazia>" : "***") + ", expiracao=" + expiracao + "]";
        }
    }

    public record AdminInicial(String login, String senha) {

        @Override
        public String toString() {
            return "AdminInicial[login=" + login + ", senha=***]";
        }
    }

    public record Cors(List<String> origens) {
    }
}
