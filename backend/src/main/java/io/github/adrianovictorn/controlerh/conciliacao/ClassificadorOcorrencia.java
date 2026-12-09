package io.github.adrianovictorn.controlerh.conciliacao;

import java.util.List;
import java.util.Map;

/**
 * Traduz os códigos de ocorrência do retorno em um resultado (PAGO / REJEITADO / PENDENTE),
 * a partir da tabela {@code codigo_ocorrencia}.
 *
 * <p>Regras: qualquer código REJEITADO → REJEITADO; senão, qualquer código PENDENTE ou
 * desconhecido → PENDENTE; senão, PAGO. Sem nenhum código informado → PENDENTE.
 */
public final class ClassificadorOcorrencia {

    private final Map<String, ResultadoOcorrencia> tabela;

    /** @param tabela código de 2 posições → resultado */
    public ClassificadorOcorrencia(Map<String, ResultadoOcorrencia> tabela) {
        this.tabela = Map.copyOf(tabela);
    }

    /** Tabela mínima confirmada pelos arquivos analisados: apenas {@code 00} = PAGO. */
    public static ClassificadorOcorrencia padraoBradesco() {
        return new ClassificadorOcorrencia(Map.of("00", ResultadoOcorrencia.PAGO));
    }

    public ResultadoOcorrencia classificar(List<String> codigos) {
        if (codigos.isEmpty()) {
            return ResultadoOcorrencia.PENDENTE;
        }
        boolean pendente = false;
        for (String codigo : codigos) {
            ResultadoOcorrencia resultado = tabela.get(codigo);
            if (resultado == ResultadoOcorrencia.REJEITADO) {
                return ResultadoOcorrencia.REJEITADO;
            }
            if (resultado == null || resultado == ResultadoOcorrencia.PENDENTE) {
                pendente = true;
            }
        }
        return pendente ? ResultadoOcorrencia.PENDENTE : ResultadoOcorrencia.PAGO;
    }

    /** Códigos que não constam na tabela, para alertar o ADMIN. */
    public List<String> desconhecidos(List<String> codigos) {
        return codigos.stream().filter(c -> !tabela.containsKey(c)).distinct().toList();
    }
}
