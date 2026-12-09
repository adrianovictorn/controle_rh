package io.github.adrianovictorn.controlerh;

import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCustoRepository;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.servidor.ServidorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Regressão do achado ALTO da revisão LGPD: violações de constraint não podem levar valores de colunas
 * (CPF, conta, nome) para o log. O PostgreSQL inclui esses valores no DETAIL do erro.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class LogSemDadosPessoaisTest {

    private static final String CPF_FICTICIO = "52998224725";

    @Autowired CentroCustoRepository centros;
    @Autowired ServidorRepository servidores;

    @Test
    void cpfDuplicadoNaoApareceNoLog(CapturedOutput saida) {
        CentroCusto cc = centros.save(new CentroCusto(990, "CC LOG"));
        Servidor a = new Servidor("99001", "SERVIDOR LOG A", cc);
        a.setCpf(CPF_FICTICIO);
        servidores.saveAndFlush(a);
        Servidor b = new Servidor("99002", "SERVIDOR LOG B", cc);
        b.setCpf(CPF_FICTICIO);

        assertThatThrownBy(() -> servidores.saveAndFlush(b)).isInstanceOf(DataIntegrityViolationException.class);

        assertThat(saida.getAll()).contains("uk_servidor_cpf").doesNotContain(CPF_FICTICIO);
    }

    @Test
    void linhaRecusadaPorCheckNaoApareceNoLog(CapturedOutput saida) {
        CentroCusto cc = centros.save(new CentroCusto(991, "CC LOG 2"));
        Servidor s = new Servidor("99003", "NOME QUE NAO PODE VAZAR", cc);
        s.setCpf("123"); // viola ck_servidor_cpf

        assertThatThrownBy(() -> servidores.saveAndFlush(s)).isInstanceOf(DataIntegrityViolationException.class);

        assertThat(saida.getAll()).contains("ck_servidor_cpf").doesNotContain("NOME QUE NAO PODE VAZAR");
    }
}
