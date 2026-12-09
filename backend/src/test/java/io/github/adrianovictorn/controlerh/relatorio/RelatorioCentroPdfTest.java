package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.StatusConciliacao;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Dados fictícios. */
class RelatorioCentroPdfTest {

    /** A4 paisagem: 120 servidores ocupam 4 páginas. */
    private static final int PAGINAS = 4;

    @Test
    void listaLongaQuebraPaginasSemPerderLinhasNemCortarNomes() throws Exception {
        List<ServidorNominal> lista = new ArrayList<>();
        for (int i = 1; i <= 120; i++) {
            lista.add(new ServidorNominal(58, String.valueOf(i),
                    "FULANO DE TAL SOBRENOME EXTENSO DA SILVA NUMERO %03d".formatted(i), "01234", "%07d".formatted(i), "X",
                    new BigDecimal("12345.67"),
                    new BigDecimal("2345.67"), new BigDecimal("10000.00"), new BigDecimal("10000.00"),
                    ResultadoOcorrencia.PAGO, StatusConciliacao.PAGO));
        }
        BigDecimal total = new BigDecimal("1200000.00");
        RelatorioTotais.Linha centro = new RelatorioTotais.Linha(58, "CENTRO FICTÍCIO", 120, 120, total, 0,
                BigDecimal.ZERO, 0, BigDecimal.ZERO, 0, BigDecimal.ZERO, total);
        RelatorioTotais r = new RelatorioTotais("MUNICIPIO DE TESTE", YearMonth.of(2026, 10), Instant.now(),
                List.of(centro), null, centro,
                new RelatorioTotais.Conferencia(total, 120, total, BigDecimal.ZERO, BigDecimal.ZERO), List.of(), List.of());

        byte[] pdf = new RelatorioCentroPdf().nominal(r, centro, lista);

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            String texto = new PDFTextStripper().getText(doc);
            assertThat(doc.getPage(0).getMediaBox().getWidth()).isGreaterThan(doc.getPage(0).getMediaBox().getHeight());
            assertThat(doc.getNumberOfPages()).isEqualTo(PAGINAS);
            assertThat(lista).allSatisfy(s -> assertThat(texto).contains(s.nome(), s.conta()));
            assertThat(texto).contains("TOTAL (120)", "R$ 1.481.480,40", "R$ 281.480,40", "R$ 1.200.000,00", "Agência", "Conta",
                            "0000120-X", "Página " + PAGINAS + " de " + PAGINAS)
                    .doesNotContain("…", "PRÉVIA");
        }
    }
}
