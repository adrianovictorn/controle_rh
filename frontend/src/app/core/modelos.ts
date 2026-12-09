// Tipos espelhando os DTOs da API (backend/src/main/java/.../*Dto.java). Datas e competências chegam como texto ISO.

export type Perfil = 'ADMIN' | 'OPERADOR';
export type StatusConciliacao = 'PAGO' | 'REJEITADO' | 'PENDENTE' | 'DIVERGENTE';
export type MotivoDivergencia = 'SEM_CADASTRO' | 'SEM_RETORNO' | 'FORA_DA_FOLHA' | 'VALOR_DIVERGENTE' | 'MATRICULA_AMBIGUA';
export type ResultadoOcorrencia = 'PAGO' | 'REJEITADO' | 'PENDENTE';
export type TipoImportacao = 'RETORNO_BANCARIO' | 'RESUMO_FOLHA';
export type StatusImportacao = 'CONCLUIDA' | 'REJEITADA' | 'EXCLUIDA';

export interface Eu {
  login: string;
  nome: string;
  perfil: Perfil;
  trocaSenhaObrigatoria: boolean;
}

export interface Sessao {
  token: string;
  tipo: string;
  expiraEm: string;
  usuario: Eu;
}

/** RFC 9457 (application/problem+json). */
export interface Problema {
  title?: string;
  status?: number;
  detail?: string;
  importacaoId?: number;
}

/** Página do Spring Data (modo VIA_DTO). */
export interface Pagina<T> {
  content: T[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

export interface CentroCusto {
  id: number;
  codigo: number;
  descricao: string;
  ativo: boolean;
}

export interface Servidor {
  id: number;
  matricula: string;
  matriculaBanco: string;
  nome: string;
  cpf: string | null; // sempre mascarado pela API
  cargo: string | null;
  cargoExercido: string | null;
  regime: string | null;
  centroCusto: { id: number; codigo: number; descricao: string };
  ativo: boolean;
  /** Primeira competência fora da folha (2026-12), se o desligamento foi confirmado. */
  desligadoEm: string | null;
}

/** Servidor que estava na folha anterior do seu regime e não está na mais recente. */
export interface Ausencia {
  servidorId: number;
  matricula: string;
  nome: string;
  centroCusto: { id: number; codigo: number; descricao: string };
  regime: string;
  ultimaCompetencia: string;
  competenciaAusente: string;
}

export interface ServidorRequisicao {
  matricula: string;
  nome: string;
  cpf?: string | null;
  cargo?: string | null;
  cargoExercido?: string | null;
  regime?: string | null;
  centroCustoId: number | null;
  ativo: boolean;
  /** Na edição, CPF vazio mantém o atual; true remove. */
  removerCpf?: boolean;
}

export interface TotaisConciliacao {
  competencia: string;
  total: number;
  pagos: number;
  rejeitados: number;
  pendentes: number;
  divergentes: number;
}

export interface ItemConciliacao {
  id: number;
  matricula: string;
  matriculaBanco: string;
  servidorId: number | null;
  nome: string | null;
  centroCusto: { id: number; codigo: number; descricao: string } | null;
  status: StatusConciliacao;
  motivo: MotivoDivergencia | null;
  alertaNome: boolean;
  nomeFavorecido: string | null;
  valorPrevisto: number | null;
  valorRetorno: number | null;
  /** Só para o ADMIN; para o OPERADOR vem nula. */
  agencia: string | null;
  /** Completa para o ADMIN (0012345-6); mascarada para o OPERADOR (****3456). */
  conta: string | null;
  codigosOcorrencia: string[];
}

export interface ConsultaConciliacao {
  competencia: string;
  totais: {
    itens: number;
    pagos: number;
    rejeitados: number;
    pendentes: number;
    divergentes: number;
    valorPrevisto: number;
    valorPago: number;
    valorRejeitado: number;
  };
  itens: ItemConciliacao[];
}

export interface Importacao {
  id: number;
  tipo: TipoImportacao;
  status: StatusImportacao;
  nomeArquivo: string;
  /** Banco de origem do retorno, ex.: "237 - Bradesco". */
  banco: string | null;
  /** Regime do resumo da folha, ex.: "14 - Efetivo Professores". */
  regime: string | null;
  competencia: string | null;
  dataCredito: string | null;
  totalRegistros: number;
  valorTotal: number;
  qtdPagos: number;
  qtdRejeitados: number;
  qtdPendentes: number;
  qtdDivergencias: number;
  mensagemErro: string | null;
  usuario: string | null;
  importadoEm: string;
  excluidaEm: string | null;
  excluidaPor: string | null;
}

export interface ResultadoImportacaoResumo {
  importacaoId: number;
  competencia: string;
  regime: string | null;
  centrosCusto: number;
  centrosCustoNovos: number;
  servidoresNovos: number;
  servidoresAtualizados: number;
  lancamentos: number;
  lancamentosSubstituidos: number;
  totalLiquido: number;
  conciliacao: TotaisConciliacao;
  avisos: string[];
  /** Servidores cuja lotação mudou com este resumo. */
  transferencias: { matricula: string; nome: string; de: string; para: string }[];
  /** Inativos ou desligados que voltaram a constar na folha. */
  reativados: { matricula: string; nome: string }[];
  /** Sumiram da folha deste regime; aguardam confirmação em Servidores. */
  possiveisDesligamentos: number;
}

export interface ResultadoImportacaoRetorno {
  importacaoId: number;
  /** Banco de origem do arquivo, ex.: "237 - Bradesco". */
  banco: string;
  competencia: string;
  /** Como a competência foi definida, ex.: "pela folha de 10/2026 (217 de 217 créditos conferem ...)". */
  criterioCompetencia: string;
  dataCredito: string | null;
  registros: number;
  valorTotal: number;
  codigosDesconhecidos: string[];
  conciliacao: TotaisConciliacao;
}

export interface LinhaRelatorio {
  codigo: number | null;
  descricao: string;
  registros: number;
  pagos: number;
  valorPago: number;
  rejeitados: number;
  valorRejeitado: number;
  pendentes: number;
  valorPendente: number;
  divergentes: number;
  valorDivergente: number;
  valorPrevisto: number;
}

export interface RelatorioTotais {
  competencia: string;
  geradoEm: string;
  centrosCusto: LinhaRelatorio[];
  semCentroCusto: LinhaRelatorio | null;
  total: LinhaRelatorio;
  conferencia: {
    valorFolha: number;
    creditados: number;
    valorCreditado: number;
    diferenca: number;
    valorForaDaConciliacao: number;
  };
  divergencias: { motivo: MotivoDivergencia; quantidade: number; valorPrevisto: number; valorRetorno: number }[];
  entidade: string | null;
  impedimentos: string[];
}

export interface Usuario {
  id: number;
  nome: string;
  login: string;
  perfil: Perfil;
  ativo: boolean;
  criadoEm: string;
  ultimoLoginEm: string | null;
}

export interface CodigoOcorrencia {
  banco: string;
  codigo: string;
  descricao: string;
  resultado: ResultadoOcorrencia;
  confirmado: boolean;
}

export interface AlteracaoCodigo {
  codigo: CodigoOcorrencia;
  creditosReclassificados: number;
  competenciasRecalculadas: string[];
}
