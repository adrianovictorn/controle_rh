package io.github.adrianovictorn.controlerh.importacao;

import io.github.adrianovictorn.controlerh.common.Bancos;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.cnab.ArquivoCnabInvalidoException;
import io.github.adrianovictorn.controlerh.cnab.ArquivoRetorno;
import io.github.adrianovictorn.controlerh.cnab.DetalheRetorno;
import io.github.adrianovictorn.controlerh.cnab.RetornoBradescoCnab200Parser;
import io.github.adrianovictorn.controlerh.common.Hashes;
import io.github.adrianovictorn.controlerh.common.RegraNegocioException;
import io.github.adrianovictorn.controlerh.folha.LancamentoFolhaRepository;
import io.github.adrianovictorn.controlerh.conciliacao.ClassificadorOcorrencia;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.conciliacao.TotaisConciliacao;
import io.github.adrianovictorn.controlerh.ocorrencia.CodigoOcorrenciaRepository;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.servidor.ServidorRepository;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Importa o arquivo de retorno do banco: grava cada crédito, classifica a ocorrência e recalcula a
 * conciliação da competência. Tudo ou nada; tentativas recusadas ficam no histórico.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImportacaoRetornoService {

    private final RetornoBradescoCnab200Parser parser = new RetornoBradescoCnab200Parser();

    private final ImportacaoRepository importacoes;
    private final OcorrenciaRetornoRepository ocorrencias;
    private final ServidorRepository servidores;
    private final CodigoOcorrenciaRepository codigos;
    private final LancamentoFolhaRepository lancamentos;
    private final ConciliacaoService conciliacao;
    private final RegistroImportacaoRejeitada rejeitadas;
    private final AuditoriaService auditoria;
    private final EntityManager em;

    /**
     * @param competenciaInformada competência escolhida pelo usuário; se nula, usa o mês da data do crédito
     */
    @Transactional
    public ResultadoImportacaoRetorno importar(String nomeArquivo, byte[] conteudo, YearMonth competenciaInformada,
                                               Long usuarioId) {
        String hash = Hashes.sha256(conteudo);
        importacoes.findFirstByHashSha256AndStatus(hash, StatusImportacao.CONCLUIDA).ifPresent(i -> {
            throw new ArquivoJaImportadoException(i.getId());
        });

        ArquivoRetorno arquivo;
        try {
            arquivo = parser.parse(new ByteArrayInputStream(conteudo));
        } catch (ArquivoCnabInvalidoException e) {
            Long id = rejeitadas.registrar(TipoImportacao.RETORNO_BANCARIO, nomeArquivo, hash, usuarioId, e.getMessage());
            log.warn("Retorno recusado (importação {}): {}", id, e.getMessage());
            throw e;
        }

        // A competência vem da folha que corresponde aos créditos; a informada no envio só vale se não a contradisser.
        DefinicaoCompetencia.Resultado definicao;
        try {
            Set<String> matriculas = arquivo.detalhes().stream().map(DetalheRetorno::matriculaBanco).collect(Collectors.toSet());
            definicao = DefinicaoCompetencia.definir(arquivo, competenciaInformada, lancamentos.comparaveis(matriculas));
        } catch (RegraNegocioException e) {
            rejeitadas.registrar(TipoImportacao.RETORNO_BANCARIO, nomeArquivo, hash, usuarioId, e.getMessage());
            throw e;
        }
        YearMonth competencia = definicao.competencia();

        Importacao importacao = new Importacao();
        importacao.setTipo(TipoImportacao.RETORNO_BANCARIO);
        importacao.setStatus(StatusImportacao.CONCLUIDA);
        importacao.setNomeArquivo(nomeArquivo);
        importacao.setHashSha256(hash);
        importacao.setCompetencia(competencia.atDay(1));
        importacao.setDataCredito(arquivo.header().dataCredito());
        importacao.setBanco(arquivo.header().banco());
        importacao.setCodigoEmpresa(arquivo.header().codigoEmpresa());
        importacao.setTotalRegistros(arquivo.detalhes().size());
        importacao.setValorTotal(arquivo.valorTotal());
        if (usuarioId != null) {
            importacao.setUsuario(em.getReference(Usuario.class, usuarioId));
        }
        importacoes.save(importacao);

        ClassificadorOcorrencia classificador = codigos.classificador(arquivo.header().banco());
        Map<String, List<Servidor>> cadastro = servidores.findAll().stream()
                .collect(Collectors.groupingBy(Servidor::getMatriculaBanco));
        TreeSet<String> desconhecidos = new TreeSet<>();
        for (DetalheRetorno d : arquivo.detalhes()) {
            List<String> cods = d.codigos();
            desconhecidos.addAll(classificador.desconhecidos(cods));
            List<Servidor> candidatos = cadastro.getOrDefault(d.matriculaBanco(), List.of());

            OcorrenciaRetorno o = new OcorrenciaRetorno();
            o.setImportacao(importacao);
            o.setSequencial(d.sequencial());
            o.setMatriculaBanco(d.matriculaBanco());
            // Só liga direto quando não há ambiguidade; a conciliação resolve os casos de matrícula truncada.
            o.setServidor(candidatos.size() == 1 ? candidatos.getFirst() : null);
            o.setNomeFavorecido(d.nomeFavorecido());
            o.setAgencia(d.agencia());
            o.setRazaoConta(d.razaoConta());
            o.setConta(d.conta());
            o.setDigitoConta(d.digitoConta());
            o.setValor(d.valor());
            o.setCodigoLancamento(d.codigoLancamento());
            o.setCodigosOcorrencia(d.codigosOcorrencia().isBlank() ? "        " : d.codigosOcorrencia());
            o.setResultado(classificador.classificar(cods));
            ocorrencias.save(o);
        }
        ocorrencias.flush();

        TotaisConciliacao totais = conciliacao.recalcular(importacao.getCompetencia());
        importacao.setQtdPagos(totais.pagos());
        importacao.setQtdRejeitados(totais.rejeitados());
        importacao.setQtdPendentes(totais.pendentes());
        importacao.setQtdDivergencias(totais.divergentes());

        Map<String, Object> detalhe = new LinkedHashMap<>();
        detalhe.put("hash", hash.substring(0, 12)); // o nome do arquivo pode conter dado pessoal; fica só no histórico
        detalhe.put("competencia", competencia.toString());
        detalhe.put("competenciaInformada", competenciaInformada != null);
        detalhe.put("registros", arquivo.detalhes().size());
        detalhe.put("valorTotal", arquivo.valorTotal());
        detalhe.put("divergencias", totais.divergentes());
        auditoria.registrar("IMPORTACAO_RETORNO", "importacao", importacao.getId(), detalhe);

        log.info("Retorno importado (importação {}): competência {}, {} registros, {} divergências",
                importacao.getId(), competencia, arquivo.detalhes().size(), totais.divergentes());
        return new ResultadoImportacaoRetorno(importacao.getId(), Bancos.descricao(arquivo.header().banco()),
                competencia, definicao.criterio(),
                arquivo.header().dataCredito(), arquivo.detalhes().size(), arquivo.valorTotal(),
                List.copyOf(desconhecidos), totais);
    }

}
