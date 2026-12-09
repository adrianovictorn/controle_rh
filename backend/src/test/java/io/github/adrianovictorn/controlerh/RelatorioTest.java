package io.github.adrianovictorn.controlerh;

import io.github.adrianovictorn.controlerh.auditoria.Auditoria;
import io.github.adrianovictorn.controlerh.auditoria.AuditoriaRepository;
import io.github.adrianovictorn.controlerh.cnab.CnabTeste;
import io.github.adrianovictorn.controlerh.folha.ResumoPdfTeste;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Relatório de totais por centro de custo: JSON, Excel e PDF. Operador tem acesso. */
@SpringBootTest(properties = "app.relatorio.entidade=MUNICIPIO DE TESTE")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
@WithMockUser(username = "operador", roles = "OPERADOR")
class RelatorioTest {

    private static final Path DOCS_REF = Path.of(System.getProperty("docs.ref.dir", "../docs_ref"));

    @Autowired MockMvc mvc;
    @Autowired AuditoriaRepository auditoria;

    /**
     * CC 58: 11 pago (90), 21 valor divergente, 31 rejeitado (BD não cadastrado = pendente), 41 sem retorno.
     * CC 85: 51 pago (45). Sem cadastro: 999999 (50).
     */
    private void cenario() throws Exception {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "FUNDEB 30% FUNDAMENTAL I")
                .linha("11", "SERVIDOR UM", "100.00", "10.00")
                .linha("21", "SERVIDOR DOIS", "220.00", "20.00")
                .linha("31", "SERVIDOR TRES", "330.00", "30.00")
                .linha("41", "SERVIDOR QUATRO", "440.00", "40.00");
        pdf.pagina(85, "FUNDEB 70% EDUCAÇÃO ESPECIAL - TEMPO INTEGRAL COM UMA DESCRIÇÃO BEM LONGA PARA TRUNCAR")
                .linha("51", "SERVIDOR CINCO", "50.00", "5.00");
        enviar("/api/importacoes/resumo", "resumo.pdf", pdf.stream().readAllBytes());

        CnabTeste retorno = CnabTeste.retorno()
                .detalhe("000011", "SERVIDOR UM", "90.00", "00000000")
                .detalhe("000021", "SERVIDOR DOIS", "150.00", "00000000")
                .detalhe("000031", "SERVIDOR TRES", "300.00", "BD000000")
                .detalhe("000051", "SERVIDOR CINCO", "45.00", "00000000")
                .detalhe("999999", "PESSOA SEM CADASTRO", "50.00", "00000000");
        enviar("/api/importacoes/retorno", "retorno.ret", retorno.stream().readAllBytes());
    }

    @Test
    void totaisPorCentroDeCustoEmJson() throws Exception {
        cenario();

        mvc.perform(get("/api/relatorios/totais").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencia").value("2026-10"))
                .andExpect(jsonPath("$.centrosCusto.length()").value(2))
                .andExpect(jsonPath("$.centrosCusto[0].codigo").value(58))
                .andExpect(jsonPath("$.centrosCusto[0].registros").value(4))
                .andExpect(jsonPath("$.centrosCusto[0].pagos").value(1))
                .andExpect(jsonPath("$.centrosCusto[0].valorPago").value(90.00))
                .andExpect(jsonPath("$.centrosCusto[0].pendentes").value(1))
                .andExpect(jsonPath("$.centrosCusto[0].valorPendente").value(300.00))
                .andExpect(jsonPath("$.centrosCusto[0].divergentes").value(2))
                .andExpect(jsonPath("$.centrosCusto[0].valorDivergente").value(600.00)) // 200 previsto + 400 previsto
                .andExpect(jsonPath("$.centrosCusto[0].valorPrevisto").value(990.00))
                .andExpect(jsonPath("$.centrosCusto[1].codigo").value(85))
                .andExpect(jsonPath("$.centrosCusto[1].valorPago").value(45.00))
                .andExpect(jsonPath("$.semCentroCusto.divergentes").value(1))
                .andExpect(jsonPath("$.semCentroCusto.valorDivergente").value(50.00))
                .andExpect(jsonPath("$.total.registros").value(6))
                .andExpect(jsonPath("$.total.pagos").value(2))
                .andExpect(jsonPath("$.total.valorPago").value(135.00))
                .andExpect(jsonPath("$.total.valorPrevisto").value(1035.00))
                .andExpect(jsonPath("$.conferencia.valorFolha").value(1035.00))
                .andExpect(jsonPath("$.conferencia.creditados").value(4))
                .andExpect(jsonPath("$.conferencia.valorCreditado").value(335.00)) // 90 + 150 + 45 + 50
                .andExpect(jsonPath("$.conferencia.diferenca").value(-700.00))
                .andExpect(jsonPath("$.conferencia.valorForaDaConciliacao").value(0.00))
                .andExpect(jsonPath("$.divergencias.length()").value(3))
                .andExpect(jsonPath("$.divergencias[0].motivo").value("SEM_CADASTRO"))
                .andExpect(jsonPath("$.divergencias[0].valorRetorno").value(50.00))
                .andExpect(jsonPath("$.divergencias[1].motivo").value("SEM_RETORNO"))
                .andExpect(jsonPath("$.divergencias[1].valorPrevisto").value(400.00))
                .andExpect(jsonPath("$.divergencias[2].motivo").value("VALOR_DIVERGENTE"))
                .andExpect(jsonPath("$.divergencias[2].valorPrevisto").value(200.00))
                .andExpect(jsonPath("$.divergencias[2].valorRetorno").value(150.00));
    }

    @Test
    void folhaDeMatriculaAmbiguaApareceNaConferencia() throws Exception {
        ResumoPdfTeste pdf = ResumoPdfTeste.resumo();
        pdf.pagina(58, "FUNDEB").linha("888001", "SERVIDOR UM", "100.00", "10.00")
                .linha("1888001", "SERVIDOR DOIS", "100.00", "10.00");
        enviar("/api/importacoes/resumo", "resumo.pdf", pdf.stream().readAllBytes());
        enviar("/api/importacoes/retorno", "retorno.ret", CnabTeste.retorno()
                .detalhe("888001", "SERVIDOR UM", "90.00", "00000000").stream().readAllBytes());

        mvc.perform(get("/api/relatorios/totais").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.valorPrevisto").value(0))
                .andExpect(jsonPath("$.conferencia.valorFolha").value(180.00))
                .andExpect(jsonPath("$.conferencia.valorForaDaConciliacao").value(180.00))
                .andExpect(jsonPath("$.divergencias[0].motivo").value("MATRICULA_AMBIGUA"))
                .andExpect(jsonPath("$.impedimentos[1]").value("R$ 180,00 da folha fora da conciliação"));
    }

    @Test
    void competenciaFechadaGeraDocumentoDefinitivoSemConferenciaInterna() throws Exception {
        ResumoPdfTeste folha = ResumoPdfTeste.resumo();
        folha.pagina(58, "FUNDEB").linha("11", "SERVIDOR UM", "100.00", "10.00");
        enviar("/api/importacoes/resumo", "resumo.pdf", folha.stream().readAllBytes());
        enviar("/api/importacoes/retorno", "retorno.ret", CnabTeste.retorno()
                .detalhe("000011", "SERVIDOR UM", "90.00", "00000000").stream().readAllBytes());

        mvc.perform(get("/api/relatorios/totais").param("competencia", "2026-10"))
                .andExpect(jsonPath("$.impedimentos.length()").value(0));
        MockHttpServletResponse pdf = mvc.perform(get("/api/relatorios/totais/pdf").param("competencia", "2026-10"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"totais-centro-custo-2026-10.pdf\"")).andReturn().getResponse();
        try (PDDocument doc = Loader.loadPDF(pdf.getContentAsByteArray())) {
            assertThat(new PDFTextStripper().getText(doc)).contains("MUNICIPIO DE TESTE", "FUNDEB", "R$ 90,00")
                    .doesNotContain("PRÉVIA", "Conferência");
        }
        byte[] xlsx = mvc.perform(get("/api/relatorios/totais/xlsx").param("competencia", "2026-10"))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(1);
            assertThat(String.join(" ", textos(wb.getSheetAt(0)))).doesNotContain("PRÉVIA");
        }
    }

    /** Estado em que o resumo dos professores ainda não foi importado. */
    @Test
    void faltandoUmResumoRealAConferenciaMostraADiferenca() throws Exception {
        assumeTrue(Files.isDirectory(DOCS_REF), "docs_ref ausente");
        String efetivo = "RESUMO CENTRO DE CUSTO EFETIVO.pdf";
        enviar("/api/importacoes/resumo", efetivo, Files.readAllBytes(DOCS_REF.resolve(efetivo)));
        enviar("/api/importacoes/retorno", "retorno", Files.readAllBytes(DOCS_REF.resolve("FP291001 EFETIVO..txt")));

        mvc.perform(get("/api/relatorios/totais").param("competencia", "2026-10"))
                .andExpect(jsonPath("$.total.pagos").value(126))
                .andExpect(jsonPath("$.conferencia.creditados").value(217))
                .andExpect(jsonPath("$.conferencia.valorCreditado").value(661757.75))
                .andExpect(jsonPath("$.divergencias.length()").value(1))
                .andExpect(jsonPath("$.divergencias[0].motivo").value("SEM_CADASTRO"))
                .andExpect(jsonPath("$.divergencias[0].quantidade").value(91));
    }

    @Test
    void excelTemOsMesmosTotaisENenhumNomeDeServidor() throws Exception {
        cenario();

        MockHttpServletResponse resp = mvc.perform(get("/api/relatorios/totais/xlsx").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"PREVIA-totais-centro-custo-2026-10.xlsx\""))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(resp.getContentAsByteArray()))) {
            Sheet aba = wb.getSheetAt(0);
            List<String> textos = textos(aba);
            assertThat(textos).contains("MUNICIPIO DE TESTE").anyMatch(t -> t.contains("competência 10/2026"))
                    .contains("PRÉVIA — NÃO ENVIAR AO TCM: 1 pendente(s); 3 divergente(s).");
            Row cc58 = linhaComCodigo(aba, 58);
            assertThat(cc58.getCell(1).getStringCellValue()).isEqualTo("FUNDEB 30% FUNDAMENTAL I");
            assertThat(cc58.getCell(3).getNumericCellValue()).isEqualTo(1);
            assertThat(cc58.getCell(4).getNumericCellValue()).isEqualTo(90.00);
            Row total = aba.getRow(aba.getLastRowNum());
            assertThat(total.getCell(1).getStringCellValue()).isEqualTo("TOTAL");
            assertThat(total.getCell(4).getNumericCellValue()).isEqualTo(135.00);
            assertThat(total.getCell(11).getNumericCellValue()).isEqualTo(1035.00);
            Sheet conferencia = wb.getSheet("Conferência");
            assertThat(conferencia.getRow(3).getCell(2).getNumericCellValue()).isEqualTo(335.00);
            assertThat(conferencia.getRow(4).getCell(2).getNumericCellValue()).isEqualTo(-700.00);
            assertThat(String.join(" ", textos(conferencia))).contains("Valor diferente do líquido")
                    .doesNotContain("SERVIDOR UM").doesNotContain("PESSOA SEM CADASTRO");
            assertThat(String.join(" ", textos)).doesNotContain("SERVIDOR UM").doesNotContain("PESSOA SEM CADASTRO");
        }
        assertThat(auditoria.findByAcaoOrderByIdAsc("RELATORIO_EXPORTADO")).last()
                .satisfies(a -> assertThat(a.getDetalhe()).contains("XLSX").contains("2026-10"))
                .extracting(Auditoria::getLogin).isEqualTo("operador");
    }

    @Test
    void pdfTemOsTotaisFormatadosETruncaDescricaoLonga() throws Exception {
        cenario();

        MockHttpServletResponse resp = mvc.perform(get("/api/relatorios/totais/pdf").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse();

        try (PDDocument doc = Loader.loadPDF(resp.getContentAsByteArray())) {
            String texto = new PDFTextStripper().getText(doc);
            assertThat(texto).contains("competência 10/2026")
                    .contains("FUNDEB 30% FUNDAMENTAL I")
                    .contains("R$ 135,00")      // total pago
                    .contains("R$ 1.035,00")    // total previsto
                    .contains("Créditos sem servidor cadastrado")
                    .contains("…")              // descrição longa truncada
                    .contains("Conferência folha × banco")
                    .contains("MUNICIPIO DE TESTE")
                    .contains("PRÉVIA — NÃO ENVIAR AO TCM: 1 pendente(s); 3 divergente(s).")
                    .contains("R$ 335,00")      // creditado pelo banco
                    .contains("R$ -700,00")     // diferença
                    .contains("Sem crédito no retorno")
                    .contains("Página 1 de 1")
                    .doesNotContain("SERVIDOR UM")
                    .doesNotContain("PESSOA SEM CADASTRO");
        }
    }

    @Test
    void individualGeraUmPdfPorCentroSemNomes() throws Exception {
        cenario();

        MockHttpServletResponse resp = mvc.perform(get("/api/relatorios/centros").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/zip"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"PREVIA-centros-custo-2026-10.zip\""))
                .andReturn().getResponse();

        Map<String, String> pdfs = abrirZip(resp.getContentAsByteArray());
        assertThat(pdfs).containsOnlyKeys("PREVIA-centro-custo-058-2026-10.pdf", "PREVIA-centro-custo-085-2026-10.pdf");
        assertThat(pdfs.get("PREVIA-centro-custo-058-2026-10.pdf")).contains("MUNICIPIO DE TESTE", "PRÉVIA",
                "Centro de custo 58", "R$ 90,00", "R$ 990,00").doesNotContain("SERVIDOR UM", "85 —");
        assertThat(pdfs.values()).noneMatch(t -> t.contains("SERVIDOR"));

        mvc.perform(get("/api/relatorios/centros").param("competencia", "2026-10").param("centro", "85"))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE));
        mvc.perform(get("/api/relatorios/centros").param("competencia", "2026-10").param("centro", "999"))
                .andExpect(status().isNotFound());
        assertThat(auditoria.findByAcaoOrderByIdAsc("RELATORIO_EXPORTADO")).last()
                .satisfies(a -> assertThat(a.getDetalhe()).contains("85"));
    }

    @Test
    void operadorNaoBaixaRelacaoNominal() throws Exception {
        cenario();
        mvc.perform(get("/api/relatorios/nominal").param("competencia", "2026-10")).andExpect(status().isForbidden());
        mvc.perform(get("/api/relatorios/nominal/").param("competencia", "2026-10")).andExpect(status().isForbidden());
        mvc.perform(get("/api/relatorios/nominal/xlsx").param("competencia", "2026-10")).andExpect(status().isForbidden());
        assertThat(auditoria.findByAcaoOrderByIdAsc("RELATORIO_NOMINAL_EXPORTADO")).isEmpty();
    }

    @Test
    @WithMockUser(username = "chefe", roles = "ADMIN")
    void relacaoNominalSeparaOsServidoresPorCentroEAuditaSemNomes() throws Exception {
        cenario();

        MockHttpServletResponse resp = mvc.perform(get("/api/relatorios/nominal").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse();

        Map<String, String> pdfs = abrirZip(resp.getContentAsByteArray());
        String cc58 = pdfs.get("PREVIA-relacao-nominal-058-2026-10.pdf");
        assertThat(cc58).contains("SERVIDOR UM", "SERVIDOR DOIS", "SERVIDOR TRES", "SERVIDOR QUATRO", "TOTAL (4)")
                .contains("R$ 1.090,00", "R$ 100,00", "R$ 990,00")
                .contains("R$ 240,00") // creditado: 90 + 150; o BD pendente não conta
                .contains("Contém dados pessoais").doesNotContain("SERVIDOR CINCO", "PESSOA SEM CADASTRO")
                .contains("01234", "0001234-5");
        assertThat(pdfs.get("PREVIA-relacao-nominal-085-2026-10.pdf")).contains("SERVIDOR CINCO")
                .doesNotContain("SERVIDOR UM");

        assertThat(auditoria.findByAcaoOrderByIdAsc("RELATORIO_NOMINAL_EXPORTADO")).singleElement().satisfies(a -> {
            assertThat(a.getLogin()).isEqualTo("chefe");
            assertThat(a.getDetalhe()).contains("2026-10", "servidores").doesNotContain("SERVIDOR UM");
        });
    }

    @Test
    @WithMockUser(username = "chefe", roles = "ADMIN")
    void relacaoNominalRealTemTodosOsServidoresEFechaOTotal() throws Exception {
        assumeTrue(Files.isDirectory(DOCS_REF), "docs_ref ausente");
        for (String arquivo : List.of("RESUMO CENTRO DE CUSTO EFETIVO.pdf", "RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf")) {
            enviar("/api/importacoes/resumo", arquivo, Files.readAllBytes(DOCS_REF.resolve(arquivo)));
        }
        enviar("/api/importacoes/retorno", "retorno", Files.readAllBytes(DOCS_REF.resolve("FP291001 EFETIVO..txt")));

        Map<String, String> pdfs = abrirZip(mvc.perform(get("/api/relatorios/nominal").param("competencia", "2026-10"))
                .andReturn().getResponse().getContentAsByteArray());
        assertThat(pdfs).hasSize(16).allSatisfy((nome, t) -> assertThat(nome).doesNotContain("PREVIA"));
        int servidores = 0;
        BigDecimal creditado = BigDecimal.ZERO;
        for (String t : pdfs.values()) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("TOTAL \\((\\d+)\\)\\s+R\\$ \\S+\\s+R\\$ \\S+\\s+R\\$ (\\S+)\\s+R\\$ (\\S+)").matcher(t);
            assertThat(m.find()).isTrue();
            assertThat(t).doesNotContain("…"); // nenhum nome nem descrição cortado
            assertThat(m.group(3)).isEqualTo(m.group(2));
            servidores += Integer.parseInt(m.group(1));
            creditado = creditado.add(new BigDecimal(m.group(3).replace(".", "").replace(',', '.')));
        }
        assertThat(servidores).isEqualTo(217);
        assertThat(creditado).isEqualByComparingTo("661757.75");
    }

    @Test
    @WithMockUser(username = "chefe", roles = "ADMIN")
    void relacaoNominalEmExcelTemAgenciaEContaComoTextoEAudita() throws Exception {
        cenario();

        MockHttpServletResponse resp = mvc.perform(get("/api/relatorios/nominal/xlsx").param("competencia", "2026-10"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString("PREVIA-relacao-nominal-2026-10.xlsx")))
                .andReturn().getResponse();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(resp.getContentAsByteArray()))) {
            Sheet aba = wb.getSheet("Relação nominal");
            DataFormatter f = new DataFormatter();
            List<List<String>> linhas = new ArrayList<>();
            for (Row row : aba) {
                List<String> celulas = new ArrayList<>();
                row.forEach(c -> celulas.add(f.formatCellValue(c)));
                linhas.add(celulas);
            }
            assertThat(linhas.stream().filter(l -> l.contains("SERVIDOR UM")).findFirst().orElseThrow())
                    .contains("58", "11", "01234", "0001234-5", "Pago");
            // Sem crédito no retorno: sem conta.
            assertThat(linhas.stream().filter(l -> l.contains("SERVIDOR QUATRO")).findFirst().orElseThrow())
                    .contains("Divergente").doesNotContain("0001234-5");
            assertThat(linhas).anyMatch(l -> l.contains("SERVIDOR CINCO")).anyMatch(l -> l.contains("TOTAL (5)"));
        }
        assertThat(auditoria.findByAcaoOrderByIdAsc("RELATORIO_NOMINAL_EXPORTADO")).singleElement()
                .satisfies(a -> assertThat(a.getDetalhe()).contains("XLSX", "servidores").doesNotContain("SERVIDOR UM"));
    }

    private static Map<String, String> abrirZip(byte[] conteudo) throws Exception {
        Map<String, String> textos = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(conteudo))) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                try (PDDocument doc = Loader.loadPDF(zip.readAllBytes())) {
                    textos.put(e.getName(), new PDFTextStripper().getText(doc));
                }
            }
        }
        return textos;
    }

    @Test
    void competenciaSemConciliacaoRetorna404() throws Exception {
        mvc.perform(get("/api/relatorios/totais").param("competencia", "1999-01")).andExpect(status().isNotFound());
        mvc.perform(get("/api/relatorios/totais/pdf").param("competencia", "1999-01")).andExpect(status().isNotFound());
    }

    @Test
    void totaisDosArquivosReais() throws Exception {
        assumeTrue(Files.isDirectory(DOCS_REF), "docs_ref ausente");
        for (String arquivo : List.of("RESUMO CENTRO DE CUSTO EFETIVO.pdf", "RESUMO CENTRO DE CUSTO EFETIVO PROFESSOR.pdf")) {
            enviar("/api/importacoes/resumo", arquivo, Files.readAllBytes(DOCS_REF.resolve(arquivo)));
        }
        enviar("/api/importacoes/retorno", "retorno", Files.readAllBytes(DOCS_REF.resolve("FP291001 EFETIVO..txt")));

        mvc.perform(get("/api/relatorios/totais").param("competencia", "2026-10"))
                .andExpect(jsonPath("$.centrosCusto.length()").value(16))
                .andExpect(jsonPath("$.semCentroCusto").doesNotExist())
                .andExpect(jsonPath("$.total.registros").value(217))
                .andExpect(jsonPath("$.total.pagos").value(217))
                .andExpect(jsonPath("$.total.valorPago").value(661757.75))
                .andExpect(jsonPath("$.total.valorPrevisto").value(661757.75))
                .andExpect(jsonPath("$.total.rejeitados").value(0));

        byte[] pdf = mvc.perform(get("/api/relatorios/totais/pdf").param("competencia", "2026-10"))
                .andReturn().getResponse().getContentAsByteArray();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("R$ 661.757,75");
        }
    }

    private void enviar(String url, String nome, byte[] conteudo) throws Exception {
        mvc.perform(multipart(url).file(new MockMultipartFile("arquivo", nome, "application/octet-stream", conteudo)))
                .andExpect(status().isCreated());
    }

    private static Row linhaComCodigo(Sheet aba, int codigo) {
        for (Row r : aba) {
            if (r.getCell(0) != null && r.getCell(0).getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                    && r.getCell(0).getNumericCellValue() == codigo) {
                return r;
            }
        }
        throw new AssertionError("linha do centro de custo " + codigo + " não encontrada");
    }

    private static List<String> textos(Sheet aba) {
        DataFormatter f = new DataFormatter();
        List<String> textos = new ArrayList<>();
        aba.forEach(r -> r.forEach(c -> textos.add(f.formatCellValue(c))));
        return textos;
    }
}
