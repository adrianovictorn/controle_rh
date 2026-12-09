import { HttpErrorResponse } from '@angular/common/http';
import { Problema } from './modelos';

/** Extrai uma mensagem legível de um erro HTTP (ProblemDetail da API ou falha de rede). */
export function mensagemDeErro(erro: unknown): string {
  if (erro instanceof HttpErrorResponse) {
    if (erro.status === 0) {
      return 'Não foi possível falar com o servidor. Verifique a conexão.';
    }
    const problema = erro.error as Problema | null;
    if (problema && typeof problema === 'object' && problema.detail) {
      return problema.detail;
    }
    if (erro.status === 403) {
      return 'Você não tem permissão para esta operação.';
    }
    if (erro.status >= 500) {
      return 'Erro inesperado no servidor. Tente novamente; se persistir, avise o administrador.';
    }
    return `A operação falhou (HTTP ${erro.status}).`;
  }
  return 'Erro inesperado.';
}
