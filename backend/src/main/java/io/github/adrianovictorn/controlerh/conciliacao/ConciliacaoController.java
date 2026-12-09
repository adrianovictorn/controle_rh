package io.github.adrianovictorn.controlerh.conciliacao;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/conciliacao")
@RequiredArgsConstructor
public class ConciliacaoController {

    private final ConciliacaoService servico;
    private final AuditoriaService auditoria;

    /**
     * Status de pagamento de cada servidor, com filtros por competência ({@code 2026-10}), centro de custo e status.
     * Agência e conta completas só para o ADMIN; o OPERADOR recebe a conta mascarada.
     */
    @GetMapping
    public ConciliacaoDto.Consulta consultar(
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia,
            @RequestParam(required = false) Long centroCustoId,
            @RequestParam(required = false) StatusConciliacao status,
            Authentication autenticacao) {
        boolean admin = autenticacao != null && autenticacao.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return servico.consultar(competencia, centroCustoId, status, admin);
    }

    /** Competências que já têm conciliação, da mais recente para a mais antiga. */
    @GetMapping("/competencias")
    public List<YearMonth> competencias() {
        return servico.competencias();
    }

    /** Recalcula após mudança no cadastro ou na tabela de códigos de ocorrência. */
    @PostMapping("/{competencia}/recalcular")
    public TotaisConciliacao recalcular(@PathVariable @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia) {
        TotaisConciliacao totais = servico.recalcular(competencia.atDay(1));
        auditoria.registrar("CONCILIACAO_RECALCULADA", "conciliacao", competencia,
                Map.of("itens", totais.total(), "divergencias", totais.divergentes()));
        return totais;
    }
}
