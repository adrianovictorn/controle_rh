package io.github.adrianovictorn.controlerh.folha;

import io.github.adrianovictorn.controlerh.conciliacao.Matriculas;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leitor do PDF "Servidores Provento X Desconto X Líquido" (resumo por centro de custo) do sistema de folha.
 *
 * <p>Lê por <b>coordenadas</b>: cada caractere é atribuído a uma coluna conforme sua posição X, usando as
 * posições do cabeçalho da tabela de cada página. Isso evita o desalinhamento da extração de texto simples.
 *
 * <p>Validações que recusam o arquivo: totais de cada centro de custo (funcionários, provento, desconto,
 * líquido), líquido de cada linha = provento - desconto, matrícula duplicada e competência inconsistente.
 */
public class ResumoFolhaPdfParser {

    /** O resumo real tem 17 páginas para ~130 servidores. */
    static final int MAX_PAGINAS = 500;
    private static final long LIMITE_MEMORIA_BYTES = 64L * 1024 * 1024;

    /** Caracteres com Y até essa distância pertencem à mesma linha (rótulo e valor variam ~0,5pt). */
    private static final float TOLERANCIA_Y = 2.0f;
    /** Distância horizontal a partir da qual dois caracteres estão em palavras diferentes. */
    private static final float GAP_ESPACO = 0.6f;
    /** Distância a partir da qual dois trechos de uma linha qualquer são blocos independentes. */
    private static final float GAP_BLOCO = 3.0f;
    /** Colunas numéricas são alinhadas à direita do rótulo; pequena folga para arredondamento. */
    private static final float FOLGA_NUMERICA = 1.5f;

    private static final List<String> MESES = List.of("JANEIRO", "FEVEREIRO", "MARCO", "ABRIL", "MAIO", "JUNHO",
            "JULHO", "AGOSTO", "SETEMBRO", "OUTUBRO", "NOVEMBRO", "DEZEMBRO");
    private static final Pattern COMPETENCIA = Pattern.compile("\\b(" + String.join("|", MESES) + ")\\s*/\\s*(\\d{4})\\b");
    // "[\\s|]*": entre rótulo e valor pode haver o separador de bloco " | " quando o espaço é grande.
    private static final Pattern REGIME = Pattern.compile("(?<!Grupo )Regime:[\\s|]*([^|]+)");
    private static final Pattern TIPO_FOLHA = Pattern.compile("Tipo de Folha:[\\s|]*(?:\\d+\\s*-\\s*)?([^|]+)");
    private static final Pattern NUMERO_FOLHA = Pattern.compile("N\\S{0,2} da Folha:[\\s|]*(\\d+)");
    private static final Pattern CENTRO_CUSTO = Pattern.compile("^CENTRO DE CUSTO:[\\s|]*(\\d+)\\s*-\\s*([^|]+)");
    private static final Pattern TOTAL_FUNCIONARIOS = Pattern.compile("TOTAL DE FUNCIONARIOS:[\\s|]*(\\d+)");
    private static final Pattern TOTAL_PROVENTO = Pattern.compile("TOTAL PROVENTO:[\\s|]*([\\d.]+,\\d{2})");
    private static final Pattern TOTAL_DESCONTO = Pattern.compile("TOTAL DESCONTO:[\\s|]*([\\d.]+,\\d{2})");
    private static final Pattern TOTAL_LIQUIDO = Pattern.compile("TOTAL LIQUIDO:[\\s|]*([\\d.]+,\\d{2})");
    private static final Pattern VALOR = Pattern.compile("\\d{1,3}(?:\\.\\d{3})*,\\d{2}");
    private static final Pattern MATRICULA = Pattern.compile("\\d{1,10}");

    private enum Campo {
        MATRICULA("MATRICULA", false),
        NOME("NOME DO SERVIDOR", false),
        CARGO("CARGO", false),
        CARGO_EXERCIDO("CARGO EXERCIDO", false),
        REGIME("REGIME", false),
        PREV_PROPRIA("PREV. PROPRIA", true),
        PREV_SOCIAL("PREV. SOCIAL", true),
        PROVENTO("PROVENTO", true),
        DESCONTO("DESCONTO", true),
        LIQUIDO("LIQUIDO", true);

        final String rotulo;
        final boolean numerico;

        Campo(String rotulo, boolean numerico) {
            this.rotulo = rotulo;
            this.numerico = numerico;
        }
    }

    private record Caractere(int pagina, float x, float largura, float y, String texto) {
        float centro() {
            return x + largura / 2;
        }

        float fim() {
            return x + largura;
        }
    }

    private record Trecho(float inicio, float fim, String texto) {
    }

    /** Uma linha visual da página: caracteres com o mesmo Y, ordenados por X. */
    private record LinhaVisual(int pagina, List<Caractere> caracteres) {

        String texto() {
            return juntar(caracteres, GAP_BLOCO, " | ");
        }

        List<Trecho> trechos(float gapCampo) {
            List<Trecho> trechos = new ArrayList<>();
            List<Caractere> atual = new ArrayList<>();
            for (Caractere c : caracteres) {
                if (!atual.isEmpty() && c.x() - atual.getLast().fim() > gapCampo) {
                    trechos.add(trecho(atual));
                    atual = new ArrayList<>();
                }
                atual.add(c);
            }
            if (!atual.isEmpty()) {
                trechos.add(trecho(atual));
            }
            return trechos;
        }

        private static Trecho trecho(List<Caractere> cs) {
            return new Trecho(cs.getFirst().x(), cs.getLast().fim(), juntar(cs, Float.MAX_VALUE, ""));
        }
    }

    /** Faixa X de cada coluna da tabela, derivada do cabeçalho da página. */
    private record Colunas(Map<Campo, float[]> faixas) {

        /**
         * Localiza cada rótulo como sequência de palavras, na ordem das colunas. A ordem resolve rótulos
         * que são prefixo de outros ("Cargo" × "Cargo Exercido").
         */
        static Colunas doCabecalho(LinhaVisual cabecalho) {
            List<Trecho> palavras = cabecalho.trechos(GAP_ESPACO);
            Map<Campo, Trecho> rotulos = new EnumMap<>(Campo.class);
            int cursor = 0;
            for (Campo campo : Campo.values()) {
                int qtd = campo.rotulo.split(" ").length;
                for (int i = cursor; i + qtd <= palavras.size(); i++) {
                    List<Trecho> seq = palavras.subList(i, i + qtd);
                    String texto = String.join(" ", seq.stream().map(t -> normalizar(t.texto())).toList());
                    if (texto.equals(campo.rotulo)) {
                        rotulos.put(campo, new Trecho(seq.getFirst().inicio(), seq.getLast().fim(), texto));
                        cursor = i + qtd;
                        break;
                    }
                }
            }
            if (rotulos.size() != Campo.values().length) {
                Set<Campo> faltando = new HashSet<>(List.of(Campo.values()));
                faltando.removeAll(rotulos.keySet());
                throw new ResumoFolhaInvalidoException(cabecalho.pagina(),
                        "cabeçalho da tabela não reconhecido; colunas ausentes: " + faltando);
            }
            Map<Campo, float[]> faixas = new EnumMap<>(Campo.class);
            Campo[] campos = Campo.values();
            for (int i = 0; i < campos.length; i++) {
                Campo campo = campos[i];
                float inicio;
                if (i == 0) {
                    inicio = -Float.MAX_VALUE;
                } else if (campo.numerico && campos[i - 1].numerico) {
                    inicio = faixas.get(campos[i - 1])[1];
                } else {
                    inicio = rotulos.get(campo).inicio();
                }
                float fim;
                if (i == campos.length - 1) {
                    fim = Float.MAX_VALUE;
                } else if (campo.numerico) {
                    fim = rotulos.get(campo).fim() + FOLGA_NUMERICA;
                } else {
                    fim = rotulos.get(campos[i + 1]).inicio();
                }
                faixas.put(campo, new float[]{inicio, fim});
            }
            return new Colunas(faixas);
        }

        Map<Campo, String> separar(LinhaVisual linha) {
            Map<Campo, List<Caractere>> porCampo = new EnumMap<>(Campo.class);
            for (Caractere c : linha.caracteres()) {
                for (Map.Entry<Campo, float[]> f : faixas.entrySet()) {
                    if (c.centro() >= f.getValue()[0] && c.centro() < f.getValue()[1]) {
                        porCampo.computeIfAbsent(f.getKey(), k -> new ArrayList<>()).add(c);
                        break;
                    }
                }
            }
            Map<Campo, String> textos = new EnumMap<>(Campo.class);
            for (Campo campo : Campo.values()) {
                textos.put(campo, juntar(porCampo.getOrDefault(campo, List.of()), Float.MAX_VALUE, ""));
            }
            return textos;
        }
    }

    /** Acumula um centro de custo, que pode continuar na página seguinte. */
    private static final class SecaoEmAndamento {
        final int codigo;
        final String descricao;
        final int paginaInicial;
        final List<ResumoFolha.Linha> linhas = new ArrayList<>();
        Integer totalFuncionarios;
        BigDecimal totalProvento;
        BigDecimal totalDesconto;

        SecaoEmAndamento(int codigo, String descricao, int paginaInicial) {
            this.codigo = codigo;
            this.descricao = descricao;
            this.paginaInicial = paginaInicial;
        }
    }

    public ResumoFolha parse(InputStream entrada) {
        // Memória limitada e sem arquivo temporário em disco: um PDF malicioso (streams muito comprimidos)
        // não derruba a aplicação, e o conteúdo com dados pessoais não vai para o disco.
        try (PDDocument documento = Loader.loadPDF(entrada.readAllBytes(), "", null, null,
                MemoryUsageSetting.setupMainMemoryOnly(LIMITE_MEMORIA_BYTES).streamCache)) {
            if (documento.getNumberOfPages() > MAX_PAGINAS) {
                throw new ResumoFolhaInvalidoException(0, "o PDF tem " + documento.getNumberOfPages()
                        + " páginas; o máximo aceito é " + MAX_PAGINAS);
            }
            return interpretar(agruparLinhas(extrair(documento)));
        } catch (IOException e) {
            throw new ResumoFolhaInvalidoException(0, "arquivo não é um PDF válido, está protegido ou é grande demais");
        }
    }

    private static List<Caractere> extrair(PDDocument documento) throws IOException {
        List<Caractere> caracteres = new ArrayList<>();
        PDFTextStripper leitor = new PDFTextStripper() {
            @Override
            protected void writeString(String texto, List<TextPosition> posicoes) {
                for (TextPosition p : posicoes) {
                    String unicode = p.getUnicode();
                    if (unicode != null && !unicode.isBlank()) {
                        caracteres.add(new Caractere(getCurrentPageNo(), p.getXDirAdj(), p.getWidthDirAdj(),
                                p.getYDirAdj(), unicode));
                    }
                }
            }
        };
        leitor.setSortByPosition(true);
        leitor.getText(documento);
        return caracteres;
    }

    private static List<LinhaVisual> agruparLinhas(List<Caractere> caracteres) {
        List<Caractere> ordenados = new ArrayList<>(caracteres);
        ordenados.sort(Comparator.comparingInt(Caractere::pagina).thenComparingDouble(Caractere::y)
                .thenComparingDouble(Caractere::x));
        List<LinhaVisual> linhas = new ArrayList<>();
        List<Caractere> atual = new ArrayList<>();
        for (Caractere c : ordenados) {
            if (!atual.isEmpty() && (c.pagina() != atual.getFirst().pagina()
                    || c.y() - atual.getFirst().y() > TOLERANCIA_Y)) {
                linhas.add(linhaOrdenada(atual));
                atual = new ArrayList<>();
            }
            atual.add(c);
        }
        if (!atual.isEmpty()) {
            linhas.add(linhaOrdenada(atual));
        }
        return linhas;
    }

    private static LinhaVisual linhaOrdenada(List<Caractere> caracteres) {
        List<Caractere> ordenados = new ArrayList<>(caracteres);
        ordenados.sort(Comparator.comparingDouble(Caractere::x));
        return new LinhaVisual(ordenados.getFirst().pagina(), ordenados);
    }

    private ResumoFolha interpretar(List<LinhaVisual> linhas) {
        YearMonth competencia = null;
        String tipoFolha = null;
        Integer numeroFolha = null;
        String regime = null;
        List<ResumoFolha.Secao> secoes = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        Set<String> matriculas = new HashSet<>();
        SecaoEmAndamento secao = null;
        Colunas colunas = null;
        int paginaColunas = 0;
        boolean ultimaFoiServidor = false;

        for (LinhaVisual linha : linhas) {
            boolean anteriorServidor = ultimaFoiServidor;
            ultimaFoiServidor = false;
            int pagina = linha.pagina();
            String texto = linha.texto();
            String normal = normalizar(texto);

            Matcher m = CENTRO_CUSTO.matcher(texto);
            if (m.find()) {
                int codigo = Integer.parseInt(m.group(1));
                if (secao != null && secao.codigo != codigo) {
                    throw new ResumoFolhaInvalidoException(pagina, "centro de custo " + secao.codigo
                            + " (iniciado na página " + secao.paginaInicial + ") terminou sem os totais");
                }
                if (secao == null) {
                    secao = new SecaoEmAndamento(codigo, m.group(2).strip(), pagina);
                }
                continue;
            }
            if (normal.contains("MATRICULA") && normal.contains("NOME DO SERVIDOR") && normal.contains("LIQUIDO")) {
                colunas = Colunas.doCabecalho(linha);
                paginaColunas = pagina;
                continue;
            }
            if (normal.contains("TOTAL DE FUNCIONARIOS:") || normal.contains("TOTAL PROVENTO:")
                    || normal.contains("TOTAL DESCONTO:") || normal.contains("TOTAL LIQUIDO:")) {
                if (secao == null) {
                    throw new ResumoFolhaInvalidoException(pagina, "totais encontrados fora de um centro de custo");
                }
                if ((m = TOTAL_FUNCIONARIOS.matcher(normal)).find()) {
                    secao.totalFuncionarios = Integer.parseInt(m.group(1));
                }
                if ((m = TOTAL_PROVENTO.matcher(normal)).find()) {
                    secao.totalProvento = valor(m.group(1));
                }
                if ((m = TOTAL_DESCONTO.matcher(normal)).find()) {
                    secao.totalDesconto = valor(m.group(1));
                }
                if ((m = TOTAL_LIQUIDO.matcher(normal)).find()) {
                    secoes.add(fechar(secao, valor(m.group(1)), pagina));
                    secao = null;
                }
                continue;
            }
            if ((m = COMPETENCIA.matcher(normal)).find()) {
                YearMonth lida = YearMonth.of(Integer.parseInt(m.group(2)), MESES.indexOf(m.group(1)) + 1);
                if (competencia != null && !competencia.equals(lida)) {
                    throw new ResumoFolhaInvalidoException(pagina, "competência " + lida
                            + " diferente da primeira página (" + competencia + ")");
                }
                competencia = lida;
            }
            if ((m = REGIME.matcher(texto)).find()) {
                regime = m.group(1).strip();
            }
            if ((m = TIPO_FOLHA.matcher(texto)).find()) {
                tipoFolha = m.group(1).strip();
            }
            if ((m = NUMERO_FOLHA.matcher(texto)).find()) {
                numeroFolha = Integer.parseInt(m.group(1));
            }

            if (colunas == null || paginaColunas != pagina) {
                continue;
            }
            Map<Campo, String> campos = colunas.separar(linha);
            if (!MATRICULA.matcher(campos.get(Campo.MATRICULA)).matches()
                    || !VALOR.matcher(campos.get(Campo.LIQUIDO)).matches()) {
                // Texto longo quebra dentro da célula: a continuação vem numa linha visual própria, logo abaixo.
                if (anteriorServidor && secao != null && !secao.linhas.isEmpty() && ehContinuacao(campos)) {
                    secao.linhas.add(continuar(secao.linhas.removeLast(), campos));
                    ultimaFoiServidor = true;
                }
                continue;
            }
            if (secao == null) {
                throw new ResumoFolhaInvalidoException(pagina, "linha de servidor fora de um centro de custo");
            }
            ResumoFolha.Linha l = linhaServidor(campos, pagina, secao.codigo);
            if (!matriculas.add(l.matricula())) {
                throw new ResumoFolhaInvalidoException(pagina, "matrícula " + l.matricula() + " aparece mais de uma vez");
            }
            secao.linhas.add(l);
            ultimaFoiServidor = true;
        }
        for (ResumoFolha.Secao s : secoes) {
            for (ResumoFolha.Linha l : s.linhas()) {
                if (l.nome() == null) {
                    avisos.add("Página " + l.pagina() + ": matrícula " + l.matricula() + " sem nome do servidor no relatório");
                }
            }
        }

        if (secao != null) {
            throw new ResumoFolhaInvalidoException(0, "centro de custo " + secao.codigo + " terminou sem os totais");
        }
        if (competencia == null) {
            throw new ResumoFolhaInvalidoException(0, "competência (mês / ano) não encontrada no cabeçalho");
        }
        if (secoes.isEmpty()) {
            throw new ResumoFolhaInvalidoException(0, "nenhum centro de custo encontrado; o arquivo é um resumo por centro de custo?");
        }
        return new ResumoFolha(competencia, tipoFolha == null ? "Normal" : tipoFolha,
                numeroFolha == null ? 1 : numeroFolha, regime, secoes, avisos);
    }

    /** Linha só com texto nas colunas descritivas: nenhuma matrícula e nenhum valor. */
    private static boolean ehContinuacao(Map<Campo, String> c) {
        for (Campo campo : Campo.values()) {
            boolean descritivo = campo == Campo.NOME || campo == Campo.CARGO
                    || campo == Campo.CARGO_EXERCIDO || campo == Campo.REGIME;
            if (!descritivo && !c.get(campo).isEmpty()) {
                return false;
            }
        }
        return !(c.get(Campo.NOME) + c.get(Campo.CARGO) + c.get(Campo.CARGO_EXERCIDO) + c.get(Campo.REGIME)).isEmpty();
    }

    private static ResumoFolha.Linha continuar(ResumoFolha.Linha l, Map<Campo, String> c) {
        return new ResumoFolha.Linha(l.pagina(), l.codigoCentroCusto(), l.matricula(),
                concatenar(l.nome(), c.get(Campo.NOME)), concatenar(l.cargo(), c.get(Campo.CARGO)),
                concatenar(l.cargoExercido(), c.get(Campo.CARGO_EXERCIDO)), concatenar(l.regime(), c.get(Campo.REGIME)),
                l.prevPropria(), l.prevSocial(), l.provento(), l.desconto(), l.liquido());
    }

    private static String concatenar(String inicio, String continuacao) {
        if (continuacao == null || continuacao.isBlank()) {
            return inicio;
        }
        return inicio == null ? continuacao : inicio + " " + continuacao;
    }

    private static ResumoFolha.Linha linhaServidor(Map<Campo, String> c, int pagina, int codigoCentroCusto) {
        String matricula = Matriculas.normalizar(c.get(Campo.MATRICULA));
        BigDecimal provento = valorObrigatorio(c.get(Campo.PROVENTO), pagina, matricula, "provento");
        BigDecimal desconto = valorObrigatorio(c.get(Campo.DESCONTO), pagina, matricula, "desconto");
        BigDecimal liquido = valorObrigatorio(c.get(Campo.LIQUIDO), pagina, matricula, "líquido");
        if (provento.subtract(desconto).compareTo(liquido) != 0) {
            throw new ResumoFolhaInvalidoException(pagina, "matrícula " + matricula
                    + ": líquido não confere com provento - desconto");
        }
        return new ResumoFolha.Linha(pagina, codigoCentroCusto, matricula,
                vazioComoNulo(c.get(Campo.NOME)), vazioComoNulo(c.get(Campo.CARGO)),
                vazioComoNulo(c.get(Campo.CARGO_EXERCIDO)), vazioComoNulo(c.get(Campo.REGIME)),
                valorOpcional(c.get(Campo.PREV_PROPRIA)), valorOpcional(c.get(Campo.PREV_SOCIAL)),
                provento, desconto, liquido);
    }

    private static ResumoFolha.Secao fechar(SecaoEmAndamento s, BigDecimal totalLiquido, int pagina) {
        String cc = "centro de custo " + s.codigo + ": ";
        if (s.totalFuncionarios == null || s.totalProvento == null || s.totalDesconto == null) {
            throw new ResumoFolhaInvalidoException(pagina, cc + "rodapé de totais incompleto");
        }
        if (s.totalFuncionarios != s.linhas.size()) {
            throw new ResumoFolhaInvalidoException(pagina, cc + "rodapé informa " + s.totalFuncionarios
                    + " funcionários, mas foram lidas " + s.linhas.size() + " linhas");
        }
        conferir(cc + "total provento", s.totalProvento,
                s.linhas.stream().map(ResumoFolha.Linha::provento).reduce(BigDecimal.ZERO, BigDecimal::add), pagina);
        conferir(cc + "total desconto", s.totalDesconto,
                s.linhas.stream().map(ResumoFolha.Linha::desconto).reduce(BigDecimal.ZERO, BigDecimal::add), pagina);
        conferir(cc + "total líquido", totalLiquido,
                s.linhas.stream().map(ResumoFolha.Linha::liquido).reduce(BigDecimal.ZERO, BigDecimal::add), pagina);
        return new ResumoFolha.Secao(s.codigo, s.descricao, s.linhas, s.totalFuncionarios,
                s.totalProvento, s.totalDesconto, totalLiquido);
    }

    private static void conferir(String nome, BigDecimal impresso, BigDecimal somado, int pagina) {
        if (impresso.compareTo(somado) != 0) {
            throw new ResumoFolhaInvalidoException(pagina, nome + " impresso (" + impresso
                    + ") difere da soma das linhas (" + somado + ")");
        }
    }

    private static BigDecimal valorObrigatorio(String texto, int pagina, String matricula, String campo) {
        if (!VALOR.matcher(texto).matches()) {
            throw new ResumoFolhaInvalidoException(pagina, "matrícula " + matricula + ": " + campo + " ilegível");
        }
        return valor(texto);
    }

    private static BigDecimal valorOpcional(String texto) {
        return VALOR.matcher(texto).matches() ? valor(texto) : null;
    }

    private static BigDecimal valor(String texto) {
        return new BigDecimal(texto.replace(".", "").replace(',', '.'));
    }

    private static String vazioComoNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto;
    }

    /** Junta caracteres ordenados por X, inserindo espaço entre palavras e {@code separador} entre blocos. */
    private static String juntar(List<Caractere> caracteres, float gapBloco, String separador) {
        StringBuilder sb = new StringBuilder();
        Caractere anterior = null;
        for (Caractere c : caracteres) {
            if (anterior != null) {
                float gap = c.x() - anterior.fim();
                if (gap > gapBloco) {
                    sb.append(separador);
                } else if (gap > GAP_ESPACO) {
                    sb.append(' ');
                }
            }
            sb.append(c.texto());
            anterior = c;
        }
        return sb.toString().replaceAll(" {2,}", " ").strip();
    }

    /** Remove acentos e coloca em maiúsculas, para comparar rótulos. */
    static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
    }
}
