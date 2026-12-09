package io.github.adrianovictorn.controlerh.servidor;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCustoRepository;
import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.conciliacao.Matriculas;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class ServidorService {

    /** Não repete o CPF na mensagem. */
    static final String CPF_DUPLICADO = "o CPF informado já pertence a outro servidor";

    private final ServidorRepository repositorio;
    private final CentroCustoRepository centrosCusto;
    private final AuditoriaService auditoria;
    private final ConciliacaoService conciliacao;

    @Transactional(readOnly = true)
    public Page<ServidorDto.Resposta> pesquisar(Long centroCustoId, Boolean ativo, String busca, Pageable pageable) {
        String termo = busca == null || busca.isBlank() ? null : busca.strip();
        if (termo != null && termo.matches("\\d+")) {
            termo = Matriculas.normalizar(termo);
        }
        return repositorio.pesquisar(centroCustoId, ativo, termo, pageable).map(ServidorDto.Resposta::de);
    }

    @Transactional(readOnly = true)
    public ServidorDto.Resposta buscar(Long id) {
        return ServidorDto.Resposta.de(obter(id));
    }

    @Transactional
    public ServidorDto.Resposta criar(ServidorDto.Requisicao req) {
        String matricula = Matriculas.normalizar(req.matricula());
        if (repositorio.findByMatricula(matricula).isPresent()) {
            throw new RegraNegocioException("já existe servidor com a matrícula " + matricula);
        }
        Servidor s = new Servidor(matricula, req.nome().strip(), centroCusto(req.centroCustoId()));
        aplicar(s, req);
        if (s.getCpf() != null && repositorio.existsByCpf(s.getCpf())) {
            throw new RegraNegocioException(CPF_DUPLICADO);
        }
        repositorio.saveAndFlush(s);
        conciliacao.recalcularTodas(); // a nova matrícula pode resolver créditos "sem cadastro"
        auditoria.registrar("SERVIDOR_CRIADO", "servidor", s.getId(), Map.of("matricula", matricula));
        return ServidorDto.Resposta.de(s);
    }

    @Transactional
    public ServidorDto.Resposta atualizar(Long id, ServidorDto.Requisicao req) {
        Servidor s = obter(id);
        String matricula = Matriculas.normalizar(req.matricula());
        repositorio.findByMatricula(matricula).filter(outro -> !outro.getId().equals(id)).ifPresent(outro -> {
            throw new RegraNegocioException("já existe servidor com a matrícula " + matricula);
        });
        s.setMatricula(matricula);
        s.setNome(req.nome().strip());
        s.setCentroCusto(centroCusto(req.centroCustoId()));
        aplicar(s, req);
        if (s.getCpf() != null && repositorio.existsByCpfAndIdNot(s.getCpf(), id)) {
            throw new RegraNegocioException(CPF_DUPLICADO);
        }
        repositorio.saveAndFlush(s);
        conciliacao.recalcularTodas(); // matrícula, situação ou lotação podem ter mudado
        // Nunca registra o CPF na auditoria; só que ele foi informado.
        auditoria.registrar("SERVIDOR_ALTERADO", "servidor", s.getId(),
                Map.of("matricula", matricula, "cpfInformado", s.getCpf() != null));
        return ServidorDto.Resposta.de(s);
    }

    /**
     * CPF: na criação vale o que veio. Na edição, vazio mantém o atual (a tela só conhece o CPF mascarado)
     * e {@code removerCpf} apaga.
     */
    private static void aplicar(Servidor s, ServidorDto.Requisicao req) {
        boolean edicao = s.getId() != null;
        if (Boolean.TRUE.equals(req.removerCpf())) {
            s.setCpf(null);
        } else if (!edicao || (req.cpf() != null && !req.cpf().isBlank())) {
            s.setCpf(req.cpf());
        }
        s.setCargo(req.cargo());
        s.setCargoExercido(req.cargoExercido());
        s.setRegime(req.regime());
        if (req.ativo() != null) {
            s.setAtivo(req.ativo());
            if (req.ativo()) {
                s.setDesligadoEm(null); // reativado à mão: o desligamento confirmado deixa de valer
            }
        }
    }

    private Servidor obter(Long id) {
        return repositorio.findById(id).orElseThrow(() -> new NaoEncontradoException("Servidor", id));
    }

    private CentroCusto centroCusto(Long id) {
        return centrosCusto.findById(id).orElseThrow(() -> new NaoEncontradoException("Centro de custo", id));
    }
}
