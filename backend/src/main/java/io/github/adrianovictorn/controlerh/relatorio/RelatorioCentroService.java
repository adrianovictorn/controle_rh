package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Documentos individuais por centro de custo: um PDF de um centro ou um ZIP com um PDF de cada. */
@Service
@RequiredArgsConstructor
public class RelatorioCentroService {

    private final RelatorioService totais;
    private final RelatorioNominalRepository nominal;
    private final RelatorioCentroPdf pdf;
    private final RelatorioExcel excel;
    private final AuditoriaService auditoria;

    public record Documento(byte[] conteudo, String nome, boolean zip) {
    }

    /** Só totais, sem dados individuais. */
    @Transactional
    public Documento individual(YearMonth competencia, Integer centro) {
        RelatorioTotais r = totais.totaisPorCentroCusto(competencia);
        List<RelatorioTotais.Linha> centros = centros(r, centro);
        Map<String, byte[]> arquivos = new LinkedHashMap<>();
        for (RelatorioTotais.Linha l : centros) {
            arquivos.put(nome(r, "centro-custo", l), pdf.resumo(r, l));
        }
        auditoria.registrar("RELATORIO_EXPORTADO", "relatorio", "centro-custo-individual",
                detalhe(r, centro, centros.size()));
        return documento(r, "centros-custo", centro, arquivos);
    }

    /** Dados pessoais. A rota é restrita ao ADMIN em SegurancaConfig. */
    @Transactional
    public Documento nominal(YearMonth competencia, Integer centro) {
        RelatorioTotais r = totais.totaisPorCentroCusto(competencia);
        List<RelatorioTotais.Linha> centros = centros(r, centro);
        Map<Integer, List<ServidorNominal>> porCentro = nominal.servidores(competencia.atDay(1)).stream()
                .collect(Collectors.groupingBy(ServidorNominal::codigoCentro));
        Map<String, byte[]> arquivos = new LinkedHashMap<>();
        int servidores = 0;
        for (RelatorioTotais.Linha l : centros) {
            List<ServidorNominal> lista = porCentro.getOrDefault(l.codigo(), List.of());
            servidores += lista.size();
            arquivos.put(nome(r, "relacao-nominal", l), pdf.nominal(r, l, lista));
        }
        Map<String, Object> detalhe = detalhe(r, centro, centros.size());
        detalhe.put("servidores", servidores);
        auditoria.registrar("RELATORIO_NOMINAL_EXPORTADO", "relatorio", "relacao-nominal", detalhe);
        return documento(r, "relacao-nominal", centro, arquivos);
    }

    /** Relação nominal com conta de crédito em uma única planilha (todos os centros ou só o informado). ADMIN. */
    @Transactional
    public Documento nominalExcel(YearMonth competencia, Integer centro) {
        RelatorioTotais r = totais.totaisPorCentroCusto(competencia);
        List<RelatorioTotais.Linha> centros = centros(r, centro);
        Map<Integer, List<ServidorNominal>> porCentro = nominal.servidores(competencia.atDay(1)).stream()
                .collect(Collectors.groupingBy(ServidorNominal::codigoCentro));
        int servidores = centros.stream().mapToInt(l -> porCentro.getOrDefault(l.codigo(), List.of()).size()).sum();
        Map<String, Object> detalhe = detalhe(r, centro, 1);
        detalhe.put("formato", "XLSX");
        detalhe.put("servidores", servidores);
        auditoria.registrar("RELATORIO_NOMINAL_EXPORTADO", "relatorio", "relacao-nominal", detalhe);
        String sufixo = centro == null ? "" : "-%03d".formatted(centro);
        return new Documento(excel.nominal(r, centros, porCentro),
                prefixo(r) + "relacao-nominal" + sufixo + "-" + r.competencia() + ".xlsx", false);
    }

    private static List<RelatorioTotais.Linha> centros(RelatorioTotais r, Integer centro) {
        List<RelatorioTotais.Linha> centros = r.centrosCusto().stream()
                .filter(l -> centro == null || centro.equals(l.codigo())).toList();
        if (centros.isEmpty()) {
            throw new NaoEncontradoException("Centro de custo na competência", centro == null ? r.competencia() : centro);
        }
        return centros;
    }

    private static Map<String, Object> detalhe(RelatorioTotais r, Integer centro, int quantidade) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("competencia", r.competencia().toString());
        d.put("centro", centro == null ? "todos" : centro.toString());
        d.put("arquivos", quantidade);
        d.put("previa", r.ehPrevia());
        return d;
    }

    private static String nome(RelatorioTotais r, String base, RelatorioTotais.Linha l) {
        return prefixo(r) + base + "-%03d-%s.pdf".formatted(l.codigo(), r.competencia());
    }

    private static String prefixo(RelatorioTotais r) {
        return r.ehPrevia() ? "PREVIA-" : "";
    }

    private static Documento documento(RelatorioTotais r, String base, Integer centro, Map<String, byte[]> arquivos) {
        if (centro != null) {
            Map.Entry<String, byte[]> unico = arquivos.entrySet().iterator().next();
            return new Documento(unico.getValue(), unico.getKey(), false);
        }
        try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            try (ZipOutputStream zip = new ZipOutputStream(saida, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, byte[]> a : arquivos.entrySet()) {
                    zip.putNextEntry(new ZipEntry(a.getKey()));
                    zip.write(a.getValue());
                    zip.closeEntry();
                }
            }
            return new Documento(saida.toByteArray(), prefixo(r) + base + "-" + r.competencia() + ".zip", true);
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao gerar ZIP", e);
        }
    }
}
