package io.github.adrianovictorn.multibanco.modelo;

/** Como o arquivo identifica o servidor. Cada leitor decide o que o campo do seu layout significa. */
public record Identificador(Tipo tipo, String valor) {

    public enum Tipo {
        /** Matrícula inteira, sem zeros à esquerda. */
        MATRICULA,
        /** Últimos N dígitos da matrícula, com zeros à esquerda; N é o tamanho do valor. */
        MATRICULA_TRUNCADA,
        /** 11 dígitos. Uma pessoa pode ter mais de uma matrícula. */
        CPF
    }

    public Identificador {
        if (valor == null || !valor.matches("[0-9]+")) {
            throw new IllegalArgumentException("identificador deve conter apenas dígitos");
        }
        if (tipo == Tipo.CPF && valor.length() != 11) {
            throw new IllegalArgumentException("CPF deve ter 11 dígitos");
        }
        if (tipo == Tipo.MATRICULA) {
            valor = semZeros(valor);
        }
    }

    public static Identificador matricula(String valor) {
        return new Identificador(Tipo.MATRICULA, valor);
    }

    public static Identificador truncada(String valor) {
        return new Identificador(Tipo.MATRICULA_TRUNCADA, valor);
    }

    public static Identificador cpf(String valor) {
        return new Identificador(Tipo.CPF, valor);
    }

    /** Indica se uma matrícula do cadastro corresponde a este identificador. */
    public boolean correspondeMatricula(String matricula) {
        String limpa = semZeros(matricula);
        return switch (tipo) {
            case MATRICULA -> valor.equals(limpa);
            case MATRICULA_TRUNCADA -> ("0".repeat(valor.length()) + limpa).endsWith(valor);
            case CPF -> false;
        };
    }

    private static String semZeros(String matricula) {
        return matricula.replaceFirst("^0+(?=[0-9])", "");
    }

    /** Não expõe o valor (CPF é dado pessoal). */
    @Override
    public String toString() {
        return "Identificador[" + tipo + "]";
    }
}
