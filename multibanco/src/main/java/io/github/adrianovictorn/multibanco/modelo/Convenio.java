package io.github.adrianovictorn.multibanco.modelo;

/** Contrato da prefeitura com um banco. É a unidade da conciliação: cada convênio tem seus próprios retornos. */
public record Convenio(String banco, String codigoEmpresa) {
}
