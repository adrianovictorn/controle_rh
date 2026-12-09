package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RelatorioService {

    public enum Formato {
        XLSX, PDF
    }

    private final RelatorioRepository repositorio;
    private final RelatorioExcel excel;
    private final RelatorioPdf pdf;
    private final AuditoriaService auditoria;

    @Value("${app.relatorio.entidade:}")
    private String entidade;

    public record Arquivo(byte[] conteudo, boolean previa) {
    }

    @Transactional(readOnly = true)
    public RelatorioTotais totaisPorCentroCusto(YearMonth competencia) {
        List<AgregadoStatus> agregados = repositorio.agregarPorCentroCustoEStatus(competencia.atDay(1));
        if (agregados.isEmpty()) {
            throw new NaoEncontradoException("Conciliação da competência", competencia);
        }
        Map<Long, RelatorioTotais.Linha> porCentro = new LinkedHashMap<>();
        RelatorioTotais.Linha semCentro = null;
        for (AgregadoStatus a : agregados) {
            RelatorioTotais.Linha parcial = linha(a);
            if (a.centroCustoId() == null) {
                semCentro = semCentro == null ? parcial : semCentro.somar(parcial);
            } else {
                porCentro.merge(a.centroCustoId(), parcial, RelatorioTotais.Linha::somar);
            }
        }
        List<RelatorioTotais.Linha> centros = porCentro.values().stream()
                .sorted(Comparator.comparing(RelatorioTotais.Linha::codigo)).toList();
        RelatorioTotais.Linha total = RelatorioTotais.Linha.vazia(null, "TOTAL");
        for (RelatorioTotais.Linha l : centros) {
            total = total.somar(l);
        }
        if (semCentro != null) {
            total = total.somar(semCentro);
        }
        RelatorioTotais.Conferencia conferencia = conferencia(competencia, total);
        return new RelatorioTotais(entidade == null || entidade.isBlank() ? null : entidade.strip(), competencia,
                Instant.now(), centros, semCentro, total, conferencia, divergencias(competencia),
                impedimentos(total, conferencia));
    }

    /** Rejeitados não impedem: são um resultado definitivo do banco e têm coluna própria. */
    private static List<String> impedimentos(RelatorioTotais.Linha total, RelatorioTotais.Conferencia c) {
        List<String> motivos = new ArrayList<>();
        if (c.valorFolha().signum() == 0) {
            motivos.add("folha não importada");
        }
        if (total.pendentes() > 0) {
            motivos.add(Formatos.inteiro(total.pendentes()) + " pendente(s)");
        }
        if (total.divergentes() > 0) {
            motivos.add(Formatos.inteiro(total.divergentes()) + " divergente(s)");
        }
        if (c.valorForaDaConciliacao().signum() != 0) {
            motivos.add(Formatos.moeda(c.valorForaDaConciliacao()) + " da folha fora da conciliação");
        }
        return motivos;
    }

    private RelatorioTotais.Conferencia conferencia(YearMonth competencia, RelatorioTotais.Linha total) {
        BigDecimal folha = zeroSeNulo(repositorio.totalDaFolha(competencia.atDay(1)));
        AgregadoCreditados creditados = repositorio.creditados(competencia.atDay(1));
        BigDecimal creditado = zeroSeNulo(creditados.soma());
        return new RelatorioTotais.Conferencia(folha, creditados.quantidade().intValue(), creditado,
                creditado.subtract(folha), folha.subtract(total.valorPrevisto()));
    }

    private List<RelatorioTotais.Divergencia> divergencias(YearMonth competencia) {
        return repositorio.agregarPorMotivo(competencia.atDay(1)).stream()
                .sorted(Comparator.comparing(AgregadoMotivo::motivo))
                .map(a -> new RelatorioTotais.Divergencia(a.motivo(), a.quantidade().intValue(),
                        zeroSeNulo(a.somaPrevisto()), zeroSeNulo(a.somaRetorno())))
                .toList();
    }

    /** Gera o arquivo em memória e registra a exportação na auditoria. */
    @Transactional
    public Arquivo exportar(YearMonth competencia, Formato formato) {
        RelatorioTotais relatorio = totaisPorCentroCusto(competencia);
        byte[] arquivo = formato == Formato.XLSX ? excel.gerar(relatorio) : pdf.gerar(relatorio);
        auditoria.registrar("RELATORIO_EXPORTADO", "relatorio", "totais-centro-custo",
                Map.of("competencia", competencia.toString(), "formato", formato.name(), "previa", relatorio.ehPrevia()));
        return new Arquivo(arquivo, relatorio.ehPrevia());
    }

    private static RelatorioTotais.Linha linha(AgregadoStatus a) {
        int qtd = a.quantidade().intValue();
        BigDecimal retorno = zeroSeNulo(a.somaRetorno());
        BigDecimal referencia = zeroSeNulo(a.somaReferencia());
        RelatorioTotais.Linha l = RelatorioTotais.Linha.vazia(a.codigo(),
                a.centroCustoId() == null ? "Créditos sem servidor cadastrado" : a.descricao());
        RelatorioTotais.Linha parcial = switch (Objects.requireNonNull(a.status())) {
            case PAGO -> new RelatorioTotais.Linha(l.codigo(), l.descricao(), qtd, qtd, retorno, 0, BigDecimal.ZERO,
                    0, BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO);
            case REJEITADO -> new RelatorioTotais.Linha(l.codigo(), l.descricao(), qtd, 0, BigDecimal.ZERO, qtd, retorno,
                    0, BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO);
            case PENDENTE -> new RelatorioTotais.Linha(l.codigo(), l.descricao(), qtd, 0, BigDecimal.ZERO, 0,
                    BigDecimal.ZERO, qtd, referencia, 0, BigDecimal.ZERO, BigDecimal.ZERO);
            case DIVERGENTE -> new RelatorioTotais.Linha(l.codigo(), l.descricao(), qtd, 0, BigDecimal.ZERO, 0,
                    BigDecimal.ZERO, 0, BigDecimal.ZERO, qtd, referencia, BigDecimal.ZERO);
        };
        // O valor previsto (folha) é somado em todos os status.
        return new RelatorioTotais.Linha(parcial.codigo(), parcial.descricao(), parcial.registros(), parcial.pagos(),
                parcial.valorPago(), parcial.rejeitados(), parcial.valorRejeitado(), parcial.pendentes(),
                parcial.valorPendente(), parcial.divergentes(), parcial.valorDivergente(), zeroSeNulo(a.somaPrevisto()));
    }

    private static BigDecimal zeroSeNulo(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
