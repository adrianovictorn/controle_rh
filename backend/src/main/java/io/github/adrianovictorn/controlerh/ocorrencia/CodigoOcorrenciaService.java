package io.github.adrianovictorn.controlerh.ocorrencia;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.cnab.DetalheRetorno;
import io.github.adrianovictorn.controlerh.common.RequisicaoInvalidaException;
import io.github.adrianovictorn.controlerh.conciliacao.ClassificadorOcorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.conciliacao.ResultadoOcorrencia;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetorno;
import io.github.adrianovictorn.controlerh.importacao.OcorrenciaRetornoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

@Service
@RequiredArgsConstructor
public class CodigoOcorrenciaService {

    private final CodigoOcorrenciaRepository codigos;
    private final OcorrenciaRetornoRepository ocorrencias;
    private final ConciliacaoService conciliacao;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<CodigoOcorrenciaDto.Resposta> listar(String banco) {
        return codigos.findByIdBanco(banco).stream()
                .sorted((a, b) -> a.getId().getCodigo().compareTo(b.getId().getCodigo()))
                .map(CodigoOcorrenciaDto.Resposta::de).toList();
    }

    /**
     * Cria ou altera um código e reclassifica os créditos já importados desse banco; as competências
     * afetadas têm a conciliação recalculada.
     */
    @Transactional
    public CodigoOcorrenciaDto.Alteracao salvar(String banco, String codigo, CodigoOcorrenciaDto.Requisicao req) {
        if (!banco.matches("\\d{3}") || !codigo.matches("[0-9A-Z]{2}")) {
            throw new RequisicaoInvalidaException("banco deve ter 3 dígitos e código 2 caracteres (0-9, A-Z)");
        }
        CodigoOcorrencia c = codigos.findById(new CodigoOcorrenciaId(banco, codigo))
                .orElseGet(() -> new CodigoOcorrencia(banco, codigo, req.descricao(), req.resultado()));
        c.setDescricao(req.descricao().strip());
        c.setResultado(req.resultado());
        c.setConfirmado(req.confirmado());
        codigos.saveAndFlush(c);

        ClassificadorOcorrencia classificador = codigos.classificador(banco);
        int reclassificados = 0;
        TreeSet<LocalDate> afetadas = new TreeSet<>();
        for (OcorrenciaRetorno o : ocorrencias.findDoBanco(banco)) {
            ResultadoOcorrencia novo = classificador.classificar(DetalheRetorno.separarCodigos(o.getCodigosOcorrencia()));
            if (novo != o.getResultado()) {
                o.setResultado(novo);
                reclassificados++;
                afetadas.add(o.getImportacao().getCompetencia());
            }
        }
        ocorrencias.flush();
        afetadas.forEach(conciliacao::recalcular);

        auditoria.registrar("CODIGO_OCORRENCIA_SALVO", "codigo_ocorrencia", banco + "/" + codigo,
                Map.of("resultado", req.resultado(), "creditosReclassificados", reclassificados));
        return new CodigoOcorrenciaDto.Alteracao(CodigoOcorrenciaDto.Resposta.de(c), reclassificados,
                afetadas.stream().map(YearMonth::from).toList());
    }
}
