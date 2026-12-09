package io.github.adrianovictorn.controlerh.cnab;

import io.github.adrianovictorn.controlerh.common.Mascaramento;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Detalhe (tipo 1) do retorno: um crédito para um servidor.
 *
 * @param linha             linha física no arquivo (1-based)
 * @param sequencial        sequencial do registro (pos. 195-200)
 * @param matriculaBanco    matrícula com 6 dígitos, como gravada pelo banco (pode estar truncada)
 * @param codigosOcorrencia pos. 143-150 cruas (até 4 códigos de 2 posições)
 */
public record DetalheRetorno(
        int linha,
        int sequencial,
        String agencia,
        String razaoConta,
        String conta,
        String digitoConta,
        String nomeFavorecido,
        String matriculaBanco,
        BigDecimal valor,
        String codigoLancamento,
        String codigosOcorrencia) {

    /**
     * Códigos de ocorrência informados, sem brancos. O {@code 00} só é mantido quando não há
     * outro código, pois nas demais posições ele é apenas preenchimento.
     */
    public List<String> codigos() {
        return separarCodigos(codigosOcorrencia);
    }

    /** Separa o campo cru de ocorrências (pos. 143-150) com as mesmas regras de {@link #codigos()}. */
    public static List<String> separarCodigos(String codigosOcorrencia) {
        List<String> codigos = new ArrayList<>();
        String bruto = codigosOcorrencia == null ? "" : codigosOcorrencia;
        for (int i = 0; i + 2 <= bruto.length(); i += 2) {
            String codigo = bruto.substring(i, i + 2);
            if (!codigo.isBlank()) {
                codigos.add(codigo.strip());
            }
        }
        List<String> significativos = codigos.stream().filter(c -> !"00".equals(c)).distinct().toList();
        if (!significativos.isEmpty()) {
            return significativos;
        }
        return codigos.isEmpty() ? List.of() : List.of("00");
    }

    /** Nunca expõe agência, conta ou nome (os registros vão parar em logs e mensagens de erro). */
    @Override
    public String toString() {
        return "DetalheRetorno[linha=" + linha + ", matriculaBanco=" + matriculaBanco
                + ", conta=" + Mascaramento.conta(conta, digitoConta)
                + ", valor=" + valor + ", ocorrencias=" + codigos() + "]";
    }
}
