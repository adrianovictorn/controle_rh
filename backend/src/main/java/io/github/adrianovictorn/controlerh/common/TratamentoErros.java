package io.github.adrianovictorn.controlerh.common;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.auth.MuitasTentativasException;
import io.github.adrianovictorn.controlerh.cnab.ArquivoCnabInvalidoException;
import io.github.adrianovictorn.controlerh.folha.ResumoFolhaInvalidoException;
import io.github.adrianovictorn.controlerh.importacao.ArquivoJaImportadoException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;

/**
 * Converte exceções em respostas RFC 9457 (ProblemDetail). Erros inesperados nunca expõem detalhes internos.
 * Validação (400) e upload acima do limite (413) já são tratados pela classe base.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class TratamentoErros extends ResponseEntityExceptionHandler {

    private final AuditoriaService auditoria;

    @ExceptionHandler(NaoEncontradoException.class)
    ProblemDetail naoEncontrado(NaoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "Não encontrado", e.getMessage());
    }

    @ExceptionHandler({ArquivoCnabInvalidoException.class, ResumoFolhaInvalidoException.class})
    ProblemDetail arquivoInvalido(RuntimeException e) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Arquivo recusado", e.getMessage());
    }

    /** A transação da importação já foi desfeita aqui: a auditoria é gravada em transação própria. */
    @ExceptionHandler(ArquivoJaImportadoException.class)
    ProblemDetail jaImportado(ArquivoJaImportadoException e) {
        auditoria.registrar("IMPORTACAO_DUPLICADA", "importacao", e.getImportacaoId(), Map.of());
        ProblemDetail p = problema(HttpStatus.CONFLICT, "Arquivo já importado", e.getMessage());
        p.setProperty("importacaoId", e.getImportacaoId());
        return p;
    }

    @ExceptionHandler(RegraNegocioException.class)
    ProblemDetail regraNegocio(RegraNegocioException e) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Operação não permitida", e.getMessage());
    }

    @ExceptionHandler(RequisicaoInvalidaException.class)
    ProblemDetail requisicaoInvalida(RequisicaoInvalidaException e) {
        return problema(HttpStatus.BAD_REQUEST, "Requisição inválida", e.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail credenciais(BadCredentialsException e) {
        return problema(HttpStatus.UNAUTHORIZED, "Não autenticado", e.getMessage());
    }

    @ExceptionHandler(MuitasTentativasException.class)
    ProblemDetail muitasTentativas(MuitasTentativasException e) {
        return problema(HttpStatus.TOO_MANY_REQUESTS, "Login bloqueado", e.getMessage());
    }

    /** A mensagem pode vir de bibliotecas (ex.: "For input string: ..."): o cliente recebe texto fixo. */
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail argumentoInvalido(IllegalArgumentException e) {
        log.debug("Argumento inválido: {}", e.getClass().getSimpleName());
        return problema(HttpStatus.BAD_REQUEST, "Requisição inválida", "um ou mais parâmetros são inválidos");
    }

    /**
     * O driver está configurado para omitir o DETAIL do PostgreSQL (que traz valores de colunas); mesmo assim,
     * só o tipo da causa vai para o log e o cliente recebe texto fixo.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integridade(DataIntegrityViolationException e) {
        log.warn("Violação de integridade: {}", e.getMostSpecificCause().getClass().getSimpleName());
        return problema(HttpStatus.CONFLICT, "Conflito",
                "a operação viola uma regra de unicidade ou integridade (ex.: código ou matrícula já cadastrados)");
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }
}
