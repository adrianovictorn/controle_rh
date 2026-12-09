package io.github.adrianovictorn.multibanco.conciliacao;

import java.util.List;
import java.util.Map;

/** Traduz códigos em resultado. Cada banco tem a sua tabela: o mesmo código pode ter outro sentido em outro banco. */
public final class ClassificadorOcorrencia {

    private final Map<String, Map<String, Resultado>> porBanco;

    /** @param porBanco banco → (código → resultado) */
    public ClassificadorOcorrencia(Map<String, Map<String, Resultado>> porBanco) {
        this.porBanco = Map.copyOf(porBanco);
    }

    /** Código ou banco desconhecido nunca vira PAGO: fica PENDENTE. */
    public Resultado classificar(String banco, List<String> codigos) {
        Map<String, Resultado> tabela = porBanco.getOrDefault(banco, Map.of());
        List<Resultado> r = codigos.stream().map(c -> tabela.getOrDefault(c, Resultado.PENDENTE)).toList();
        if (r.contains(Resultado.REJEITADO)) {
            return Resultado.REJEITADO;
        }
        return r.isEmpty() || r.contains(Resultado.PENDENTE) ? Resultado.PENDENTE : Resultado.PAGO;
    }
}
