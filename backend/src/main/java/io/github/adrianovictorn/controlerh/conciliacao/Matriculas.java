package io.github.adrianovictorn.controlerh.conciliacao;

/**
 * Regras de matrícula. O retorno Bradesco grava a matrícula em 6 posições e descarta os dígitos à
 * esquerda de matrículas maiores (ex.: {@code 1888001} → {@code 888001}).
 */
public final class Matriculas {

    public static final int TAMANHO_BANCO = 6;

    private Matriculas() {
    }

    /** Forma como a matrícula aparece no arquivo do banco. Mesma regra da coluna gerada {@code servidor.matricula_banco}. */
    public static String paraBanco(String matricula) {
        String digitos = normalizar(matricula);
        if (digitos.length() >= TAMANHO_BANCO) {
            return digitos.substring(digitos.length() - TAMANHO_BANCO);
        }
        return "0".repeat(TAMANHO_BANCO - digitos.length()) + digitos;
    }

    /** Remove espaços e zeros à esquerda: {@code 009311} → {@code 9311}. */
    public static String normalizar(String matricula) {
        if (matricula == null || !matricula.strip().matches("\\d+")) {
            throw new IllegalArgumentException("matrícula deve conter apenas dígitos");
        }
        String semZeros = matricula.strip().replaceFirst("^0+(?=\\d)", "");
        return semZeros;
    }
}
