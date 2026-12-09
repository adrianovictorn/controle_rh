package io.github.adrianovictorn.controlerh.servidor;

import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.common.Mascaramento;
import io.github.adrianovictorn.controlerh.conciliacao.Matriculas;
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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "servidor")
@Getter
@Setter
@NoArgsConstructor
public class Servidor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Matrícula do sistema de folha, sem zeros à esquerda. */
    @Column(nullable = false, length = 10, unique = true)
    private String matricula;

    /** Coluna gerada pelo banco: como a matrícula aparece no arquivo de retorno (6 dígitos). */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "matricula_banco", length = 6, insertable = false, updatable = false)
    private String matriculaBanco;

    @Column(nullable = false, length = 120)
    private String nome;

    /** PII, opcional. Somente dígitos. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 11, unique = true)
    private String cpf;

    @Column(length = 120)
    private String cargo;

    @Column(name = "cargo_exercido", length = 120)
    private String cargoExercido;

    @Column(length = 60)
    private String regime;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "centro_custo_id", nullable = false)
    private CentroCusto centroCusto;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Primeira competência fora da folha, quando o desligamento foi confirmado pelo ADMIN. Implica inativo. */
    @Column(name = "desligado_em")
    private LocalDate desligadoEm;

    /** "Manter ativo": ausências na folha até esta competência já foram vistas e não são mais sinalizadas. */
    @Column(name = "ausencia_ignorada_ate")
    private LocalDate ausenciaIgnoradaAte;

    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @UpdateTimestamp
    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    public Servidor(String matricula, String nome, CentroCusto centroCusto) {
        setMatricula(matricula);
        this.nome = nome;
        this.centroCusto = centroCusto;
    }

    public void setMatricula(String matricula) {
        this.matricula = Matriculas.normalizar(matricula);
    }

    public void setCpf(String cpf) {
        this.cpf = cpf == null || cpf.isBlank() ? null : cpf.replaceAll("\\D", "");
    }

    @Override
    public String toString() {
        return "Servidor[id=" + id + ", matricula=" + matricula + ", cpf=" + Mascaramento.cpf(cpf) + "]";
    }
}
