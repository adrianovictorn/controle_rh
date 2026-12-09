package io.github.adrianovictorn.controlerh.cnab;

import io.github.adrianovictorn.controlerh.conciliacao.ClassificadorOcorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.EntradaConciliacao;
import io.github.adrianovictorn.controlerh.conciliacao.ItemConciliacao;
import io.github.adrianovictorn.controlerh.conciliacao.MotorConciliacao;
import io.github.adrianovictorn.controlerh.conciliacao.StatusConciliacao;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Valida o parser contra os arquivos reais de {@code docs_ref/} (fora do git, por LGPD).
 * Só verifica agregados. É ignorado quando a pasta não existe.
 */
class ArquivosReaisTest {

    private static final Path DOCS_REF = Path.of(System.getProperty("docs.ref.dir", "../docs_ref"));
    private static final Path RETORNO = DOCS_REF.resolve("FP291001 EFETIVO..txt");
    private static final Path REMESSA = DOCS_REF.resolve("BRADEFETIVO.txt");

    private final RetornoBradescoCnab200Parser parser = new RetornoBradescoCnab200Parser();

    @Test
    void retornoRealFechaComOTrailer() throws IOException {
        ArquivoRetorno arquivo = lerRetorno();

        assertThat(arquivo.detalhes()).hasSize(217);
        assertThat(arquivo.valorTotal()).isEqualByComparingTo("661757.75");
        assertThat(arquivo.header().banco()).isEqualTo("237");
        assertThat(arquivo.header().codigoServico()).isEqualTo("03");
        assertThat(arquivo.header().dataCredito()).isEqualTo(LocalDate.of(2026, 10, 29));
        assertThat(arquivo.detalhes()).allSatisfy(d -> {
            assertThat(d.codigos()).containsExactly("00");
            assertThat(d.codigoLancamento()).isEqualTo("298");
            assertThat(d.matriculaBanco()).hasSize(6);
        });
        assertThat(arquivo.detalhes()).extracting(DetalheRetorno::matriculaBanco).doesNotHaveDuplicates();
        // Matrículas de 7 dígitos no cadastro (175xxxx) chegam truncadas como 75xxxx.
        assertThat(arquivo.detalhes()).filteredOn(d -> d.matriculaBanco().startsWith("75")).hasSize(5);
    }

    @Test
    void remessaRealERecusada() throws IOException {
        assumeTrue(Files.exists(REMESSA), "docs_ref ausente");
        try (InputStream in = Files.newInputStream(REMESSA)) {
            assertThatThrownBy(() -> parser.parse(in))
                    .isInstanceOf(ArquivoCnabInvalidoException.class)
                    .hasMessageContaining("REMESSA");
        }
    }

    @Test
    void conciliacaoDoRetornoRealComCadastroCompletoDaTudoPago() throws IOException {
        ArquivoRetorno arquivo = lerRetorno();
        ClassificadorOcorrencia classificador = ClassificadorOcorrencia.padraoBradesco();

        List<EntradaConciliacao.Servidor> cadastro = new ArrayList<>();
        List<EntradaConciliacao.Lancamento> folha = new ArrayList<>();
        List<EntradaConciliacao.Ocorrencia> ocorrencias = new ArrayList<>();
        long id = 1;
        for (DetalheRetorno d : arquivo.detalhes()) {
            // Simula o cadastro vindo do PDF: matrícula sem zeros e, para as truncadas, com o "1" à esquerda.
            String matricula = d.matriculaBanco().startsWith("75") ? "1" + d.matriculaBanco()
                    : d.matriculaBanco().replaceFirst("^0+", "");
            cadastro.add(new EntradaConciliacao.Servidor(id, matricula, d.nomeFavorecido(), 1L, true));
            folha.add(new EntradaConciliacao.Lancamento(id, id, 1L, d.valor()));
            ocorrencias.add(new EntradaConciliacao.Ocorrencia(id, 1, d.sequencial(), d.matriculaBanco(),
                    d.nomeFavorecido(), d.valor(), classificador.classificar(d.codigos())));
            id++;
        }

        List<ItemConciliacao> itens = new MotorConciliacao().conciliar(new EntradaConciliacao(cadastro, folha, ocorrencias));

        Map<StatusConciliacao, Long> porStatus = itens.stream()
                .collect(Collectors.groupingBy(ItemConciliacao::status, Collectors.counting()));
        assertThat(porStatus).containsExactly(Map.entry(StatusConciliacao.PAGO, 217L));
        assertThat(itens.stream().map(ItemConciliacao::valorRetorno).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("661757.75");
    }

    private ArquivoRetorno lerRetorno() throws IOException {
        assumeTrue(Files.exists(RETORNO), "docs_ref ausente");
        try (InputStream in = Files.newInputStream(RETORNO)) {
            return parser.parse(in);
        }
    }
}
