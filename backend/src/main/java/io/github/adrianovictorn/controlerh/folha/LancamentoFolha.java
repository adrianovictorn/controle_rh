package io.github.adrianovictorn.controlerh.folha;

import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.importacao.Importacao;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Linha do resumo por centro de custo: o que o servidor deveria receber na competência.
 * O centro de custo fica gravado aqui porque a lotação do servidor pode mudar entre competências.
 */
@Entity
@Table(name = "lancamento_folha")
@Getter
@Setter
@NoArgsConstructor
public class LancamentoFolha {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "importacao_id", nullable = false)
    private Importacao importacao;

    @Column(nullable = false)
    private LocalDate competencia;

    @Column(name = "numero_folha", nullable = false)
    private int numeroFolha = 1;

    @Column(name = "tipo_folha", nullable = false, length = 30)
    private String tipoFolha;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "servidor_id", nullable = false)
    private Servidor servidor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "centro_custo_id", nullable = false)
    private CentroCusto centroCusto;

    @Column(length = 60)
    private String regime;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal provento;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal desconto;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal liquido;

    public void setCompetencia(LocalDate competencia) {
        this.competencia = competencia == null ? null : competencia.withDayOfMonth(1);
    }
}
