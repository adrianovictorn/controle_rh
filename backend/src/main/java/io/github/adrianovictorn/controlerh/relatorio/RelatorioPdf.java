package io.github.adrianovictorn.controlerh.relatorio;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/** PDF (A4 paisagem) com os totais por centro de custo. Gerado em memória com PDFBox. */
@Component
public class RelatorioPdf {

    static final PDType1Font FONTE = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    static final PDType1Font NEGRITO = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final PDRectangle PAGINA = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final float MARGEM = 30;
    private static final float TAMANHO = 7.5f;
    private static final float ALTURA_LINHA = 14;
    private static final float ALTURA_CABECALHO = 22;
    private static final float ALTURA_QUEBRA = 8.5f;
    private static final int MAX_LINHAS_DESCRICAO = 2;
    private static final float LARGURA_UTIL = PAGINA.getWidth() - 2 * MARGEM;
    static final Color VERMELHO = new Color(0xA2, 0x19, 0x1F);
    private static final Color LINHA_CLARA = new Color(0xE0, 0xE0, 0xE0);
    private static final Color FUNDO_CABECALHO = new Color(0xF2, 0xF4, 0xF8);

    /** Rótulos em até duas linhas e larguras (soma = largura útil de 782pt). */
    private static final String[][] CABECALHO = {{"Código"}, {"Centro de custo"}, {"Registros"}, {"Pagos"},
            {"Valor", "pago"}, {"Rejeitados"}, {"Valor", "rejeitado"}, {"Pendentes"}, {"Valor", "pendente"},
            {"Divergentes"}, {"Valor", "divergente"}, {"Valor previsto", "(folha)"}};
    private static final float[] LARGURAS = {38, 150, 48, 40, 72, 50, 68, 48, 68, 52, 68, 80};

    public byte[] gerar(RelatorioTotais r) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            List<RelatorioTotais.Linha> linhas = new ArrayList<>(r.centrosCusto());
            if (r.semCentroCusto() != null) {
                linhas.add(r.semCentroCusto());
            }

            PDPageContentStream cs = novaPagina(doc, r, true);
            float y = PAGINA.getHeight() - MARGEM - 52 - (r.entidade() == null ? 0 : 16) - (r.ehPrevia() ? 12 : 0);
            y = cabecalhoTabela(cs, y);
            for (RelatorioTotais.Linha l : linhas) {
                if (y - altura(FONTE, l) < MARGEM + 20) {
                    cs.close();
                    cs = novaPagina(doc, r, false);
                    y = cabecalhoTabela(cs, PAGINA.getHeight() - MARGEM - 24);
                }
                y = linha(cs, y, l, FONTE, false);
            }
            if (y - altura(NEGRITO, r.total()) < MARGEM + 20) {
                cs.close();
                cs = novaPagina(doc, r, false);
                y = cabecalhoTabela(cs, PAGINA.getHeight() - MARGEM - 24);
            }
            y = linha(cs, y, r.total(), NEGRITO, true);
            if (r.ehPrevia()) {
                if (y - alturaConferencia(r) < MARGEM) {
                    cs.close();
                    cs = novaPagina(doc, r, false);
                    y = PAGINA.getHeight() - MARGEM - 12;
                }
                conferencia(cs, y, r);
            }
            cs.close();

            rodapes(doc, r);
            doc.save(saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao gerar PDF", e);
        }
    }

    private static PDPageContentStream novaPagina(PDDocument doc, RelatorioTotais r, boolean primeira) throws IOException {
        PDPage page = new PDPage(PAGINA);
        doc.addPage(page);
        PDPageContentStream cs = new PDPageContentStream(doc, page);
        float topo = PAGINA.getHeight() - MARGEM;
        if (primeira) {
            if (r.entidade() != null) {
                texto(cs, NEGRITO, 11, MARGEM, topo - 10, caberEm(NEGRITO, 11, r.entidade(), LARGURA_UTIL));
                topo -= 16;
            }
            texto(cs, NEGRITO, 12, MARGEM, topo - 12,
                    "Totais pagos e rejeitados por centro de custo — competência " + Formatos.competencia(r.competencia()));
            texto(cs, FONTE, 8, MARGEM, topo - 28, "Gerado em " + Formatos.dataHora(r.geradoEm())
                    + ". Fontes: resumos da folha e retorno bancário importados. Não contém dados individuais de servidores.");
            if (r.ehPrevia()) {
                cs.setNonStrokingColor(VERMELHO);
                texto(cs, NEGRITO, 9, MARGEM, topo - 42, caberEm(NEGRITO, 9, r.avisoPrevia(), LARGURA_UTIL));
                cs.setNonStrokingColor(Color.BLACK);
            }
        } else {
            texto(cs, NEGRITO, 9, MARGEM, topo - 10, "Totais por centro de custo — competência "
                    + Formatos.competencia(r.competencia()) + " (continuação)");
        }
        return cs;
    }

    private static float cabecalhoTabela(PDPageContentStream cs, float y) throws IOException {
        float largura = PAGINA.getWidth() - 2 * MARGEM;
        cs.setNonStrokingColor(FUNDO_CABECALHO);
        cs.addRect(MARGEM, y - ALTURA_CABECALHO, largura, ALTURA_CABECALHO);
        cs.fill();
        cs.setNonStrokingColor(Color.BLACK);
        float x = MARGEM;
        for (int i = 0; i < CABECALHO.length; i++) {
            boolean numerica = i != 1;
            String[] rotulo = CABECALHO[i];
            float linhaY = y - (rotulo.length == 1 ? 13 : 9);
            for (String parte : rotulo) {
                float largTexto = largura(NEGRITO, TAMANHO, parte);
                float tx = numerica ? x + LARGURAS[i] - 4 - largTexto : x + 4;
                texto(cs, NEGRITO, TAMANHO, tx, linhaY, parte);
                linhaY -= 9;
            }
            x += LARGURAS[i];
        }
        traco(cs, y - ALTURA_CABECALHO, Color.GRAY);
        return y - ALTURA_CABECALHO;
    }

    private static float linha(PDPageContentStream cs, float y, RelatorioTotais.Linha l, PDType1Font fonte, boolean total)
            throws IOException {
        String[] celulas = {
                l.codigo() == null ? "" : String.valueOf(l.codigo()),
                l.descricao(),
                Formatos.inteiro(l.registros()),
                Formatos.inteiro(l.pagos()),
                Formatos.moeda(l.valorPago()),
                Formatos.inteiro(l.rejeitados()),
                Formatos.moeda(l.valorRejeitado()),
                Formatos.inteiro(l.pendentes()),
                Formatos.moeda(l.valorPendente()),
                Formatos.inteiro(l.divergentes()),
                Formatos.moeda(l.valorDivergente()),
                Formatos.moeda(l.valorPrevisto())};
        List<String> descricao = quebrar(fonte, celulas[1], LARGURAS[1] - 8);
        float alturaLinha = altura(fonte, l);
        float base = y - 9.5f; // primeira linha de texto; números alinham com ela
        float x = MARGEM;
        for (int i = 0; i < celulas.length; i++) {
            if (i == 1) {
                float by = base;
                for (String parte : descricao) {
                    texto(cs, fonte, TAMANHO, x + 4, by, parte);
                    by -= ALTURA_QUEBRA;
                }
            } else {
                String conteudo = caber(fonte, celulas[i], LARGURAS[i] - 8);
                texto(cs, fonte, TAMANHO, x + LARGURAS[i] - 4 - largura(fonte, TAMANHO, conteudo), base, conteudo);
            }
            x += LARGURAS[i];
        }
        float novoY = y - alturaLinha;
        if (total) {
            traco(cs, y, Color.DARK_GRAY);
        }
        traco(cs, novoY, LINHA_CLARA);
        return novoY;
    }

    private static float alturaConferencia(RelatorioTotais r) {
        return 28 + ALTURA_LINHA * (5 + Math.max(1, r.divergencias().size()));
    }

    /** Confronto folha × banco e divergências por motivo. */
    private static void conferencia(PDPageContentStream cs, float topo, RelatorioTotais r) throws IOException {
        RelatorioTotais.Conferencia c = r.conferencia();
        float y = topo - 24;
        texto(cs, NEGRITO, 9, MARGEM, y, "Conferência folha × banco");
        String[][] resumo = {
                {"Total da folha (resumos importados)", "", Formatos.moeda(c.valorFolha())},
                {"Creditado pelo banco", Formatos.inteiro(c.creditados()), Formatos.moeda(c.valorCreditado())},
                {"Diferença (creditado - folha)", "", Formatos.moeda(c.diferenca())},
                {"Folha fora da conciliação", "", Formatos.moeda(c.valorForaDaConciliacao())}};
        for (String[] l : resumo) {
            y -= ALTURA_LINHA;
            linhaConferencia(cs, FONTE, y, l[0], l[1], l[2]);
        }
        y -= ALTURA_LINHA + 4;
        linhaConferencia(cs, NEGRITO, y, "Motivo da divergência", "Quantidade", "Previsto (folha)", "Informado pelo banco");
        if (r.divergencias().isEmpty()) {
            linhaConferencia(cs, FONTE, y - ALTURA_LINHA, "Nenhuma divergência");
        }
        for (RelatorioTotais.Divergencia d : r.divergencias()) {
            y -= ALTURA_LINHA;
            linhaConferencia(cs, FONTE, y, Formatos.motivo(d.motivo()), Formatos.inteiro(d.quantidade()),
                    Formatos.moeda(d.valorPrevisto()), Formatos.moeda(d.valorRetorno()));
        }
    }

    private static void linhaConferencia(PDPageContentStream cs, PDType1Font fonte, float y, String rotulo,
                                         String... numericas) throws IOException {
        texto(cs, fonte, TAMANHO, MARGEM + 4, y, rotulo);
        float direita = MARGEM + 220;
        for (String n : numericas) {
            if (!n.isEmpty()) {
                texto(cs, fonte, TAMANHO, direita - largura(fonte, TAMANHO, n), y, n);
            }
            direita += 100;
        }
    }

    private static void rodapes(PDDocument doc, RelatorioTotais r) throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            try (PDPageContentStream cs = new PDPageContentStream(doc, doc.getPage(i),
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                String texto = "Página " + (i + 1) + " de " + total;
                texto(cs, FONTE, 7, PAGINA.getWidth() - MARGEM - largura(FONTE, 7, texto), MARGEM - 12, texto);
                String identificacao = (r.entidade() == null ? "Controle de pagamento" : r.entidade())
                        + " — competência " + Formatos.competencia(r.competencia());
                texto(cs, FONTE, 7, MARGEM, MARGEM - 12, caberEm(FONTE, 7, identificacao, LARGURA_UTIL / 2 - 70));
                if (r.ehPrevia()) {
                    String aviso = "PRÉVIA — NÃO ENVIAR AO TCM";
                    cs.setNonStrokingColor(VERMELHO);
                    texto(cs, NEGRITO, 7, (PAGINA.getWidth() - largura(NEGRITO, 7, aviso)) / 2, MARGEM - 12, aviso);
                }
            }
        }
    }

    private static void traco(PDPageContentStream cs, float y, Color cor) throws IOException {
        cs.setStrokingColor(cor);
        cs.setLineWidth(0.5f);
        cs.moveTo(MARGEM, y);
        cs.lineTo(PAGINA.getWidth() - MARGEM, y);
        cs.stroke();
        cs.setStrokingColor(Color.BLACK);
    }

    static void texto(PDPageContentStream cs, PDType1Font fonte, float tamanho, float x, float y, String texto)
            throws IOException {
        cs.beginText();
        cs.setFont(fonte, tamanho);
        cs.newLineAtOffset(x, y);
        cs.showText(seguro(fonte, texto));
        cs.endText();
    }

    private static float altura(PDType1Font fonte, RelatorioTotais.Linha l) throws IOException {
        return ALTURA_LINHA + (quebrar(fonte, l.descricao(), LARGURAS[1] - 8).size() - 1) * ALTURA_QUEBRA;
    }

    /** Quebra por palavras em até {@value #MAX_LINHAS_DESCRICAO} linhas; o excedente é truncado com reticências. */
    private static List<String> quebrar(PDType1Font fonte, String texto, float maximo) throws IOException {
        List<String> linhas = new ArrayList<>();
        StringBuilder atual = new StringBuilder();
        String[] palavras = seguro(fonte, texto).split(" ");
        int i = 0;
        for (; i < palavras.length; i++) {
            String tentativa = atual.isEmpty() ? palavras[i] : atual + " " + palavras[i];
            if (largura(fonte, TAMANHO, tentativa) <= maximo || atual.isEmpty()) {
                atual = new StringBuilder(tentativa);
            } else {
                linhas.add(caber(fonte, atual.toString(), maximo));
                if (linhas.size() == MAX_LINHAS_DESCRICAO - 1) {
                    break;
                }
                atual = new StringBuilder(palavras[i]);
            }
        }
        if (linhas.size() == MAX_LINHAS_DESCRICAO - 1 && i < palavras.length) {
            atual = new StringBuilder(String.join(" ", List.of(palavras).subList(i, palavras.length)));
        }
        linhas.add(caber(fonte, atual.toString(), maximo));
        return linhas;
    }

    /** Trunca com reticências para caber na largura da coluna. */
    private static String caber(PDType1Font fonte, String texto, float maximo) throws IOException {
        return caberEm(fonte, TAMANHO, texto, maximo);
    }

    static String caberEm(PDType1Font fonte, float tamanho, String texto, float maximo) throws IOException {
        String t = seguro(fonte, texto);
        if (largura(fonte, tamanho, t) <= maximo) {
            return t;
        }
        while (!t.isEmpty() && largura(fonte, tamanho, t + "…") > maximo) {
            t = t.substring(0, t.length() - 1);
        }
        return t.strip() + "…";
    }

    static float largura(PDType1Font fonte, float tamanho, String texto) throws IOException {
        return fonte.getStringWidth(seguro(fonte, texto)) / 1000 * tamanho;
    }

    /** Fontes padrão do PDF só cobrem WinAnsi: caracteres fora dele viram "?" em vez de quebrar a geração. */
    private static String seguro(PDType1Font fonte, String texto) {
        StringBuilder sb = new StringBuilder(texto.length());
        texto.codePoints().forEach(cp -> {
            String c = new String(Character.toChars(cp));
            try {
                fonte.encode(c);
                sb.append(c);
            } catch (IllegalArgumentException | IOException e) {
                sb.append('?');
            }
        });
        return sb.toString();
    }
}
