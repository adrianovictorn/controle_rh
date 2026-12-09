package io.github.adrianovictorn.controlerh.relatorio;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Planilha .xlsx com os totais por centro de custo. Gerada em memória; nenhum arquivo é gravado em disco. */
@Component
public class RelatorioExcel {

    static final String[] CABECALHO = {"Código", "Centro de custo", "Registros", "Pagos", "Valor pago",
            "Rejeitados", "Valor rejeitado", "Pendentes", "Valor pendente", "Divergentes", "Valor divergente",
            "Valor previsto (folha)"};
    private static final int[] LARGURAS = {9, 48, 11, 9, 16, 11, 16, 11, 16, 12, 17, 20};

    public byte[] gerar(RelatorioTotais r) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(wb);
            Sheet aba = wb.createSheet("Totais por centro de custo");
            for (int i = 0; i < LARGURAS.length; i++) {
                aba.setColumnWidth(i, LARGURAS[i] * 256);
            }

            int n = 0;
            if (r.entidade() != null) {
                celula(aba.createRow(n++), 0, r.entidade(), e.titulo);
            }
            Row titulo = aba.createRow(n++);
            celula(titulo, 0, "Totais pagos e rejeitados por centro de custo — competência "
                    + Formatos.competencia(r.competencia()), e.titulo);
            aba.addMergedRegion(new CellRangeAddress(titulo.getRowNum(), titulo.getRowNum(), 0, CABECALHO.length - 1));
            celula(aba.createRow(n++), 0, "Gerado em " + Formatos.dataHora(r.geradoEm()), e.texto);
            if (r.ehPrevia()) {
                celula(aba.createRow(n), 0, r.avisoPrevia(), e.titulo);
            }
            n++;

            int linhaCabecalho = n;
            Row cab = aba.createRow(n++);
            for (int i = 0; i < CABECALHO.length; i++) {
                celula(cab, i, CABECALHO[i], e.cabecalho);
            }
            List<RelatorioTotais.Linha> linhas = new ArrayList<>(r.centrosCusto());
            if (r.semCentroCusto() != null) {
                linhas.add(r.semCentroCusto());
            }
            for (RelatorioTotais.Linha l : linhas) {
                escreverLinha(aba.createRow(n++), l, e.texto, e.inteiro, e.moeda);
            }
            escreverLinha(aba.createRow(n), r.total(), e.textoTotal, e.inteiroTotal, e.moedaTotal);

            aba.createFreezePane(2, linhaCabecalho + 1);
            aba.setAutoFilter(new CellRangeAddress(linhaCabecalho, n - 1, 0, CABECALHO.length - 1));
            if (r.ehPrevia()) {
                conferencia(wb.createSheet("Conferência"), r, e);
            }
            wb.write(saida);
            return saida.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("falha ao gerar planilha", ex);
        }
    }

    static final String[] CABECALHO_NOMINAL = {"Código", "Centro de custo", "Matrícula", "Nome", "Agência", "Conta",
            "Provento", "Desconto", "Líquido", "Creditado", "Situação"};
    private static final int[] LARGURAS_NOMINAL = {9, 40, 11, 44, 10, 13, 15, 15, 15, 15, 12};

    /**
     * Relação nominal com a conta de crédito de cada servidor, centro a centro. Dados pessoais: a rota que a usa
     * é restrita ao ADMIN. Agência e conta saem como texto, para manter os zeros à esquerda.
     */
    public byte[] nominal(RelatorioTotais r, List<RelatorioTotais.Linha> centros,
                          Map<Integer, List<ServidorNominal>> porCentro) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(wb);
            Sheet aba = wb.createSheet("Relação nominal");
            for (int i = 0; i < LARGURAS_NOMINAL.length; i++) {
                aba.setColumnWidth(i, LARGURAS_NOMINAL[i] * 256);
            }

            int n = 0;
            if (r.entidade() != null) {
                celula(aba.createRow(n++), 0, r.entidade(), e.titulo);
            }
            celula(aba.createRow(n++), 0, "Relação nominal de pagamento — competência "
                    + Formatos.competencia(r.competencia()), e.titulo);
            celula(aba.createRow(n++), 0, "Gerado em " + Formatos.dataHora(r.geradoEm())
                    + ". Contém dados pessoais: uso restrito à prestação de contas (Lei 13.709/2018).", e.texto);
            if (r.ehPrevia()) {
                celula(aba.createRow(n), 0, r.avisoPrevia(), e.titulo);
            }
            n++;

            int linhaCabecalho = n;
            Row cab = aba.createRow(n++);
            for (int i = 0; i < CABECALHO_NOMINAL.length; i++) {
                celula(cab, i, CABECALHO_NOMINAL[i], e.cabecalho);
            }
            List<ServidorNominal> todos = new ArrayList<>();
            for (RelatorioTotais.Linha centro : centros) {
                for (ServidorNominal s : porCentro.getOrDefault(centro.codigo(), List.of())) {
                    Row row = aba.createRow(n++);
                    numero(row, 0, centro.codigo(), e.inteiro);
                    celula(row, 1, centro.descricao(), e.texto);
                    celula(row, 2, s.matricula(), e.texto);
                    celula(row, 3, s.nome(), e.texto);
                    celula(row, 4, s.agencia() == null ? "" : s.agencia(), e.texto);
                    celula(row, 5, s.conta() == null ? "" : s.conta(), e.texto);
                    valorOuVazio(row, 6, s.provento(), e.moeda);
                    valorOuVazio(row, 7, s.desconto(), e.moeda);
                    valorOuVazio(row, 8, s.liquido(), e.moeda);
                    valor(row, 9, s.creditado(), e.moeda);
                    celula(row, 10, Formatos.situacao(s.status()), e.texto);
                    todos.add(s);
                }
            }
            if (todos.isEmpty()) {
                celula(aba.createRow(n), 0, "Nenhum servidor", e.texto);
            } else {
                aba.setAutoFilter(new CellRangeAddress(linhaCabecalho, n - 1, 0, CABECALHO_NOMINAL.length - 1));
            }
            Row total = aba.createRow(todos.isEmpty() ? n + 1 : n);
            for (int i = 0; i < CABECALHO_NOMINAL.length; i++) {
                celula(total, i, "", e.textoTotal);
            }
            celula(total, 3, "TOTAL (" + Formatos.inteiro(todos.size()) + ")", e.textoTotal);
            valor(total, 6, somar(todos, ServidorNominal::provento), e.moedaTotal);
            valor(total, 7, somar(todos, ServidorNominal::desconto), e.moedaTotal);
            valor(total, 8, somar(todos, ServidorNominal::liquido), e.moedaTotal);
            valor(total, 9, somar(todos, ServidorNominal::creditado), e.moedaTotal);

            aba.createFreezePane(4, linhaCabecalho + 1);
            wb.write(saida);
            return saida.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("falha ao gerar planilha", ex);
        }
    }

    private static BigDecimal somar(List<ServidorNominal> lista,
                                    Function<ServidorNominal, BigDecimal> campo) {
        return lista.stream().map(campo).filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Sem folha importada não há provento nem desconto: célula vazia, para não parecer zero. */
    private static void valorOuVazio(Row row, int col, BigDecimal valor, CellStyle estilo) {
        if (valor == null) {
            row.createCell(col).setCellStyle(estilo);
        } else {
            valor(row, col, valor, estilo);
        }
    }

    private static void conferencia(Sheet aba, RelatorioTotais r, Estilos e) {
        int[] larguras = {46, 12, 20, 20};
        for (int i = 0; i < larguras.length; i++) {
            aba.setColumnWidth(i, larguras[i] * 256);
        }
        RelatorioTotais.Conferencia c = r.conferencia();
        celula(aba.createRow(0), 0, "Conferência folha × banco — competência " + Formatos.competencia(r.competencia()), e.titulo);
        linhaConferencia(aba.createRow(2), "Total da folha (resumos importados)", null, c.valorFolha(), e);
        linhaConferencia(aba.createRow(3), "Creditado pelo banco", c.creditados(), c.valorCreditado(), e);
        linhaConferencia(aba.createRow(4), "Diferença (creditado - folha)", null, c.diferenca(), e);
        linhaConferencia(aba.createRow(5), "Folha fora da conciliação", null, c.valorForaDaConciliacao(), e);

        Row cab = aba.createRow(7);
        String[] titulos = {"Motivo da divergência", "Quantidade", "Previsto (folha)", "Informado pelo banco"};
        for (int i = 0; i < titulos.length; i++) {
            celula(cab, i, titulos[i], e.cabecalho);
        }
        int n = 8;
        if (r.divergencias().isEmpty()) {
            celula(aba.createRow(n), 0, "Nenhuma divergência", e.texto);
        }
        for (RelatorioTotais.Divergencia d : r.divergencias()) {
            Row row = aba.createRow(n++);
            celula(row, 0, Formatos.motivo(d.motivo()), e.texto);
            numero(row, 1, d.quantidade(), e.inteiro);
            valor(row, 2, d.valorPrevisto(), e.moeda);
            valor(row, 3, d.valorRetorno(), e.moeda);
        }
    }

    private static void linhaConferencia(Row row, String rotulo, Integer quantidade, BigDecimal valor, Estilos e) {
        celula(row, 0, rotulo, e.texto);
        if (quantidade != null) {
            numero(row, 1, quantidade, e.inteiro);
        }
        valor(row, 2, valor, e.moeda);
    }

    private static void escreverLinha(Row row, RelatorioTotais.Linha l, CellStyle texto, CellStyle inteiro, CellStyle moeda) {
        if (l.codigo() != null) {
            numero(row, 0, l.codigo(), inteiro);
        } else {
            celula(row, 0, "", texto);
        }
        celula(row, 1, l.descricao(), texto);
        numero(row, 2, l.registros(), inteiro);
        numero(row, 3, l.pagos(), inteiro);
        valor(row, 4, l.valorPago(), moeda);
        numero(row, 5, l.rejeitados(), inteiro);
        valor(row, 6, l.valorRejeitado(), moeda);
        numero(row, 7, l.pendentes(), inteiro);
        valor(row, 8, l.valorPendente(), moeda);
        numero(row, 9, l.divergentes(), inteiro);
        valor(row, 10, l.valorDivergente(), moeda);
        valor(row, 11, l.valorPrevisto(), moeda);
    }

    private static void celula(Row row, int col, String valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static void numero(Row row, int col, int valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    /** Excel só tem double; valores de folha (até centenas de milhões, 2 casas) são representados sem perda visível. */
    private static void valor(Row row, int col, BigDecimal valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor.doubleValue());
        c.setCellStyle(estilo);
    }

    private static final class Estilos {
        final CellStyle titulo, texto, cabecalho, inteiro, moeda, textoTotal, inteiroTotal, moedaTotal;

        Estilos(XSSFWorkbook wb) {
            short formatoMoeda = wb.createDataFormat().getFormat("\"R$\" #,##0.00");
            short formatoInteiro = wb.createDataFormat().getFormat("#,##0");
            Font negrito = wb.createFont();
            negrito.setBold(true);
            Font grande = wb.createFont();
            grande.setBold(true);
            grande.setFontHeightInPoints((short) 13);

            titulo = wb.createCellStyle();
            titulo.setFont(grande);
            texto = wb.createCellStyle();
            cabecalho = wb.createCellStyle();
            cabecalho.setFont(negrito);
            cabecalho.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            cabecalho.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            cabecalho.setBorderBottom(BorderStyle.THIN);
            cabecalho.setWrapText(true);
            inteiro = wb.createCellStyle();
            inteiro.setDataFormat(formatoInteiro);
            moeda = wb.createCellStyle();
            moeda.setDataFormat(formatoMoeda);

            textoTotal = wb.createCellStyle();
            textoTotal.cloneStyleFrom(texto);
            textoTotal.setFont(negrito);
            textoTotal.setBorderTop(BorderStyle.THIN);
            inteiroTotal = wb.createCellStyle();
            inteiroTotal.cloneStyleFrom(inteiro);
            inteiroTotal.setFont(negrito);
            inteiroTotal.setBorderTop(BorderStyle.THIN);
            moedaTotal = wb.createCellStyle();
            moedaTotal.cloneStyleFrom(moeda);
            moedaTotal.setFont(negrito);
            moedaTotal.setBorderTop(BorderStyle.THIN);
        }
    }
}
