package io.github.adrianovictorn.controlerh.ocorrencia;

import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tabela configurável que traduz o código de ocorrência do banco em PAGO / REJEITADO / PENDENTE.
 * {@code confirmado = false} indica código cadastrado por hipótese, ainda não conferido no manual do banco.
 */
@Entity
@Table(name = "codigo_ocorrencia")
@Getter
@Setter
@NoArgsConstructor
public class CodigoOcorrencia {

    @EmbeddedId
    private CodigoOcorrenciaId id;

    @Column(nullable = false, length = 200)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ResultadoOcorrencia resultado;

    @Column(nullable = false)
    private boolean confirmado;

    public CodigoOcorrencia(String banco, String codigo, String descricao, ResultadoOcorrencia resultado) {
        this.id = new CodigoOcorrenciaId(banco, codigo);
        this.descricao = descricao;
        this.resultado = resultado;
    }
}
