package io.github.adrianovictorn.controlerh;

import io.github.adrianovictorn.controlerh.auditoria.Auditoria;
import io.github.adrianovictorn.controlerh.auditoria.AuditoriaRepository;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCustoRepository;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItem;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItemRepository;
import io.github.adrianovictorn.controlerh.conciliacao.MotivoDivergencia;
import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.StatusConciliacao;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolha;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository;
import io.github.adrianovictorn.controlerh.importacao.Importacao;
import io.github.adrianovictorn.controlerh.importacao.ImportacaoRepository;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetorno;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetornoRepository;
import io.github.adrianovictorn.controlerh.importacao.StatusImportacao;
import io.github.adrianovictorn.controlerh.importacao.TipoImportacao;
import io.github.adrianovictorn.controlerh.ocorrencia.CodigoOcorrenciaRepository;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.servidor.ServidorRepository;
import io.github.adrianovictorn.controlerh.usuario.Perfil;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import io.github.adrianovictorn.controlerh.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Migrations Flyway + mapeamento JPA ({@code ddl-auto=validate}) contra PostgreSQL real, com dados fictícios.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class PersistenciaTest {

    private static final LocalDate OUTUBRO = LocalDate.of(2026, 10, 1);

    @Autowired EntityManager em;
    @Autowired UsuarioRepository usuarios;
    @Autowired CentroCustoRepository centros;
    @Autowired ServidorRepository servidores;
    @Autowired ImportacaoRepository importacoes;
    @Autowired OcorrenciaRetornoRepository ocorrencias;
    @Autowired LancamentoFolhaRepository lancamentos;
    @Autowired CodigoOcorrenciaRepository codigos;
    @Autowired ConciliacaoItemRepository conciliacao;
    @Autowired AuditoriaRepository auditoria;

    @Test
    void seedDeCodigosDeOcorrenciaClassificaZeroComoPago() {
        assertThat(codigos.classificador("237").classificar(List.of("00"))).isEqualTo(ResultadoOcorrencia.PAGO);
        assertThat(codigos.classificador("237").classificar(List.of("XX"))).isEqualTo(ResultadoOcorrencia.PENDENTE);
    }

    @Test
    void matriculaBancoEGeradaPeloBancoETruncaSeteDigitos() {
        CentroCusto cc = centros.save(new CentroCusto(58, "FUNDEB 30% FUNDAMENTAL I"));
        Servidor curta = servidores.saveAndFlush(new Servidor("009311", "SERVIDOR A", cc));
        Servidor longa = servidores.saveAndFlush(new Servidor("1888001", "SERVIDOR B", cc));
        Servidor colide = servidores.saveAndFlush(new Servidor("888001", "SERVIDOR C", cc));

        assertThat(curta.getMatricula()).isEqualTo("9311");
        assertThat(curta.getMatriculaBanco()).isEqualTo("009311");
        assertThat(longa.getMatriculaBanco()).isEqualTo("888001");
        assertThat(servidores.findByMatriculaBanco("888001"))
                .extracting(Servidor::getId).containsExactlyInAnyOrder(longa.getId(), colide.getId());
    }

    @Test
    void cpfOpcionalENormalizado() {
        CentroCusto cc = centros.save(new CentroCusto(1, "CC"));
        Servidor s = new Servidor("11", "SERVIDOR", cc);
        s.setCpf("123.456.789-01");
        servidores.saveAndFlush(s);
        servidores.saveAndFlush(new Servidor("21", "SEM CPF", cc));

        assertThat(s.getCpf()).isEqualTo("12345678901");
        assertThat(s.toString()).doesNotContain("12345678901");
    }

    @Test
    void mesmoArquivoSoPodeSerConcluidoUmaVez() {
        importacoes.saveAndFlush(importacao(StatusImportacao.REJEITADA, "a".repeat(64)));
        importacoes.saveAndFlush(importacao(StatusImportacao.REJEITADA, "a".repeat(64)));
        importacoes.saveAndFlush(importacao(StatusImportacao.CONCLUIDA, "a".repeat(64)));

        assertThat(importacoes.existsByHashSha256AndStatus("a".repeat(64), StatusImportacao.CONCLUIDA)).isTrue();
        assertThatThrownBy(() -> importacoes.saveAndFlush(importacao(StatusImportacao.CONCLUIDA, "a".repeat(64))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void divergenteExigeMotivo() {
        ConciliacaoItem item = new ConciliacaoItem();
        item.setCompetencia(OUTUBRO);
        item.setMatriculaBanco("000011");
        item.setStatus(StatusConciliacao.DIVERGENTE);

        assertThatThrownBy(() -> conciliacao.saveAndFlush(item)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void liquidoDaFolhaPrecisaFecharComProventoMenosDesconto() {
        Cenario c = cenario();
        LancamentoFolha errado = lancamento(c, "100.00", "10.00", "80.00");

        assertThatThrownBy(() -> lancamentos.saveAndFlush(errado)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void fluxoCompletoDeGravacaoEConsulta() {
        Cenario c = cenario();
        LancamentoFolha lanc = lancamentos.save(lancamento(c, "1783.10", "649.87", "1133.23"));

        OcorrenciaRetorno oc = new OcorrenciaRetorno();
        oc.setImportacao(c.retorno);
        oc.setSequencial(2);
        oc.setMatriculaBanco("177701");
        oc.setServidor(c.servidor);
        oc.setNomeFavorecido("SERVIDOR FICTICIO");
        oc.setAgencia("01234");
        oc.setRazaoConta("07050");
        oc.setConta("0001234");
        oc.setDigitoConta("5");
        oc.setValor(new BigDecimal("1133.23"));
        oc.setCodigoLancamento("298");
        oc.setCodigosOcorrencia("00000000");
        oc.setResultado(ResultadoOcorrencia.PAGO);
        ocorrencias.save(oc);

        ConciliacaoItem item = new ConciliacaoItem();
        item.setCompetencia(OUTUBRO);
        item.setMatriculaBanco("177701");
        item.setServidor(c.servidor);
        item.setCentroCusto(c.centroCusto);
        item.setLancamentoFolha(lanc);
        item.setOcorrenciaRetorno(oc);
        item.setStatus(StatusConciliacao.PAGO);
        item.setValorPrevisto(lanc.getLiquido());
        item.setValorRetorno(oc.getValor());
        conciliacao.save(item);

        ConciliacaoItem semCadastro = new ConciliacaoItem();
        semCadastro.setCompetencia(OUTUBRO);
        semCadastro.setMatriculaBanco("999999");
        semCadastro.setStatus(StatusConciliacao.DIVERGENTE);
        semCadastro.setMotivo(MotivoDivergencia.SEM_CADASTRO);
        semCadastro.setValorRetorno(new BigDecimal("10.00"));
        conciliacao.save(semCadastro);

        Auditoria a = new Auditoria();
        a.setLogin("admin");
        a.setAcao("IMPORTACAO_RETORNO");
        a.setEntidade("importacao");
        a.setEntidadeId(String.valueOf(c.retorno.getId()));
        a.setDetalhe("{\"registros\": 1}");
        auditoria.save(a);

        em.flush();
        em.clear();

        assertThat(ocorrencias.findDaCompetencia(OUTUBRO)).singleElement()
                .satisfies(o -> assertThat(o.toString()).contains("****2345").doesNotContain("0001234"));
        assertThat(lancamentos.findDaCompetencia(OUTUBRO)).hasSize(1);
        assertThat(conciliacao.filtrar(OUTUBRO, null, null)).hasSize(2);
        assertThat(conciliacao.filtrar(OUTUBRO, c.centroCusto.getId(), null)).hasSize(1);
        assertThat(conciliacao.filtrar(OUTUBRO, null, StatusConciliacao.DIVERGENTE))
                .singleElement().extracting(ConciliacaoItem::getMotivo).isEqualTo(MotivoDivergencia.SEM_CADASTRO);
        assertThat(conciliacao.filtrar(OUTUBRO.plusMonths(1), null, null)).isEmpty();

        assertThat(conciliacao.apagarDaCompetencia(OUTUBRO)).isEqualTo(2);
        assertThat(auditoria.count()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- dados fictícios

    private record Cenario(CentroCusto centroCusto, Servidor servidor, Importacao resumo, Importacao retorno) {
    }

    private Cenario cenario() {
        Usuario u = new Usuario();
        u.setNome("Operador");
        u.setLogin("operador");
        u.setSenhaHash("$2a$10$hashficticio");
        u.setPerfil(Perfil.OPERADOR);
        usuarios.save(u);

        CentroCusto cc = centros.save(new CentroCusto(58, "FUNDEB 30% FUNDAMENTAL I"));
        Servidor s = servidores.save(new Servidor("177701", "SERVIDOR FICTICIO", cc));

        Importacao resumo = importacao(StatusImportacao.CONCLUIDA, "b".repeat(64));
        resumo.setTipo(TipoImportacao.RESUMO_FOLHA);
        resumo.setUsuario(u);
        importacoes.save(resumo);

        Importacao retorno = importacao(StatusImportacao.CONCLUIDA, "c".repeat(64));
        retorno.setUsuario(u);
        retorno.setBanco("237");
        retorno.setDataCredito(LocalDate.of(2026, 10, 29));
        importacoes.save(retorno);
        return new Cenario(cc, s, resumo, retorno);
    }

    private LancamentoFolha lancamento(Cenario c, String provento, String desconto, String liquido) {
        LancamentoFolha l = new LancamentoFolha();
        l.setImportacao(c.resumo);
        l.setCompetencia(LocalDate.of(2026, 10, 15));
        l.setTipoFolha("Normal");
        l.setServidor(c.servidor);
        l.setCentroCusto(c.centroCusto);
        l.setRegime("Cargo Efetivo");
        l.setProvento(new BigDecimal(provento));
        l.setDesconto(new BigDecimal(desconto));
        l.setLiquido(new BigDecimal(liquido));
        return l;
    }

    private static Importacao importacao(StatusImportacao status, String hash) {
        Importacao i = new Importacao();
        i.setTipo(TipoImportacao.RETORNO_BANCARIO);
        i.setStatus(status);
        i.setNomeArquivo("arquivo.txt");
        i.setHashSha256(hash);
        i.setCompetencia(OUTUBRO);
        return i;
    }
}
