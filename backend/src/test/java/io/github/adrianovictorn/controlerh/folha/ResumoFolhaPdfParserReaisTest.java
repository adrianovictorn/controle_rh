package io.github.adrianovictorn.controlerh.folha;

import io.github.adrianovictorn.controlerh.cnab.ArquivoRetorno;
import io.github.adrianovictorn.controlerh.cnab.DetalheRetorno;
import io.github.adrianovictorn.controlerh.cnab.RetornoBradescoCnab200Parser;
import io.github.adrianovictorn.controlerh.conciliacao.Matriculas;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Parser do resumo contra os PDFs reais de {@code docs_ref/} (fora do git). Só verifica agregados e
 * contagens. É ignorado quando a pasta não existe.
 */
class ResumoFolhaPdfParserReaisTest {

    private static final Path DOCS_REF = Path.of(System.getProperty("docs.ref.dir", "../docs_ref"));
    private static final Path EFETIVO = DOCS_REF.resolve("RESUMO CENTRO DE CUSTO EFETIVO.pdf");
    private static final Path PROFESSOR = DOCS_REF.resolve("RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf");

    private final ResumoFolhaPdfParser parser = new ResumoFolhaPdfParser();

    @Test
    void resumoEfetivo() throws IOException {
        ResumoFolha r = ler(EFETIVO);

        assertThat(r.competencia()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(r.tipoFolha()).isEqualTo("Normal");
        assertThat(r.numeroFolha()).isEqualTo(1);
        assertThat(r.regime()).isEqualTo("2 - Cargo Efetivo");
        assertThat(r.linhas()).hasSize(126);
        assertThat(r.linhas()).allSatisfy(l -> assertThat(l.regime()).isEqualTo("Cargo Efetivo"));
        assertThat(r.avisos()).isEmpty();
        assertThat(r.linhas()).allSatisfy(l -> assertThat(l.nome()).isNotBlank());
        assertThat(r.linhas()).filteredOn(l -> l.matricula().length() == 7).hasSize(5);
    }

    @Test
    void resumoProfessor() throws IOException {
        ResumoFolha r = ler(PROFESSOR);

        assertThat(r.competencia()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(r.regime()).isEqualTo("14 - Efetivo Professores");
        assertThat(r.linhas()).hasSize(91);
        assertThat(r.avisos()).isEmpty();
    }

    @Test
    void osDoisResumosFechamComORetornoServidorPorServidor() throws IOException {
        ResumoFolha efetivo = ler(EFETIVO);
        ResumoFolha professor = ler(PROFESSOR);
        ArquivoRetorno retorno;
        try (InputStream in = Files.newInputStream(DOCS_REF.resolve("FP291001 EFETIVO..txt"))) {
            retorno = new RetornoBradescoCnab200Parser().parse(in);
        }
        Map<String, DetalheRetorno> porMatricula = retorno.detalhes().stream()
                .collect(Collectors.toMap(DetalheRetorno::matriculaBanco, Function.identity()));
        List<ResumoFolha.Linha> linhas = Stream.concat(efetivo.linhas().stream(), professor.linhas().stream()).toList();

        Set<Integer> centros = new HashSet<>();
        efetivo.secoes().forEach(s -> centros.add(s.codigoCentroCusto()));
        professor.secoes().forEach(s -> centros.add(s.codigoCentroCusto()));
        assertThat(centros).hasSize(16);

        assertThat(linhas).hasSize(217);
        assertThat(efetivo.totalLiquido().add(professor.totalLiquido())).isEqualByComparingTo("661757.75");
        assertThat(linhas).allSatisfy(l -> {
            DetalheRetorno d = porMatricula.get(Matriculas.paraBanco(l.matricula()));
            assertThat(d).as("matrícula %s no retorno", l.matricula()).isNotNull();
            assertThat(l.liquido()).as("líquido da matrícula %s", l.matricula()).isEqualByComparingTo(d.valor());
        });
    }

    @Test
    void nomesLidosDoPdfSaoIguaisAosDaRemessa() throws IOException {
        // A remessa é gerada pelo mesmo sistema de folha; compara os 38 primeiros caracteres (tamanho do campo CNAB).
        Path remessa = DOCS_REF.resolve("BRADEFETIVO.txt");
        assumeTrue(Files.exists(remessa), "docs_ref ausente");
        Map<String, String> nomeRemessa = Files.readAllLines(remessa, StandardCharsets.ISO_8859_1).stream()
                .filter(l -> l.startsWith("1"))
                .collect(Collectors.toMap(l -> l.substring(120, 126), l -> l.substring(82, 120).strip()));

        List<ResumoFolha.Linha> linhas = Stream.concat(ler(EFETIVO).linhas().stream(), ler(PROFESSOR).linhas().stream())
                .filter(l -> l.nome() != null).toList();

        assertThat(linhas).hasSize(217);
        List<String> diferentes = linhas.stream().filter(l -> {
            String nome = l.nome().length() > 38 ? l.nome().substring(0, 38).strip() : l.nome();
            return !nome.equals(nomeRemessa.get(Matriculas.paraBanco(l.matricula())));
        }).map(ResumoFolha.Linha::matricula).toList();
        assertThat(diferentes).as("matrículas cujo nome no PDF difere da remessa").isEmpty();
    }

    private ResumoFolha ler(Path arquivo) throws IOException {
        assumeTrue(Files.exists(arquivo), "docs_ref ausente");
        try (InputStream in = Files.newInputStream(arquivo)) {
            return parser.parse(in);
        }
    }
}
