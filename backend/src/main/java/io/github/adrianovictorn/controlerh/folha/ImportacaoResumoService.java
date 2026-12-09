package io.github.adrianovictorn.controlerh.folha;

import io.github.adrianovictorn.controlerh.auditoria.AuditoriaService;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCusto;
import io.github.adrianovictorn.controlerh.centrocusto.CentroCustoRepository;
import io.github.adrianovictorn.controlerh.common.Hashes;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoItemRepository;
import io.github.adrianovictorn.controlerh.conciliacao.ConciliacaoService;
import io.github.adrianovictorn.controlerh.conciliacao.TotaisConciliacao;
import io.github.adrianovictorn.controlerh.importacao.ArquivoJaImportadoException;
import io.github.adrianovictorn.controlerh.importacao.Importacao;
import io.github.adrianovictorn.controlerh.importacao.ImportacaoRepository;
import io.github.adrianovictorn.controlerh.importacao.RegistroImportacaoRejeitada;
import io.github.adrianovictorn.controlerh.importacao.StatusImportacao;
import io.github.adrianovictorn.controlerh.importacao.TipoImportacao;
import io.github.adrianovictorn.controlerh.servidor.DesligamentoService;
import io.github.adrianovictorn.controlerh.servidor.Servidor;
import io.github.adrianovictorn.controlerh.servidor.ServidorRepository;
import io.github.adrianovictorn.controlerh.usuario.Usuario;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Importa o PDF de resumo por centro de custo: cria/atualiza centros de custo e servidores, grava os
 * lançamentos da folha e recalcula a conciliação da competência. Tudo ou nada.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImportacaoResumoService {

    static final String NOME_AUSENTE = "(nome não informado no resumo)";

    private final ResumoFolhaPdfParser parser = new ResumoFolhaPdfParser();

    private final ImportacaoRepository importacoes;
    private final CentroCustoRepository centrosCusto;
    private final ServidorRepository servidores;
    private final LancamentoFolhaRepository lancamentos;
    private final ConciliacaoItemRepository conciliacaoItens;
    private final ConciliacaoService conciliacao;
    private final DesligamentoService desligamentos;
    private final RegistroImportacaoRejeitada rejeitadas;
    private final AuditoriaService auditoria;
    private final EntityManager em;

    /**
     * @param usuarioId quem está importando (nulo apenas em testes e cargas iniciais)
     * @throws ArquivoJaImportadoException se o mesmo arquivo já foi importado com sucesso
     * @throws ResumoFolhaInvalidoException se o PDF não puder ser lido ou os totais não fecharem
     */
    @Transactional
    public ResultadoImportacaoResumo importar(String nomeArquivo, byte[] conteudo, Long usuarioId) {
        String hash = Hashes.sha256(conteudo);
        importacoes.findFirstByHashSha256AndStatus(hash, StatusImportacao.CONCLUIDA).ifPresent(i -> {
            throw new ArquivoJaImportadoException(i.getId());
        });

        ResumoFolha resumo;
        try {
            resumo = parser.parse(new ByteArrayInputStream(conteudo));
        } catch (ResumoFolhaInvalidoException e) {
            Long id = rejeitadas.registrar(TipoImportacao.RESUMO_FOLHA, nomeArquivo, hash, usuarioId, e.getMessage());
            log.warn("Resumo recusado (importação {}): {}", id, e.getMessage());
            throw e;
        }

        LocalDate competencia = resumo.competencia().atDay(1);
        Importacao importacao = new Importacao();
        importacao.setTipo(TipoImportacao.RESUMO_FOLHA);
        importacao.setStatus(StatusImportacao.CONCLUIDA);
        importacao.setNomeArquivo(nomeArquivo);
        importacao.setHashSha256(hash);
        importacao.setCompetencia(competencia);
        importacao.setTotalRegistros(resumo.linhas().size());
        importacao.setValorTotal(resumo.totalLiquido());
        String regime = resumo.regime();
        importacao.setRegime(regime == null || regime.length() <= 60 ? regime : regime.substring(0, 60));
        if (usuarioId != null) {
            importacao.setUsuario(em.getReference(Usuario.class, usuarioId));
        }
        importacoes.save(importacao);

        // Centros de custo: cria os novos e atualiza a descrição dos existentes.
        Map<Integer, CentroCusto> centros = new HashMap<>();
        int centrosNovos = 0;
        for (ResumoFolha.Secao secao : resumo.secoes()) {
            if (centros.containsKey(secao.codigoCentroCusto())) {
                continue;
            }
            CentroCusto cc = centrosCusto.findByCodigo(secao.codigoCentroCusto()).orElse(null);
            if (cc == null) {
                cc = new CentroCusto(secao.codigoCentroCusto(), secao.descricaoCentroCusto());
                centrosNovos++;
            } else {
                cc.setDescricao(secao.descricaoCentroCusto());
                cc.setAtivo(true);
            }
            centros.put(secao.codigoCentroCusto(), centrosCusto.save(cc));
        }

        // Servidores: o resumo da competência mais recente define nome, cargo, regime e lotação. Um resumo de mês
        // anterior (importado fora de ordem) só grava os lançamentos daquele mês e não mexe no cadastro.
        Map<String, Servidor> existentes = servidores.findByMatriculaIn(
                        resumo.linhas().stream().map(ResumoFolha.Linha::matricula).toList()).stream()
                .collect(Collectors.toMap(Servidor::getMatricula, Function.identity()));
        Map<Long, LocalDate> ultimaFolha = lancamentos.ultimasCompetencias(
                        existentes.values().stream().map(Servidor::getId).toList()).stream()
                .collect(Collectors.toMap(LancamentoFolhaRepository.UltimaCompetencia::servidorId,
                        LancamentoFolhaRepository.UltimaCompetencia::competencia));
        int novos = 0;
        int atualizados = 0;
        List<ResultadoImportacaoResumo.Transferencia> transferencias = new ArrayList<>();
        List<ResultadoImportacaoResumo.ServidorAfetado> reativados = new ArrayList<>();
        List<Servidor> lidos = new ArrayList<>();
        for (ResumoFolha.Linha linha : resumo.linhas()) {
            CentroCusto lotacao = centros.get(linha.codigoCentroCusto());
            Servidor s = existentes.get(linha.matricula());
            if (s == null) {
                s = new Servidor(linha.matricula(), linha.nome() != null ? linha.nome() : NOME_AUSENTE, lotacao);
                novos++;
            } else {
                LocalDate ultima = ultimaFolha.get(s.getId());
                if (ultima != null && competencia.isBefore(ultima)) {
                    lidos.add(s);
                    continue;
                }
                atualizados++;
                if (linha.nome() != null) {
                    s.setNome(linha.nome());
                }
                CentroCusto anterior = s.getCentroCusto();
                if (!anterior.getId().equals(lotacao.getId())) {
                    transferencias.add(new ResultadoImportacaoResumo.Transferencia(s.getMatricula(), s.getNome(),
                            anterior.getCodigo() + " - " + anterior.getDescricao(),
                            lotacao.getCodigo() + " - " + lotacao.getDescricao()));
                }
                // Voltou à folha: reativa. Uma folha de antes da data do desligamento não reativa.
                boolean folhaAntesDoDesligamento = s.getDesligadoEm() != null && competencia.isBefore(s.getDesligadoEm());
                if (!s.isAtivo() && !folhaAntesDoDesligamento) {
                    s.setAtivo(true);
                    s.setDesligadoEm(null);
                    reativados.add(new ResultadoImportacaoResumo.ServidorAfetado(s.getMatricula(), s.getNome()));
                }
            }
            s.setCargo(linha.cargo());
            s.setCargoExercido(linha.cargoExercido());
            s.setRegime(Objects.requireNonNullElse(linha.regime(), resumo.regime()));
            s.setCentroCusto(lotacao);
            lidos.add(servidores.save(s));
        }
        servidores.flush();

        // Um resumo mais novo da mesma folha substitui os lançamentos anteriores dos mesmos servidores.
        // A conciliação referencia os lançamentos, por isso é apagada antes e recalculada no fim.
        List<LancamentoFolha> anteriores = lancamentos.findDaMesmaFolha(competencia, resumo.tipoFolha(),
                resumo.numeroFolha(), lidos.stream().map(Servidor::getId).toList());
        if (!anteriores.isEmpty()) {
            conciliacaoItens.apagarDaCompetencia(competencia);
            lancamentos.deleteAllInBatch(anteriores);
        }

        Map<String, Servidor> porMatricula = lidos.stream()
                .collect(Collectors.toMap(Servidor::getMatricula, Function.identity()));
        for (ResumoFolha.Linha linha : resumo.linhas()) {
            LancamentoFolha l = new LancamentoFolha();
            l.setImportacao(importacao);
            l.setCompetencia(competencia);
            l.setTipoFolha(resumo.tipoFolha());
            l.setNumeroFolha(resumo.numeroFolha());
            l.setServidor(porMatricula.get(linha.matricula()));
            l.setCentroCusto(centros.get(linha.codigoCentroCusto()));
            l.setRegime(Objects.requireNonNullElse(linha.regime(), resumo.regime()));
            l.setProvento(linha.provento());
            l.setDesconto(linha.desconto());
            l.setLiquido(linha.liquido());
            lancamentos.save(l);
        }
        lancamentos.flush();

        // O cadastro mudou: retornos de outras competências podem passar a encontrar seus servidores.
        TotaisConciliacao totais = conciliacao.recalcularTodas().get(competencia);
        importacao.setQtdPagos(totais.pagos());
        importacao.setQtdRejeitados(totais.rejeitados());
        importacao.setQtdPendentes(totais.pendentes());
        importacao.setQtdDivergencias(totais.divergentes());

        Map<String, Object> detalhe = new LinkedHashMap<>();
        detalhe.put("hash", hash.substring(0, 12)); // o nome do arquivo pode conter dado pessoal; fica só no histórico
        detalhe.put("competencia", resumo.competencia().toString());
        detalhe.put("registros", resumo.linhas().size());
        detalhe.put("servidoresNovos", novos);
        detalhe.put("lancamentosSubstituidos", anteriores.size());
        detalhe.put("transferidos", transferencias.size());
        detalhe.put("reativados", reativados.size());
        auditoria.registrar("IMPORTACAO_RESUMO", "importacao", importacao.getId(), detalhe);

        log.info("Resumo importado (importação {}): competência {}, {} centros de custo, {} servidores ({} novos), {} lançamentos substituídos",
                importacao.getId(), resumo.competencia(), centros.size(), lidos.size(), novos, anteriores.size());
        return new ResultadoImportacaoResumo(importacao.getId(), resumo.competencia(), resumo.regime(),
                centros.size(), centrosNovos, novos, atualizados, resumo.linhas().size(), anteriores.size(),
                resumo.totalLiquido(), totais, resumo.avisos(), transferencias, reativados,
                desligamentos.pendentesNa(resumo.competencia()));
    }
}
