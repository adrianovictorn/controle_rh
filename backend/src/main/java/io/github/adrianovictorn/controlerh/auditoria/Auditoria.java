package io.github.adrianovictorn.controlerh.auditoria;

import io.github.adrianovictorn.controlerh.usuario.Usuario;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Trilha de auditoria (LGPD). O campo {@code detalhe} é JSON livre e nunca deve conter dados pessoais.
 */
@Entity
@Table(name = "auditoria")
@Getter
@Setter
@NoArgsConstructor
public class Auditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /** Login copiado no momento da ação, preservado mesmo se o usuário for renomeado. */
    @Column(length = 60)
    private String login;

    @Column(nullable = false, length = 40)
    private String acao;

    @Column(length = 40)
    private String entidade;

    @Column(name = "entidade_id", length = 40)
    private String entidadeId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String detalhe;

    @Column(length = 45)
    private String ip;

    @CreationTimestamp
    @Column(name = "registrado_em", nullable = false, updatable = false)
    private Instant registradoEm;
}
