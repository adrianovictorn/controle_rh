package io.github.adrianovictorn.controlerh.folha;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gera PDFs sintéticos (dados fictícios) com o mesmo layout e as mesmas coordenadas do relatório
 * "Servidores Provento X Desconto X Líquido".
 */
public final class ResumoPdfTeste {

    private static final float ALTURA = 595;
    private static final PDType1Font FONTE = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final float TAMANHO = 5f;
    private static final DecimalFormat MOEDA = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("pt", "BR")));

    public record LinhaTeste(String matricula, String nome, String continuacaoNome, String provento, String desconto, String liquido) {
    }

    /** Uma página: cabeçalho de centro de custo, linhas e, opcionalmente, rodapé de totais. */
    public static final class Pagina {
        final int codigo;
        final String descricao;
        final List<LinhaTeste> linhas = new ArrayList<>();
        boolean comTotais = true;
        Integer totalFuncionarios;
        String totalLiquido;
        /** Linhas de páginas anteriores do mesmo centro de custo, que entram nos totais. */
        final List<LinhaTeste> anteriores = new ArrayList<>();

        Pagina(int codigo, String descricao) {
            this.codigo = codigo;
            this.descricao = descricao;
        }

        public Pagina linha(String matricula, String nome, String provento, String desconto) {
            BigDecimal liquido = new BigDecimal(provento).subtract(new BigDecimal(desconto));
            linhas.add(new LinhaTeste(matricula, nome, null, provento, desconto, liquido.toPlainString()));
            return this;
        }

        Pagina linhaCrua(LinhaTeste linha) {
            linhas.add(linha);
            return this;
        }

        /** Competência impressa só nesta página (para simular relatório inconsistente). */
        String competencia;

        Pagina competencia(String competencia) {
            this.competencia = competencia;
            return this;
        }

        Pagina semTotais() {
            comTotais = false;
            return this;
        }

        Pagina totalFuncionarios(int total) {
            totalFuncionarios = total;
            return this;
        }

        Pagina totalLiquido(String total) {
            totalLiquido = total;
            return this;
        }
    }

    private final List<Pagina> paginas = new ArrayList<>();
    private String competencia = "Outubro / 2026";
    private String regime = "2 - Cargo Efetivo";

    public static ResumoPdfTeste resumo() {
        return new ResumoPdfTeste();
    }

    /** Ex.: {@code "Novembro / 2026"}. */
    public ResumoPdfTeste competencia(String competencia) {
        this.competencia = competencia;
        return this;
    }

    /** Ex.: {@code "14 - Efetivo Professores"}. */
    public ResumoPdfTeste regime(String regime) {
        this.regime = regime;
        return this;
    }

    public Pagina pagina(int codigo, String descricao) {
        Pagina p = new Pagina(codigo, descricao);
        paginas.add(p);
        return p;
    }

    /** Continua o centro de custo da página anterior em uma nova página. */
    Pagina continuacao(Pagina anterior) {
        anterior.comTotais = false;
        Pagina p = new Pagina(anterior.codigo, anterior.descricao);
        p.anteriores.addAll(anterior.anteriores);
        p.anteriores.addAll(anterior.linhas);
        paginas.add(p);
        return p;
    }

    public InputStream stream() {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            int numero = 1;
            for (Pagina p : paginas) {
                desenhar(doc, p, numero++);
            }
            doc.save(saida);
            return new ByteArrayInputStream(saida.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void desenhar(PDDocument doc, Pagina p, int numero) throws IOException {
        PDPage page = new PDPage(new PDRectangle(842, ALTURA));
        doc.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
            texto(cs, 108, 42.5f, "PREFEITURA MUNICIPAL FICTICIA");
            texto(cs, 202, 111.2f, p.competencia != null ? p.competencia : competencia);
            texto(cs, 353.3f, 111.2f, "Centro de Custo:");
            texto(cs, 411, 111.2f, "1 selecionados");
            texto(cs, 545.2f, 111.2f, "Tipo de Folha:");
            texto(cs, 594, 111.2f, "Normal");
            texto(cs, 382.4f, 129.2f, "Regime:");
            texto(cs, 411, 129.2f, regime);
            texto(cs, 359.5f, 138.2f, "Grupo Regime:");
            texto(cs, 411, 138.2f, "(Todos)");
            texto(cs, 552.4f, 147.2f, "Nº da Folha:");
            texto(cs, 594, 147.2f, "1");

            texto(cs, 18, 168.5f, "CENTRO DE CUSTO:");
            texto(cs, 108, 169f, p.codigo + " - " + p.descricao);
            texto(cs, 18, 184.5f, "Tipo de Folha:");
            texto(cs, 88, 184.5f, "1 - Normal");

            float y = 198.5f;
            texto(cs, 18, y, "Matrícula");
            texto(cs, 67, y, "Nome do Servidor");
            texto(cs, 232, y, "Cargo");
            texto(cs, 371, y, "Cargo Exercido");
            texto(cs, 516, y, "Regime");
            direita(cs, 649, y, "Prev. Própria");
            direita(cs, 698, y, "Prev. Social");
            direita(cs, 743, y, "Provento");
            direita(cs, 783, y, "Desconto");
            direita(cs, 824, y, "Líquido");

            y = 210.7f;
            for (LinhaTeste l : p.linhas) {
                texto(cs, 18, y, l.matricula());
                if (l.nome() != null) {
                    texto(cs, 67, l.continuacaoNome() == null ? y : y - 1, l.nome());
                }
                if (l.continuacaoNome() != null) {
                    texto(cs, 67, y + 7, l.continuacaoNome());
                }
                texto(cs, 232, y, "CARGO FICTICIO");
                texto(cs, 371, y, "CARGO FICTICIO");
                texto(cs, 516, y, "Cargo Efetivo");
                direita(cs, 649, y, "0,00");
                direita(cs, 698, y, "10,00");
                direita(cs, 743, y, moeda(l.provento()));
                direita(cs, 783, y, moeda(l.desconto()));
                direita(cs, 824, y, moeda(l.liquido()));
                y += 11;
            }

            if (p.comTotais) {
                List<LinhaTeste> todas = new ArrayList<>(p.anteriores);
                todas.addAll(p.linhas);
                y += 2.3f;
                texto(cs, 18, y, "Total de Funcionários:");
                texto(cs, 108, y, String.valueOf(p.totalFuncionarios != null ? p.totalFuncionarios : todas.size()));
                texto(cs, 639.4f, y, "Total Provento:");
                direita(cs, 824, y, moeda(soma(todas, LinhaTeste::provento)));
                texto(cs, 637.6f, y + 10, "Total Desconto:");
                direita(cs, 824, y + 10, moeda(soma(todas, LinhaTeste::desconto)));
                texto(cs, 645.2f, y + 20, "Total Líquido:");
                direita(cs, 824, y + 20, moeda(p.totalLiquido != null ? p.totalLiquido : soma(todas, LinhaTeste::liquido)));
            }
            texto(cs, 18, 573, "Emissão:");
            texto(cs, 67, 573, "13/11/2026 12:04:58");
            texto(cs, 782.4f, 574, numero + " de " + paginas.size());
        }
    }

    private static String soma(List<LinhaTeste> linhas, java.util.function.Function<LinhaTeste, String> campo) {
        return linhas.stream().map(campo).map(BigDecimal::new).reduce(BigDecimal.ZERO, BigDecimal::add).toPlainString();
    }

    private static String moeda(String valor) {
        return MOEDA.format(new BigDecimal(valor));
    }

    /** {@code yTopo} no mesmo referencial do PDFBox ao extrair (origem no topo, linha de base). */
    private static void texto(PDPageContentStream cs, float x, float yTopo, String texto) throws IOException {
        cs.beginText();
        cs.setFont(FONTE, TAMANHO);
        cs.newLineAtOffset(x, ALTURA - yTopo);
        cs.showText(texto);
        cs.endText();
    }

    private static void direita(PDPageContentStream cs, float xDireita, float yTopo, String texto) throws IOException {
        texto(cs, xDireita - FONTE.getStringWidth(texto) / 1000 * TAMANHO, yTopo, texto);
    }
}
