import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import {
  AlteracaoCodigo,
  Ausencia,
  CentroCusto,
  CodigoOcorrencia,
  ConsultaConciliacao,
  Eu,
  Importacao,
  Pagina,
  RelatorioTotais,
  ResultadoImportacaoResumo,
  ResultadoImportacaoRetorno,
  ResultadoOcorrencia,
  Servidor,
  ServidorRequisicao,
  StatusConciliacao,
  TotaisConciliacao,
  Usuario,
  Perfil,
} from './modelos';

/** Parâmetros sem valores vazios (a API trata ausência como "sem filtro"). */
function parametros(valores: Record<string, string | number | boolean | null | undefined>): HttpParams {
  let p = new HttpParams();
  for (const [chave, valor] of Object.entries(valores)) {
    if (valor !== null && valor !== undefined && valor !== '') {
      p = p.set(chave, String(valor));
    }
  }
  return p;
}

export interface Arquivo {
  conteudo: Blob;
  nome: string;
}

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  eu(): Observable<Eu> {
    return this.http.get<Eu>('/api/auth/eu');
  }

  // ---------------------------------------------------------------- centros de custo
  centrosCusto(): Observable<CentroCusto[]> {
    return this.http.get<CentroCusto[]>('/api/centros-custo');
  }

  salvarCentroCusto(id: number | null, dados: { codigo: number; descricao: string; ativo: boolean }): Observable<CentroCusto> {
    return id === null
      ? this.http.post<CentroCusto>('/api/centros-custo', dados)
      : this.http.put<CentroCusto>(`/api/centros-custo/${id}`, dados);
  }

  // ---------------------------------------------------------------- servidores
  servidores(filtro: { centroCustoId?: number | null; ativo?: boolean | null; busca?: string; pagina: number; tamanho: number }): Observable<Pagina<Servidor>> {
    return this.http.get<Pagina<Servidor>>('/api/servidores', {
      params: parametros({
        centroCustoId: filtro.centroCustoId,
        ativo: filtro.ativo,
        busca: filtro.busca?.trim(),
        page: filtro.pagina,
        size: filtro.tamanho,
        sort: 'nome',
      }),
    });
  }

  salvarServidor(id: number | null, dados: ServidorRequisicao): Observable<Servidor> {
    return id === null
      ? this.http.post<Servidor>('/api/servidores', dados)
      : this.http.put<Servidor>(`/api/servidores/${id}`, dados);
  }

  /** Servidores que sumiram da folha mais recente do seu regime. */
  ausencias(): Observable<Ausencia[]> {
    return this.http.get<Ausencia[]>('/api/servidores/ausencias');
  }

  /** Confirma o desligamento a partir da competência (ADMIN). */
  desligarServidor(id: number, competencia: string): Observable<Servidor> {
    return this.http.post<Servidor>(`/api/servidores/${id}/desligamento`, { competencia });
  }

  /** Mantém ativo apesar da ausência na competência (ADMIN). */
  manterServidorAtivo(id: number, competencia: string): Observable<Servidor> {
    return this.http.post<Servidor>(`/api/servidores/${id}/manter-ativo`, { competencia });
  }

  // ---------------------------------------------------------------- importações
  importarResumo(arquivo: File): Observable<ResultadoImportacaoResumo> {
    const corpo = new FormData();
    corpo.append('arquivo', arquivo);
    return this.http.post<ResultadoImportacaoResumo>('/api/importacoes/resumo', corpo);
  }

  importarRetorno(arquivo: File, competencia?: string | null): Observable<ResultadoImportacaoRetorno> {
    const corpo = new FormData();
    corpo.append('arquivo', arquivo);
    return this.http.post<ResultadoImportacaoRetorno>('/api/importacoes/retorno', corpo, {
      params: parametros({ competencia }),
    });
  }

  historico(pagina: number, tamanho: number): Observable<Pagina<Importacao>> {
    return this.http.get<Pagina<Importacao>>('/api/importacoes', { params: parametros({ page: pagina, size: tamanho }) });
  }

  /** Exclui uma importação feita por engano e recalcula a conciliação (ADMIN). */
  excluirImportacao(id: number): Observable<Importacao> {
    return this.http.delete<Importacao>(`/api/importacoes/${id}`);
  }

  // ---------------------------------------------------------------- conciliação
  competencias(): Observable<string[]> {
    return this.http.get<string[]>('/api/conciliacao/competencias');
  }

  conciliacao(competencia: string, centroCustoId?: number | null, status?: StatusConciliacao | null): Observable<ConsultaConciliacao> {
    return this.http.get<ConsultaConciliacao>('/api/conciliacao', {
      params: parametros({ competencia, centroCustoId, status }),
    });
  }

  recalcular(competencia: string): Observable<TotaisConciliacao> {
    return this.http.post<TotaisConciliacao>(`/api/conciliacao/${competencia}/recalcular`, null);
  }

  // ---------------------------------------------------------------- relatórios
  relatorio(competencia: string): Observable<RelatorioTotais> {
    return this.http.get<RelatorioTotais>('/api/relatorios/totais', { params: parametros({ competencia }) });
  }

  exportarRelatorio(competencia: string, formato: 'xlsx' | 'pdf'): Observable<Arquivo> {
    return this.http
      .get(`/api/relatorios/totais/${formato}`, { params: parametros({ competencia }), responseType: 'blob', observe: 'response' })
      .pipe(map((r: HttpResponse<Blob>) => ({ conteudo: r.body as Blob, nome: nomeDoArquivo(r, `totais-${competencia}.${formato}`) })));
  }

  /** Documentos por centro de custo; sem centro, ZIP com todos. A nominal é restrita ao ADMIN. */
  exportarCentros(tipo: 'centros' | 'nominal', competencia: string, centro: string): Observable<Arquivo> {
    return this.http
      .get(`/api/relatorios/${tipo}`, { params: parametros({ competencia, centro }), responseType: 'blob', observe: 'response' })
      .pipe(map((r: HttpResponse<Blob>) => ({ conteudo: r.body as Blob, nome: nomeDoArquivo(r, `${tipo}-${competencia}.${centro ? 'pdf' : 'zip'}`) })));
  }

  /** Relação nominal em Excel, com agência e conta (ADMIN). Sem centro, todos os centros numa planilha. */
  exportarNominalExcel(competencia: string, centro: string): Observable<Arquivo> {
    return this.http
      .get('/api/relatorios/nominal/xlsx', { params: parametros({ competencia, centro }), responseType: 'blob', observe: 'response' })
      .pipe(map((r: HttpResponse<Blob>) => ({ conteudo: r.body as Blob, nome: nomeDoArquivo(r, `relacao-nominal-${competencia}.xlsx`) })));
  }

  // ---------------------------------------------------------------- usuários (ADMIN)
  usuarios(): Observable<Usuario[]> {
    return this.http.get<Usuario[]>('/api/usuarios');
  }

  criarUsuario(dados: { nome: string; login: string; senha: string; perfil: Perfil }): Observable<Usuario> {
    return this.http.post<Usuario>('/api/usuarios', dados);
  }

  atualizarUsuario(id: number, dados: { nome: string; perfil: Perfil; ativo: boolean; novaSenha?: string | null }): Observable<Usuario> {
    return this.http.put<Usuario>(`/api/usuarios/${id}`, dados);
  }

  // ---------------------------------------------------------------- códigos de ocorrência
  codigosOcorrencia(banco: string): Observable<CodigoOcorrencia[]> {
    return this.http.get<CodigoOcorrencia[]>(`/api/codigos-ocorrencia/${banco}`);
  }

  salvarCodigo(banco: string, codigo: string, dados: { descricao: string; resultado: ResultadoOcorrencia; confirmado: boolean }): Observable<AlteracaoCodigo> {
    return this.http.put<AlteracaoCodigo>(`/api/codigos-ocorrencia/${banco}/${encodeURIComponent(codigo)}`, dados);
  }
}

function nomeDoArquivo(resposta: HttpResponse<Blob>, padrao: string): string {
  const cabecalho = resposta.headers.get('Content-Disposition') ?? '';
  const m = /filename="?([^";]+)"?/i.exec(cabecalho);
  return m ? m[1] : padrao;
}

/** Dispara o download no navegador sem abrir nova aba e libera a URL temporária. */
export function baixar(arquivo: Arquivo): void {
  const url = URL.createObjectURL(arquivo.conteudo);
  const a = document.createElement('a');
  a.href = url;
  a.download = arquivo.nome;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
