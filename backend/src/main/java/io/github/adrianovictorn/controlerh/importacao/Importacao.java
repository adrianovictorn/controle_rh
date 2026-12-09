package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.usuario.Usuario;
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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Histórico de importações: quem importou, quando, quantos registros e quantas divergências.
 */
@Entity
@Table(name = "importacao")
@Getter
@Setter
@NoArgsConstructor
public class Importacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoImportacao tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusImportacao status;

    @Column(name = "nome_arquivo", nullable = false, length = 255)
    private String nomeArquivo;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "hash_sha256", nullable = false, length = 64)
    private String hashSha256;

    /** Sempre o dia 1 do mês. Nula apenas em importação REJEITADA cujo arquivo nem pôde ser lido. */
    @Column
    private LocalDate competencia;

    @Column(name = "data_credito")
    private LocalDate dataCredito;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 3)
    private String banco;

    @Column(name = "codigo_empresa", length = 10)
    private String codigoEmpresa;

    /** Regime do resumo da folha (ex.: "14 - Efetivo Professores"); nulo no retorno bancário. */
    @Column(length = 60)
    private String regime;

    @Column(name = "excluida_em")
    private Instant excluidaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "excluida_por")
    private Usuario excluidaPor;

    @Column(name = "total_registros", nullable = false)
    private int totalRegistros;

    @Column(name = "valor_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorTotal = BigDecimal.ZERO;

    @Column(name = "qtd_pagos", nullable = false)
    private int qtdPagos;

    @Column(name = "qtd_rejeitados", nullable = false)
    private int qtdRejeitados;

    @Column(name = "qtd_pendentes", nullable = false)
    private int qtdPendentes;

    @Column(name = "qtd_divergencias", nullable = false)
    private int qtdDivergencias;

    @Column(name = "mensagem_erro", columnDefinition = "text")
    private String mensagemErro;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @CreationTimestamp
    @Column(name = "importado_em", nullable = false, updatable = false)
    private Instant importadoEm;

    public void setCompetencia(LocalDate competencia) {
        this.competencia = competencia == null ? null : competencia.withDayOfMonth(1);
    }
}
