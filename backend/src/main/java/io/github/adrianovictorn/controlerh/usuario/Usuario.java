package io.github.adrianovictorn.controlerh.usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "usuario")
@Getter
@Setter
@NoArgsConstructor
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 60, unique = true)
    private String login;

    @Column(name = "senha_hash", nullable = false, length = 100)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Perfil perfil;

    @Column(nullable = false)
    private boolean ativo = true;

    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "ultimo_login_em")
    private Instant ultimoLoginEm;

    /** Tokens com {@code iat} anterior a esta data são recusados. */
    @Column(name = "credenciais_alteradas_em")
    private Instant credenciaisAlteradasEm;

    /** Enquanto verdadeiro, o usuário só pode trocar a própria senha. */
    @Column(name = "troca_senha_obrigatoria", nullable = false)
    private boolean trocaSenhaObrigatoria;

    /** Troca o hash da senha e invalida todos os tokens emitidos até agora. */
    public void definirSenha(String novoHash) {
        this.senhaHash = novoHash;
        this.credenciaisAlteradasEm = Instant.now();
    }

    /** Nunca expõe o hash da senha. */
    @Override
    public String toString() {
        return "Usuario[id=" + id + ", login=" + login + ", perfil=" + perfil + "]";
    }
}
