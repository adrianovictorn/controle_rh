package io.github.adrianovictorn.controlerh.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import io.github.adrianovictorn.controlerh.usuario.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jwt.JwtValidators;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

/**
 * API stateless: login devolve um JWT (HMAC-SHA256) que vai no header {@code Authorization: Bearer}.
 * Matriz de permissões em {@code docs/03-modelo-dados-arquitetura.md}.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(PropriedadesApp.class)
public class SegurancaConfig {

    static final String PREFIXO_PAPEL = "ROLE_";
    private static final String TOKEN_INVALIDO = "token inválido";
    static final String PAPEL_TROCA_SENHA = "TROCA_SENHA";

    @Bean
    SecurityFilterChain filtroSeguranca(HttpSecurity http,
                                        Converter<Jwt, AbstractAuthenticationToken> conversorJwt) throws Exception {
        http
                // Sem sessão nem cookie de autenticação: o token vai no header, então CSRF não se aplica.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Únicas rotas liberadas enquanto a troca de senha estiver pendente (papel TROCA_SENHA).
                        .requestMatchers(HttpMethod.GET, "/api/auth/eu").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/auth/senha").authenticated()
                        .requestMatchers("/api/usuarios/**").hasRole("ADMIN")
                        .requestMatchers("/api/relatorios/nominal/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/centros-custo/**", "/api/servidores/**",
                                "/api/conciliacao/*/recalcular").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/centros-custo/**", "/api/servidores/**",
                                "/api/codigos-ocorrencia/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("ADMIN")
                        .requestMatchers("/api/**").hasAnyRole("ADMIN", "OPERADOR")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(conversorJwt)));
        return http.build();
    }

    /**
     * O perfil vem do banco a cada requisição, não do token: desativar um usuário ou trocar seu perfil
     * vale imediatamente, sem esperar o token expirar. Tokens emitidos antes de uma troca de senha são recusados.
     * A mensagem é sempre genérica, para não revelar se o usuário existe.
     */
    @Bean
    Converter<Jwt, AbstractAuthenticationToken> conversorJwt(UsuarioRepository usuarios) {
        return jwt -> {
            Usuario u = usuarios.findByLoginAndAtivoTrue(jwt.getSubject())
                    .orElseThrow(() -> new InvalidBearerTokenException(TOKEN_INVALIDO));
            if (emitidoAntesDaTrocaDeSenha(jwt, u.getCredenciaisAlteradasEm())) {
                throw new InvalidBearerTokenException(TOKEN_INVALIDO);
            }
            // Com troca de senha pendente, o perfil real não é concedido: só a troca de senha fica acessível.
            String papel = u.isTrocaSenhaObrigatoria() ? PAPEL_TROCA_SENHA : u.getPerfil().name();
            return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(PREFIXO_PAPEL + papel)),
                    u.getLogin());
        };
    }

    /**
     * Compara em milissegundos (claim próprio). Sem o claim, cai no {@code iat} (segundos), aceitando o
     * mesmo segundo da troca para não recusar o token recém-emitido.
     */
    static boolean emitidoAntesDaTrocaDeSenha(Jwt jwt, Instant alteradas) {
        if (alteradas == null) {
            return false;
        }
        Object ms = jwt.getClaims().get(TokenService.CLAIM_EMITIDO_EM_MS);
        if (ms instanceof Number numero) {
            return Instant.ofEpochMilli(numero.longValue()).isBefore(alteradas);
        }
        return jwt.getIssuedAt() == null || jwt.getIssuedAt().isBefore(alteradas.truncatedTo(ChronoUnit.SECONDS));
    }

    @Bean
    SecretKey chaveJwt(PropriedadesApp propriedades, Environment ambiente) {
        String secret = propriedades.jwt().secret();
        byte[] bytes;
        if (secret == null || secret.isBlank()) {
            if (ambiente.matchesProfiles("prod")) {
                throw new IllegalStateException("APP_JWT_SECRET é obrigatória no profile prod");
            }
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            log.warn("APP_JWT_SECRET não definida: usando chave aleatória; os tokens deixam de valer ao reiniciar");
        } else {
            bytes = Base64.getDecoder().decode(secret.strip());
            if (bytes.length < 32) {
                throw new IllegalStateException("APP_JWT_SECRET deve ter pelo menos 32 bytes (256 bits) em Base64");
            }
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey chave) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(chave));
    }

    /**
     * O login ignora o header Authorization: um cliente que reenvie um token antigo (ex.: logo após trocar a
     * senha) não pode ser barrado pelo filtro JWT antes de verificar a senha.
     */
    @Bean
    BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver padrao = new DefaultBearerTokenResolver();
        return request -> "/api/auth/login".equals(request.getRequestURI()) ? null : padrao.resolve(request);
    }

    /** Valida assinatura, validade e emissor. */
    @Bean
    JwtDecoder jwtDecoder(SecretKey chave) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(chave).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TokenService.EMISSOR));
        return decoder;
    }

    /** BCrypt por padrão, com prefixo {@code {bcrypt}} para permitir troca de algoritmo no futuro. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(UsuarioRepository usuarios) {
        return login -> usuarios.findByLogin(login)
                .map(u -> User.withUsername(u.getLogin())
                        .password(u.getSenhaHash())
                        .roles(u.getPerfil().name())
                        .disabled(!u.isAtivo())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("não encontrado"));
    }

    /** Verifica login e senha; para login inexistente, compara com hash fictício (tempo constante). */
    @Bean
    AuthenticationManager authenticationManager(UserDetailsService uds, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(uds);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(PropriedadesApp propriedades) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(propriedades.cors() == null || propriedades.cors().origens() == null
                ? List.of() : propriedades.cors().origens());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Content-Disposition"));
        UrlBasedCorsConfigurationSource fonte = new UrlBasedCorsConfigurationSource();
        fonte.registerCorsConfiguration("/api/**", cors);
        return fonte;
    }
}
