package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.common.RequisicaoInvalidaException;
import io.github.adrianovictorn.controlerh.folha.ImportacaoResumoService;
import io.github.adrianovictorn.controlerh.folha.ResultadoImportacaoResumo;
import io.github.adrianovictorn.controlerh.usuario.UsuarioLogado;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.YearMonth;

/**
 * Upload dos arquivos e histórico de importações. O conteúdo enviado é processado em memória e nunca
 * gravado em disco; só o hash fica guardado.
 */
@RestController
@RequestMapping("/api/importacoes")
@RequiredArgsConstructor
public class ImportacaoController {

    private final ImportacaoResumoService resumos;
    private final ImportacaoRetornoService retornos;
    private final ImportacaoRepository importacoes;
    private final ExclusaoImportacaoService exclusoes;
    private final UsuarioLogado usuarioLogado;

    @PostMapping(path = "/resumo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResultadoImportacaoResumo importarResumo(@RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        return resumos.importar(nome(arquivo), conteudo(arquivo), usuarioLogado.id().orElse(null));
    }

    /**
     * @param competencia opcional, formato {@code 2026-10}; se omitida, usa o mês da data do crédito do arquivo
     */
    @PostMapping(path = "/retorno", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResultadoImportacaoRetorno importarRetorno(
            @RequestPart("arquivo") MultipartFile arquivo,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia) throws IOException {
        return retornos.importar(nome(arquivo), conteudo(arquivo), competencia, usuarioLogado.id().orElse(null));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Page<ImportacaoDto.Historico> historico(@PageableDefault(size = 20) Pageable pageable) {
        return importacoes.findAllByOrderByImportadoEmDescIdDesc(pageable).map(ImportacaoDto.Historico::de);
    }

    /** Exclui uma importação feita por engano (ADMIN, pela regra de DELETE em SegurancaConfig). */
    @DeleteMapping("/{id}")
    public ImportacaoDto.Historico excluir(@PathVariable Long id) {
        return exclusoes.excluir(id, usuarioLogado.id().orElse(null));
    }

    private static byte[] conteudo(MultipartFile arquivo) throws IOException {
        if (arquivo.isEmpty()) {
            throw new RequisicaoInvalidaException("arquivo vazio");
        }
        return arquivo.getBytes();
    }

    /** Só o nome do arquivo, sem caminho enviado pelo navegador. */
    private static String nome(MultipartFile arquivo) {
        String original = StringUtils.getFilename(StringUtils.cleanPath(
                arquivo.getOriginalFilename() == null ? "arquivo" : arquivo.getOriginalFilename()));
        String nome = original == null || original.isBlank() ? "arquivo" : original;
        return nome.length() > 255 ? nome.substring(nome.length() - 255) : nome;
    }
}
