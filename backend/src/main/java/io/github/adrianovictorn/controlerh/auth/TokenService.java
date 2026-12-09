package io.github.adrianovictorn.controlerh.auth;

import io.github.adrianovictorn.controlerh.usuario.Usuario;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Emite o JWT de acesso. O token não carrega dados pessoais: só login, perfil e validade. */
@Service
@RequiredArgsConstructor
public class TokenService {

    static final String EMISSOR = "controle-pagamento";
    static final String CLAIM_EMITIDO_EM_MS = "emitido_em_ms";

    private final JwtEncoder encoder;
    private final PropriedadesApp propriedades;
    private final Clock relogio = Clock.systemUTC();

    public record Token(String valor, Instant expiraEm) {

        @Override
        public String toString() {
            return "Token[expiraEm=" + expiraEm + "]";
        }
    }

    public Token emitir(Usuario usuario) {
        Instant agora = Instant.now(relogio);
        Duration validade = propriedades.jwt().expiracao() == null ? Duration.ofHours(2) : propriedades.jwt().expiracao();
        Instant expira = agora.plus(validade);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMISSOR)
                .subject(usuario.getLogin())
                .issuedAt(agora)
                .expiresAt(expira)
                .claim("perfil", usuario.getPerfil().name())
                // "iat" tem precisão de segundos; este claim permite recusar tokens emitidos no mesmo
                // segundo, mas antes, de uma troca de senha.
                .claim(CLAIM_EMITIDO_EM_MS, agora.toEpochMilli())
                .build();
        String valor = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new Token(valor, expira);
    }
}
