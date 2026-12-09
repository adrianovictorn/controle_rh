package io.github.adrianovictorn.controlerh;

import io.github.adrianovictorn.controlerh.auditoria.Auditoria;
import io.github.adrianovictorn.controlerh.auditoria.AuditoriaRepository;
import io.github.adrianovictorn.controlerh.auth.AdminInicial;
import io.github.adrianovictorn.controlerh.usuario.Perfil;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import io.github.adrianovictorn.controlerh.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Login JWT, matriz de permissões ADMIN × OPERADOR, bloqueio por força bruta e auditoria de login. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class SegurancaTest {

    private static final String SENHA = "senha-forte-123";

    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarios;
    @Autowired AuditoriaRepository auditoria;
    @Autowired PasswordEncoder encoder;
    @Autowired AdminInicial adminInicial;
    @Autowired JwtEncoder jwtEncoder;

    private Usuario admin;
    private Usuario operador;

    @BeforeEach
    void usuarios() {
        admin = usuario("admin.teste", Perfil.ADMIN);
        operador = usuario("operador.teste", Perfil.OPERADOR);
    }

    @Test
    void loginDevolveTokenQueAutenticaAsRequisicoes() throws Exception {
        String token = login("Operador.Teste ", SENHA); // login normalizado (maiúsculas e espaços)

        mvc.perform(get("/api/auth/eu").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("operador.teste"))
                .andExpect(jsonPath("$.perfil").value("OPERADOR"));
        assertThat(usuarios.findByLogin("operador.teste")).get().extracting(Usuario::getUltimoLoginEm).isNotNull();
    }

    @Test
    void credenciaisInvalidasTemRespostaUnicaSemRevelarSeOLoginExiste() throws Exception {
        String senhaErrada = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoLogin("operador.teste", "errada-123456")))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        String inexistente = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoLogin("ninguem", "errada-123456")))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat(senhaErrada).contains("login ou senha inválidos").isEqualTo(inexistente);
    }

    @Test
    void semTokenOuComTokenInvalidoRetorna401() throws Exception {
        mvc.perform(get("/api/centros-custo")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/centros-custo").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized());
        // Token assinado com outra chave.
        mvc.perform(get("/api/centros-custo").header(HttpHeaders.AUTHORIZATION,
                        "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbi50ZXN0ZSJ9.f6k7dmGbHDNOnW6XyJQhMJNx3fUQuZp8X0Hx1Q9Zt1g"))
                .andExpect(status().isUnauthorized());
        // Rotas fora de /api não existem para o mundo externo.
        mvc.perform(get("/qualquer-coisa")).andExpect(status().isUnauthorized());
    }

    @Test
    void matrizDePermissoes() throws Exception {
        String op = login("operador.teste", SENHA);
        String adm = login("admin.teste", SENHA);

        // Consultas e importações: ambos os perfis.
        for (String token : List.of(op, adm)) {
            com(token, get("/api/centros-custo")).andExpect(status().isOk());
            com(token, get("/api/servidores")).andExpect(status().isOk());
            com(token, get("/api/importacoes")).andExpect(status().isOk());
            com(token, get("/api/conciliacao").param("competencia", "2026-10")).andExpect(status().isOk());
            com(token, get("/api/codigos-ocorrencia/237")).andExpect(status().isOk());
            // Passa pela segurança; 404 porque não há conciliação nesta competência.
            com(token, get("/api/relatorios/totais/pdf").param("competencia", "1999-01")).andExpect(status().isNotFound());
            // Passa pela segurança e para na validação do arquivo vazio (400), não em 403.
            com(token, multipart("/api/importacoes/retorno")
                    .file(new MockMultipartFile("arquivo", "vazio.ret", "text/plain", new byte[0])))
                    .andExpect(status().isBadRequest());
        }

        // Alterações de cadastro, códigos, recálculo e usuários: só ADMIN.
        String cc = "{\"codigo\": 902, \"descricao\": \"CC PERMISSAO\"}";
        com(op, post("/api/centros-custo").contentType(MediaType.APPLICATION_JSON).content(cc)).andExpect(status().isForbidden());
        com(adm, post("/api/centros-custo").contentType(MediaType.APPLICATION_JSON).content(cc)).andExpect(status().isCreated());

        String codigo = "{\"descricao\": \"X\", \"resultado\": \"REJEITADO\", \"confirmado\": false}";
        com(op, put("/api/codigos-ocorrencia/237/ZZ").contentType(MediaType.APPLICATION_JSON).content(codigo)).andExpect(status().isForbidden());
        com(adm, put("/api/codigos-ocorrencia/237/ZZ").contentType(MediaType.APPLICATION_JSON).content(codigo)).andExpect(status().isOk());

        com(op, post("/api/conciliacao/2026-10/recalcular")).andExpect(status().isForbidden());
        com(adm, post("/api/conciliacao/2026-10/recalcular")).andExpect(status().isOk());

        com(op, get("/api/usuarios")).andExpect(status().isForbidden());
        com(adm, get("/api/usuarios")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("senha"))))
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    @Test
    void desativarOuRebaixarUsuarioValeNaHoraMesmoComTokenValido() throws Exception {
        String op = login("operador.teste", SENHA);
        String adm = login("admin.teste", SENHA);

        operador.setPerfil(Perfil.ADMIN);
        usuarios.flush();
        com(op, get("/api/usuarios")).andExpect(status().isOk());

        com(adm, put("/api/usuarios/" + operador.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Operador\", \"perfil\": \"OPERADOR\", \"ativo\": false}"))
                .andExpect(status().isOk());
        com(op, get("/api/centros-custo")).andExpect(status().isUnauthorized());
    }

    @Test
    void bloqueiaAposCincoFalhasMesmoComASenhaCerta() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content(corpoLogin("operador.teste", "errada-123456"))).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoLogin("operador.teste", SENHA)))
                .andExpect(status().isTooManyRequests());
        // Outro usuário não é afetado.
        login("admin.teste", SENHA);

        List<String> acoes = auditoria.findByLoginOrderByIdAsc("operador.teste").stream().map(Auditoria::getAcao).toList();
        assertThat(acoes).containsExactly("LOGIN_FALHA", "LOGIN_FALHA", "LOGIN_FALHA", "LOGIN_FALHA", "LOGIN_FALHA",
                "LOGIN_BLOQUEADO");
        assertThat(auditoria.findByLoginOrderByIdAsc("operador.teste"))
                .allSatisfy(a -> assertThat(a.getDetalhe() == null ? "" : a.getDetalhe()).doesNotContain("errada"));
    }

    @Test
    void cadastroDeUsuariosERegraDoUltimoAdmin() throws Exception {
        String adm = login("admin.teste", SENHA);

        com(adm, post("/api/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Novo\", \"login\": \"novo\", \"senha\": \"curta\", \"perfil\": \"OPERADOR\"}"))
                .andExpect(status().isBadRequest());
        com(adm, post("/api/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Novo\", \"login\": \"Novo.Usuario\", \"senha\": \"uma-senha-boa\", \"perfil\": \"OPERADOR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.login").value("novo.usuario"))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
        login("novo.usuario", "uma-senha-boa");

        // admin.teste é o único ADMIN ativo: não pode se rebaixar nem se desativar.
        com(adm, put("/api/usuarios/" + admin.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Admin\", \"perfil\": \"OPERADOR\", \"ativo\": true}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void trocaDeSenhaExigeASenhaAtualEDerrubaTokensAntigos() throws Exception {
        String op = login("operador.teste", SENHA);

        com(op, put("/api/auth/senha").contentType(MediaType.APPLICATION_JSON)
                .content("{\"senhaAtual\": \"errada\", \"novaSenha\": \"nova-senha-boa\"}"))
                .andExpect(status().isUnprocessableContent());
        com(op, put("/api/auth/senha").contentType(MediaType.APPLICATION_JSON)
                .content("{\"senhaAtual\": \"" + SENHA + "\", \"novaSenha\": \"nova-senha-boa\"}"))
                .andExpect(status().isNoContent());

        com(op, get("/api/auth/eu")).andExpect(status().isUnauthorized());
        String novo = login("operador.teste", "nova-senha-boa");
        com(novo, get("/api/auth/eu")).andExpect(status().isOk());
        assertThat(auditoria.findByLoginOrderByIdAsc("operador.teste")).extracting(Auditoria::getAcao)
                .contains("SENHA_ALTERACAO_FALHA", "SENHA_ALTERADA");
    }

    @Test
    void redefinicaoDeSenhaPeloAdminDerrubaASessaoDoUsuario() throws Exception {
        String op = login("operador.teste", SENHA);
        String adm = login("admin.teste", SENHA);

        com(adm, put("/api/usuarios/" + operador.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Operador\", \"perfil\": \"OPERADOR\", \"ativo\": true, \"novaSenha\": \"redefinida-123\"}"))
                .andExpect(status().isOk());
        com(op, get("/api/centros-custo")).andExpect(status().isUnauthorized());
        login("operador.teste", "redefinida-123");
    }

    @Test
    void errosNaTrocaDeSenhaContamParaOBloqueio() throws Exception {
        String op = login("operador.teste", SENHA);
        for (int i = 0; i < 5; i++) {
            com(op, put("/api/auth/senha").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"senhaAtual\": \"chute-" + i + "\", \"novaSenha\": \"nova-senha-boa\"}"))
                    .andExpect(status().isUnprocessableContent());
        }
        com(op, put("/api/auth/senha").contentType(MediaType.APPLICATION_JSON)
                .content("{\"senhaAtual\": \"" + SENHA + "\", \"novaSenha\": \"nova-senha-boa\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void loginInexistenteNaoGravaOTextoDigitado() throws Exception {
        String digitado = "talvez-uma-senha-digitada-no-campo-errado";
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(corpoLogin(digitado, "x")))
                .andExpect(status().isUnauthorized());

        assertThat(auditoria.findByLoginOrderByIdAsc(digitado)).isEmpty();
        assertThat(auditoria.findByAcaoOrderByIdAsc("LOGIN_FALHA")).last().satisfies(a -> {
            assertThat(a.getLogin()).isNull();
            assertThat(a.getDetalhe()).contains("loginDesconhecido").doesNotContain(digitado);
        });
    }

    @Test
    void tokenDeOutroEmissorERecusadoMesmoComAssinaturaValida() throws Exception {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("outro-sistema").subject("admin.teste")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
        String forjado = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();

        com(forjado, get("/api/auth/eu")).andExpect(status().isUnauthorized());
    }

    @Test
    void senhaComAcentosAcimaDe72BytesERecusadaComMensagemClara() throws Exception {
        String adm = login("admin.teste", SENHA);
        String senha = "ç".repeat(40); // 40 caracteres, 80 bytes

        com(adm, post("/api/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Acento\", \"login\": \"acento\", \"senha\": \"" + senha + "\", \"perfil\": \"OPERADOR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("72 bytes")));
    }

    @Test
    void usuarioComTrocaDeSenhaPendenteSoConsegueTrocarASenha() throws Exception {
        operador.setTrocaSenhaObrigatoria(true);
        usuarios.flush();
        String op = login("operador.teste", SENHA);

        com(op, get("/api/auth/eu")).andExpect(status().isOk())
                .andExpect(jsonPath("$.trocaSenhaObrigatoria").value(true));
        com(op, get("/api/centros-custo")).andExpect(status().isForbidden());
        com(op, get("/api/conciliacao").param("competencia", "2026-10")).andExpect(status().isForbidden());

        com(op, put("/api/auth/senha").contentType(MediaType.APPLICATION_JSON)
                .content("{\"senhaAtual\": \"" + SENHA + "\", \"novaSenha\": \"minha-senha-nova\"}"))
                .andExpect(status().isNoContent());
        String novo = login("operador.teste", "minha-senha-nova");
        com(novo, get("/api/auth/eu")).andExpect(jsonPath("$.trocaSenhaObrigatoria").value(false));
        com(novo, get("/api/centros-custo")).andExpect(status().isOk());
    }

    @Test
    void usuarioCriadoPeloAdminPrecisaTrocarASenha() throws Exception {
        String adm = login("admin.teste", SENHA);
        com(adm, post("/api/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Novo\", \"login\": \"recem.criado\", \"senha\": \"senha-provisoria\", \"perfil\": \"ADMIN\"}"))
                .andExpect(status().isCreated());

        String novo = login("recem.criado", "senha-provisoria");
        com(novo, get("/api/usuarios")).andExpect(status().isForbidden());
    }

    @Test
    void loginLogoAposTrocarASenhaFuncionaMesmoReenviandoOTokenAntigo() throws Exception {
        // Reproduz o defeito encontrado no teste de ponta a ponta: o cliente reenviava o token antigo no login.
        String antigo = login("operador.teste", SENHA);
        com(antigo, put("/api/auth/senha").contentType(MediaType.APPLICATION_JSON)
                .content("{\"senhaAtual\": \"" + SENHA + "\", \"novaSenha\": \"senha-trocada-123\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, "Bearer " + antigo)
                        .contentType(MediaType.APPLICATION_JSON).content(corpoLogin("operador.teste", "senha-trocada-123")))
                .andExpect(status().isOk());
        // Sem espera: o token antigo cai mesmo no mesmo segundo da troca (precisão de milissegundos).
        com(antigo, get("/api/auth/eu")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminInicialSoECriadoComTabelaVazia() {
        // Já existem usuários neste teste: nada a fazer.
        assertThat(adminInicial.criarSeNecessario()).isFalse();
    }

    // ------------------------------------------------------------------ apoio

    private Usuario usuario(String login, Perfil perfil) {
        Usuario u = new Usuario();
        u.setNome(login);
        u.setLogin(login);
        u.setSenhaHash(encoder.encode(SENHA));
        u.setPerfil(perfil);
        return usuarios.saveAndFlush(u);
    }

    private String login(String login, String senha) throws Exception {
        String corpo = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(corpoLogin(login, senha)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.expiraEm").exists())
                .andReturn().getResponse().getContentAsString();
        return corpo.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private ResultActions com(String token, AbstractMockHttpServletRequestBuilder<?> req) throws Exception {
        return mvc.perform(req.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static String corpoLogin(String login, String senha) {
        return "{\"login\": \"" + login + "\", \"senha\": \"" + senha + "\"}";
    }
}
