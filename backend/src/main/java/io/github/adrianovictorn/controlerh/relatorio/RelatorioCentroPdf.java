package io.github.adrianovictorn.controlerh.relatorio;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

import static io.github.adrianovictorn.controlerh.relatorio.RelatorioPdf.FONTE;
import static io.github.adrianovictorn.controlerh.relatorio.RelatorioPdf.NEGRITO;
import static io.github.adrianovictorn.controlerh.relatorio.RelatorioPdf.VERMELHO;
import static io.github.adrianovictorn.controlerh.relatorio.RelatorioPdf.caberEm;
import static io.github.adrianovictorn.controlerh.relatorio.RelatorioPdf.largura;
import static io.github.adrianovictorn.controlerh.relatorio.RelatorioPdf.texto;

/** PDF (A4 paisagem) de um único centro de custo: resumo de totais e, no nominal, a lista de servidores com a conta. */
@Component
public class RelatorioCentroPdf {

    private static final PDRectangle PAGINA = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final float MARGEM = 30;
    private static final float DIREITA = PAGINA.getWidth() - MARGEM;
    private static final float UTIL = DIREITA - MARGEM;
    private static final float ALTURA = 14;
    private static final float CORPO = 8;
    private static final float CORPO_MINIMO = 5;
    private static final Color FUNDO = new Color(0xF2, 0xF4, 0xF8);
    private static final Color LINHA = new Color(0xE0, 0xE0, 0xE0);

    private static final String[] RESUMO = {"Situação", "Servidores", "Valor"};
    private static final float[] LARGURAS_RESUMO = {180, 80, 110};
    private static final String[] LISTA = {"Matrícula", "Nome", "Agência", "Conta", "Provento", "Desconto", "Líquido",
            "Creditado", "Situação"};
    /** Soma = largura útil (781pt). */
    private static final float[] LARGURAS_LISTA = {52, 253, 48, 66, 76, 72, 76, 76, 62};

    /** Só totais. */
    public byte[] resumo(RelatorioTotais r, RelatorioTotais.Linha centro) {
        return gerar(r, centro, null);
    }

    /** Totais mais a relação de servidores (dados pessoais). */
    public byte[] nominal(RelatorioTotais r, RelatorioTotais.Linha centro, List<ServidorNominal> servidores) {
        return gerar(r, centro, servidores);
    }

    private static byte[] gerar(RelatorioTotais r, RelatorioTotais.Linha centro, List<ServidorNominal> servidores) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            PDPageContentStream cs = pagina(doc);
            try {
                float y = cabecalho(cs, r, centro, servidores != null);
                y = totais(cs, y, centro);
                if (servidores != null) {
                    y = tituloLista(cs, y - 18);
                    for (ServidorNominal s : servidores) {
                        if (y - ALTURA < MARGEM + 10) {
                            cs.close();
                            cs = pagina(doc);
                            y = tituloLista(cs, PAGINA.getHeight() - MARGEM);
                        }
                        y = linha(cs, FONTE, y, LARGURAS_LISTA, 2, celulas(s));
                    }
                    if (y - ALTURA < MARGEM + 10) {
                        cs.close();
                        cs = pagina(doc);
                        y = tituloLista(cs, PAGINA.getHeight() - MARGEM);
                    }
                    linha(cs, NEGRITO, y, LARGURAS_LISTA, 2, "", "TOTAL (" + Formatos.inteiro(servidores.size()) + ")", "", "",
                            soma(servidores, ServidorNominal::provento), soma(servidores, ServidorNominal::desconto),
                            soma(servidores, ServidorNominal::liquido), soma(servidores, ServidorNominal::creditado), "");
                }
            } finally {
                cs.close();
            }
            rodapes(doc, r, centro);
            doc.save(saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao gerar PDF", e);
        }
    }

    private static PDPageContentStream pagina(PDDocument doc) throws IOException {
        PDPage page = new PDPage(PAGINA);
        doc.addPage(page);
        return new PDPageContentStream(doc, page);
    }

    private static float cabecalho(PDPageContentStream cs, RelatorioTotais r, RelatorioTotais.Linha centro,
                                   boolean nominal) throws IOException {
        float y = PAGINA.getHeight() - MARGEM - 10;
        if (r.entidade() != null) {
            texto(cs, NEGRITO, 11, MARGEM, y, caberEm(NEGRITO, 11, r.entidade(), UTIL));
            y -= 18;
        }
        texto(cs, NEGRITO, 12, MARGEM, y, (nominal ? "Relação nominal de pagamento" : "Pagamento por centro de custo")
                + " — competência " + Formatos.competencia(r.competencia()));
        y -= 17;
        texto(cs, NEGRITO, 10, MARGEM, y,
                caberEm(NEGRITO, 10, "Centro de custo " + centro.codigo() + " — " + centro.descricao(), UTIL));
        y -= 14;
        texto(cs, FONTE, CORPO, MARGEM, y, "Gerado em " + Formatos.dataHora(r.geradoEm())
                + ". Fontes: resumos da folha e retorno bancário importados.");
        y -= 12;
        texto(cs, FONTE, CORPO, MARGEM, y, nominal
                ? "Contém dados pessoais: uso restrito à prestação de contas (Lei 13.709/2018)."
                : "Não contém dados individuais de servidores.");
        if (r.ehPrevia()) {
            y -= 14;
            cs.setNonStrokingColor(VERMELHO);
            texto(cs, NEGRITO, 9, MARGEM, y, caberEm(NEGRITO, 9, r.avisoPrevia(), UTIL));
            cs.setNonStrokingColor(Color.BLACK);
        }
        return y - 14;
    }

    private static float totais(PDPageContentStream cs, float y, RelatorioTotais.Linha c) throws IOException {
        y = titulo(cs, y, RESUMO, LARGURAS_RESUMO, 1);
        y = totalLinha(cs, FONTE, y, "Pago", c.pagos(), c.valorPago());
        y = totalLinha(cs, FONTE, y, "Rejeitado pelo banco", c.rejeitados(), c.valorRejeitado());
        y = totalLinha(cs, FONTE, y, "Pendente", c.pendentes(), c.valorPendente());
        y = totalLinha(cs, FONTE, y, "Divergente", c.divergentes(), c.valorDivergente());
        return totalLinha(cs, NEGRITO, y, "Previsto na folha (líquido)", c.registros(), c.valorPrevisto());
    }

    private static float totalLinha(PDPageContentStream cs, PDType1Font fonte, float y, String rotulo, int quantidade,
                                    BigDecimal valor) throws IOException {
        return linha(cs, fonte, y, LARGURAS_RESUMO, 1, rotulo, Formatos.inteiro(quantidade), Formatos.moeda(valor));
    }

    private static float tituloLista(PDPageContentStream cs, float y) throws IOException {
        return titulo(cs, y, LISTA, LARGURAS_LISTA, 2);
    }

    private static float titulo(PDPageContentStream cs, float y, String[] rotulos, float[] larguras, int numericaDe)
            throws IOException {
        float total = 0;
        for (float l : larguras) {
            total += l;
        }
        cs.setNonStrokingColor(FUNDO);
        cs.addRect(MARGEM, y - ALTURA, total, ALTURA);
        cs.fill();
        cs.setNonStrokingColor(Color.BLACK);
        return linha(cs, NEGRITO, y, larguras, numericaDe, rotulos);
    }

    /** Colunas a partir de {@code numericaDe} alinham à direita. Texto longo diminui a fonte antes de ser cortado. */
    private static float linha(PDPageContentStream cs, PDType1Font fonte, float y, float[] larguras, int numericaDe,
                               String... celulas) throws IOException {
        float x = MARGEM;
        for (int i = 0; i < celulas.length; i++) {
            float corpo = CORPO;
            while (corpo > CORPO_MINIMO && largura(fonte, corpo, celulas[i]) > larguras[i] - 6) {
                corpo -= 0.25f;
            }
            String t = caberEm(fonte, corpo, celulas[i], larguras[i] - 6);
            float tx = i >= numericaDe ? x + larguras[i] - 3 - largura(fonte, corpo, t) : x + 3;
            texto(cs, fonte, corpo, tx, y - 10, t);
            x += larguras[i];
        }
        cs.setStrokingColor(LINHA);
        cs.setLineWidth(0.5f);
        cs.moveTo(MARGEM, y - ALTURA);
        cs.lineTo(x, y - ALTURA);
        cs.stroke();
        return y - ALTURA;
    }

    private static String[] celulas(ServidorNominal s) {
        return new String[]{s.matricula(), s.nome(), traco(s.agencia()), traco(s.conta()), moeda(s.provento()),
                moeda(s.desconto()), moeda(s.liquido()), moeda(s.creditado()), Formatos.situacao(s.status())};
    }

    /** Sem crédito no retorno não há conta: traço, para não parecer campo esquecido. */
    private static String traco(String valor) {
        return valor == null ? "—" : valor;
    }

    /** Sem folha importada não há provento nem desconto: traço, para não parecer zero. */
    private static String moeda(BigDecimal valor) {
        return valor == null ? "—" : Formatos.moeda(valor);
    }

    private static String soma(List<ServidorNominal> servidores, Function<ServidorNominal, BigDecimal> campo) {
        return Formatos.moeda(servidores.stream().map(campo).filter(v -> v != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static void rodapes(PDDocument doc, RelatorioTotais r, RelatorioTotais.Linha centro) throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            try (PDPageContentStream cs = new PDPageContentStream(doc, doc.getPage(i),
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                texto(cs, FONTE, 7, MARGEM, MARGEM - 12, "Centro de custo " + centro.codigo() + " — competência "
                        + Formatos.competencia(r.competencia()));
                if (r.ehPrevia()) {
                    String aviso = "PRÉVIA — NÃO ENVIAR AO TCM";
                    cs.setNonStrokingColor(VERMELHO);
                    texto(cs, NEGRITO, 7, (PAGINA.getWidth() - largura(NEGRITO, 7, aviso)) / 2, MARGEM - 12, aviso);
                    cs.setNonStrokingColor(Color.BLACK);
                }
                String numero = "Página " + (i + 1) + " de " + total;
                texto(cs, FONTE, 7, DIREITA - largura(FONTE, 7, numero), MARGEM - 12, numero);
            }
        }
    }
}
