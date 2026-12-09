package io.github.adrianovictorn.multibanco.leitura;

import io.github.adrianovictorn.multibanco.modelo.Identificador;

import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * O que varia entre bancos no CNAB 240 de pagamento.
 *
 * @param banco           código de 3 dígitos
 * @param servicosAceitos tipo de serviço do header de lote (pos. 10-11); 30 = pagamento de salários
 * @param seuNumero       interpreta o "seu número" (segmento A, pos. 74-93). O conteúdo é escolha de quem gera a
 *                        remessa: confirme num arquivo real antes de tratá-lo como matrícula
 */
public record PerfilCnab240(String banco, Set<String> servicosAceitos,
                            Function<String, Optional<Identificador>> seuNumero) {

    public PerfilCnab240 {
        servicosAceitos = Set.copyOf(servicosAceitos);
    }

    /** "Seu número" contém a matrícula inteira. */
    public static PerfilCnab240 comMatricula(String banco) {
        return new PerfilCnab240(banco, Set.of("30"), s -> s.strip().matches("[0-9]+")
                ? Optional.of(Identificador.matricula(s.strip())) : Optional.empty());
    }

    /** "Seu número" não identifica o servidor; usa apenas o CPF do segmento B. */
    public static PerfilCnab240 somenteCpf(String banco) {
        return new PerfilCnab240(banco, Set.of("30"), s -> Optional.empty());
    }
}
