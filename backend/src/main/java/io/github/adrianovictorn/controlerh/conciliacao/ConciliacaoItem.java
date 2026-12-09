package io.github.adrianovictorn.controlerh.conciliacao;

import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolha;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetorno;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Resultado persistido da conciliação ({@link ItemConciliacao}) de uma competência.
 * Recalculado por inteiro a cada importação da competência.
 */
@Entity
@Table(name = "conciliacao_item")
@Getter
@Setter
@NoArgsConstructor
public class ConciliacaoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate competencia;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "matricula_banco", nullable = false, length = 6)
    private String matriculaBanco;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "servidor_id")
    private Servidor servidor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "centro_custo_id")
    private CentroCusto centroCusto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lancamento_folha_id")
    private LancamentoFolha lancamentoFolha;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ocorrencia_retorno_id")
    private OcorrenciaRetorno ocorrenciaRetorno;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatusConciliacao status;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private MotivoDivergencia motivo;

    @Column(name = "alerta_nome", nullable = false)
    private boolean alertaNome;

    @Column(name = "valor_previsto", precision = 15, scale = 2)
    private BigDecimal valorPrevisto;

    @Column(name = "valor_retorno", precision = 15, scale = 2)
    private BigDecimal valorRetorno;

    @UpdateTimestamp
    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    public void setCompetencia(LocalDate competencia) {
        this.competencia = competencia == null ? null : competencia.withDayOfMonth(1);
    }
}
