package io.github.adrianovictorn.controlerh.relatorio;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequestMapping("/api/relatorios")
@RequiredArgsConstructor
public class RelatorioController {

    static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    static final MediaType ZIP = MediaType.parseMediaType("application/zip");

    private final RelatorioService servico;
    private final RelatorioCentroService centros;

    /** Totais pagos e rejeitados por centro de custo, para exibir na tela. */
    @GetMapping("/totais")
    public RelatorioTotais totais(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia) {
        return servico.totaisPorCentroCusto(competencia);
    }

    @GetMapping("/totais/xlsx")
    public ResponseEntity<byte[]> excel(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia) {
        return arquivo(servico.exportar(competencia, RelatorioService.Formato.XLSX), XLSX,
                "totais-centro-custo-" + competencia + ".xlsx");
    }

    @GetMapping("/totais/pdf")
    public ResponseEntity<byte[]> pdf(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia) {
        return arquivo(servico.exportar(competencia, RelatorioService.Formato.PDF), MediaType.APPLICATION_PDF,
                "totais-centro-custo-" + competencia + ".pdf");
    }

    /** Um PDF do centro informado ou, sem {@code centro}, um ZIP com um PDF de cada. Só totais. */
    @GetMapping("/centros")
    public ResponseEntity<byte[]> individual(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia,
                                             @RequestParam(required = false) Integer centro) {
        return documento(centros.individual(competencia, centro));
    }

    /** Relação nominal: dados pessoais, restrita ao ADMIN em SegurancaConfig. */
    @GetMapping("/nominal")
    public ResponseEntity<byte[]> nominal(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia,
                                          @RequestParam(required = false) Integer centro) {
        return documento(centros.nominal(competencia, centro));
    }

    /** Relação nominal em Excel, com agência e conta: dados pessoais, restrita ao ADMIN em SegurancaConfig. */
    @GetMapping("/nominal/xlsx")
    public ResponseEntity<byte[]> nominalExcel(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia,
                                               @RequestParam(required = false) Integer centro) {
        RelatorioCentroService.Documento d = centros.nominalExcel(competencia, centro);
        return download(d.conteudo(), XLSX, d.nome());
    }

    private static ResponseEntity<byte[]> documento(RelatorioCentroService.Documento d) {
        return download(d.conteudo(), d.zip() ? ZIP : MediaType.APPLICATION_PDF, d.nome());
    }

    private static ResponseEntity<byte[]> arquivo(RelatorioService.Arquivo arquivo, MediaType tipo, String nome) {
        return download(arquivo.conteudo(), tipo, arquivo.previa() ? "PREVIA-" + nome : nome);
    }

    /** Download sem cache: o arquivo não fica guardado em proxies nem no cache do navegador. */
    private static ResponseEntity<byte[]> download(byte[] conteudo, MediaType tipo, String nome) {
        return ResponseEntity.ok()
                .contentType(tipo)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(conteudo);
    }
}
