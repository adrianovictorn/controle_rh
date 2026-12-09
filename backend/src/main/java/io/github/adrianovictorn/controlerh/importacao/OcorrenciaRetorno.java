package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.common.Mascaramento;
import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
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
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;

/**
 * Um crédito lido do arquivo de retorno. Agência, conta e nome são PII.
 */
@Entity
@Table(name = "ocorrencia_retorno")
@Getter
@Setter
@NoArgsConstructor
public class OcorrenciaRetorno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "importacao_id", nullable = false)
    private Importacao importacao;

    @Column(nullable = false)
    private int sequencial;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "matricula_banco", nullable = false, length = 6)
    private String matriculaBanco;

    /** Nulo quando a matrícula não existe no cadastro (divergência SEM_CADASTRO). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "servidor_id")
    private Servidor servidor;

    @Column(name = "nome_favorecido", nullable = false, length = 38)
    private String nomeFavorecido;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 5)
    private String agencia;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "razao_conta", nullable = false, length = 5)
    private String razaoConta;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 7)
    private String conta;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "digito_conta", nullable = false, length = 1)
    private String digitoConta;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "codigo_lancamento", nullable = false, length = 3)
    private String codigoLancamento;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "codigos_ocorrencia", nullable = false, length = 8)
    private String codigosOcorrencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ResultadoOcorrencia resultado;

    public String contaMascarada() {
        return Mascaramento.conta(conta, digitoConta);
    }

    @Override
    public String toString() {
        return "OcorrenciaRetorno[id=" + id + ", matriculaBanco=" + matriculaBanco
                + ", conta=" + contaMascarada() + ", valor=" + valor + ", resultado=" + resultado + "]";
    }
}
