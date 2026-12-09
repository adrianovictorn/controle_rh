package io.github.adrianovictorn.controlerh.centrocusto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "centro_custo")
@Getter
@Setter
@NoArgsConstructor
public class CentroCusto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Código do sistema de folha (ex.: 58 - FUNDEB 30% FUNDAMENTAL I). */
    @Column(nullable = false, unique = true)
    private Integer codigo;

    @Column(nullable = false, length = 120)
    private String descricao;

    @Column(nullable = false)
    private boolean ativo = true;

    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @UpdateTimestamp
    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    public CentroCusto(Integer codigo, String descricao) {
        this.codigo = codigo;
        this.descricao = descricao;
    }
}
