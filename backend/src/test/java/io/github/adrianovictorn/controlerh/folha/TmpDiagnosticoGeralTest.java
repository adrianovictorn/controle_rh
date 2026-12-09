package io.github.adrianovictorn.controlerh.folha;

import io.github.adrianovictorn.controlerh.TestcontainersConfiguration;
import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItemRepository;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.importacao.ImportacaoRetornoService;
import io.github.adrianovictorn.controlerh.importacao.RegistroImportacaoRejeitada;
import io.github.adrianovictorn.controlerh.servidor.DesligamentoService;
import io.github.adrianovictorn.controlerh.usuario.UsuarioLogado;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** TEMPORÁRIO: diagnóstico da folha geral + retornos. Apagar após a análise. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, ImportacaoResumoService.class, ImportacaoRetornoService.class,
        ConciliacaoService.class, DesligamentoService.class,
        RegistroImportacaoRejeitada.class, AuditoriaService.class, UsuarioLogado.class})
class TmpDiagnosticoGeralTest {

    private static final Path D = Path.of("../docs_ref");
    private static final String[] RETORNOS = {"FP291000 AGENTE POLITICO.txt", "FP291001 EFETIVO..txt",
            "FP101100 CARGO BRADESCO.txt", "FP101101 CONTRATO BRADESCO.txt", "FP101102 CONSELHO TUTELAR.txt"};

    @Autowired ImportacaoResumoService resumo;
    @Autowired ImportacaoRetornoService retorno;
    @Autowired ConciliacaoItemRepository itens;

    @Test
    void retornoAntesDaFolha() throws Exception {
        try {
            retorno.importar("x", Files.readAllBytes(D.resolve(RETORNOS[2])), null, null);
            System.out.println("DIAG retorno sem folha: ACEITO");
        } catch (Exception e) {
            System.out.println("DIAG retorno sem folha: RECUSADO -> " + e.getMessage());
        }
    }

    @Test
    void resumosPorRegimeDepoisGeral() throws Exception {
        resumo.importar("e", Files.readAllBytes(D.resolve("RESUMO CENTRO DE CUSTO EFETIVO.pdf")), null);
        resumo.importar("p", Files.readAllBytes(D.resolve("RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf")), null);
        var r = resumo.importar("g", Files.readAllBytes(D.resolve("SERVIDORES GERAL OUTUBRO.pdf")), null);
        System.out.println("DIAG geral apos resumos: lanc=" + r.lancamentos() + " substituidos=" + r.lancamentosSubstituidos()
                + " novos=" + r.servidoresNovos() + " atualizados=" + r.servidoresAtualizados()
                + " transferencias=" + r.transferencias().size() + " totais=" + r.conciliacao());
    }

    @Test
    void geralDepoisRetornos() throws Exception {
        long t = System.currentTimeMillis();
        var r = resumo.importar("g", Files.readAllBytes(D.resolve("SERVIDORES GERAL OUTUBRO.pdf")), null);
        System.out.println("DIAG geral: ms=" + (System.currentTimeMillis() - t) + " lanc=" + r.lancamentos()
                + " centros=" + r.centrosCusto() + " regime=" + r.regime() + " avisos=" + r.avisos().size()
                + " totais=" + r.conciliacao());
        for (String nome : RETORNOS) {
            t = System.currentTimeMillis();
            var rr = retorno.importar(nome, Files.readAllBytes(D.resolve(nome)), null, null);
            System.out.println("DIAG " + nome + ": ms=" + (System.currentTimeMillis() - t) + " comp=" + rr.competencia()
                    + " criterio=" + rr.criterioCompetencia() + " totais=" + rr.conciliacao());
            System.out.println("DIAG    status/motivo=" + itens.findAll().stream().collect(Collectors.groupingBy(
                    i -> i.getStatus() + "/" + i.getMotivo(), TreeMap::new, Collectors.counting())));
        }
    }
}
