import { ItemConciliacao } from './modelos';

/** Filtro local da conciliação por nome, matrícula ou matrícula do banco (sem acento, sem diferenciar maiúsculas). */
export function filtrarItens(itens: ItemConciliacao[], busca: string): ItemConciliacao[] {
  const termo = normalizar(busca.trim());
  if (!termo) {
    return itens;
  }
  return itens.filter(
    (i) => i.matricula.includes(termo) || i.matriculaBanco.includes(termo) || normalizar(i.nome ?? '').includes(termo),
  );
}

function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
}

/** Bytes em UTF-8: o BCrypt limita a 72 bytes (acentos contam 2). */
export function bytesUtf8(texto: string): number {
  return new TextEncoder().encode(texto).length;
}

/** Mesmas regras do backend (10 a 72 bytes) mais as de usabilidade (diferente da atual, confirmação). */
export function problemaNovaSenha(nova: string, confirmacao: string, atual: string): string | null {
  if (nova.length < 10) {
    return 'A nova senha precisa ter pelo menos 10 caracteres.';
  }
  if (bytesUtf8(nova) > 72) {
    return 'A nova senha é longa demais (máximo de 72 bytes; acentos contam como 2).';
  }
  if (nova === atual) {
    return 'A nova senha deve ser diferente da atual.';
  }
  if (nova !== confirmacao) {
    return 'A confirmação não confere com a nova senha.';
  }
  return null;
}
