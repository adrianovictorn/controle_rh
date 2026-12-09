package io.github.adrianovictorn.controlerh.relatorio;

import io.github.adrianovictorn.controlerh.common.ContaBancaria;
import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.StatusConciliacao;

import java.math.BigDecimal;

/**
 * Linha da relação nominal (restrita ao ADMIN). Dados pessoais: matrícula, nome, conta de crédito e valores; sem CPF.
 *
 * @param agenciaBanco agência, conta e dígito como vieram do retorno; nulos se não houver crédito no retorno
 * @param resultado    o que o banco informou; nulo se não houver crédito no retorno
 */
public record ServidorNominal(Integer codigoCentro, String matricula, String nome, String agenciaBanco,
                              String contaBanco, String digitoConta, BigDecimal provento, BigDecimal desconto,
                              BigDecimal liquido, BigDecimal valorRetorno, ResultadoOcorrencia resultado,
                              StatusConciliacao status) {

    /** Só o que o banco deu como pago; rejeitado e pendente não contam como creditado. */
    BigDecimal creditado() {
        return resultado == ResultadoOcorrencia.PAGO && valorRetorno != null ? valorRetorno : BigDecimal.ZERO;
    }

    String agencia() {
        return ContaBancaria.agencia(agenciaBanco);
    }

    /** Conta completa com dígito ({@code 0007430-6}). */
    String conta() {
        return ContaBancaria.conta(contaBanco, digitoConta);
    }

    @Override
    public String toString() {
        return "ServidorNominal[centro=" + codigoCentro + ", status=" + status + "]";
    }
}
