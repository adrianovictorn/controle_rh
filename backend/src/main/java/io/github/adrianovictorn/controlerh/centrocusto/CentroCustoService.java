package io.github.adrianovictorn.controlerh.centrocusto;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.common.NaoEncontradoException;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CentroCustoService {

    private final CentroCustoRepository repositorio;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<CentroCustoDto.Resposta> listar() {
        return repositorio.findAll(Sort.by("codigo")).stream().map(CentroCustoDto.Resposta::de).toList();
    }

    @Transactional(readOnly = true)
    public CentroCustoDto.Resposta buscar(Long id) {
        return CentroCustoDto.Resposta.de(obter(id));
    }

    @Transactional
    public CentroCustoDto.Resposta criar(CentroCustoDto.Requisicao req) {
        if (repositorio.findByCodigo(req.codigo()).isPresent()) {
            throw new RegraNegocioException("já existe centro de custo com o código " + req.codigo());
        }
        CentroCusto c = new CentroCusto(req.codigo(), req.descricao().strip());
        if (req.ativo() != null) {
            c.setAtivo(req.ativo());
        }
        repositorio.save(c);
        auditoria.registrar("CENTRO_CUSTO_CRIADO", "centro_custo", c.getId(), Map.of("codigo", c.getCodigo()));
        return CentroCustoDto.Resposta.de(c);
    }

    @Transactional
    public CentroCustoDto.Resposta atualizar(Long id, CentroCustoDto.Requisicao req) {
        CentroCusto c = obter(id);
        repositorio.findByCodigo(req.codigo()).filter(outro -> !outro.getId().equals(id)).ifPresent(outro -> {
            throw new RegraNegocioException("já existe centro de custo com o código " + req.codigo());
        });
        c.setCodigo(req.codigo());
        c.setDescricao(req.descricao().strip());
        if (req.ativo() != null) {
            c.setAtivo(req.ativo());
        }
        auditoria.registrar("CENTRO_CUSTO_ALTERADO", "centro_custo", c.getId(), Map.of("codigo", c.getCodigo()));
        return CentroCustoDto.Resposta.de(c);
    }

    CentroCusto obter(Long id) {
        return repositorio.findById(id).orElseThrow(() -> new NaoEncontradoException("Centro de custo", id));
    }
}
