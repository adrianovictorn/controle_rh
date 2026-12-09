import { Injectable, signal } from '@angular/core';

export interface Aviso {
  id: number;
  tipo: 'success' | 'error' | 'warning' | 'info';
  titulo: string;
  mensagem: string;
}

/** Toasts globais (canto superior direito). Somem sozinhos, exceto os de erro. */
@Injectable({ providedIn: 'root' })
export class NotificacoesService {
  private seq = 0;
  readonly avisos = signal<Aviso[]>([]);

  sucesso(titulo: string, mensagem = ''): void {
    this.adicionar('success', titulo, mensagem, 6000);
  }

  erro(titulo: string, mensagem = ''): void {
    this.adicionar('error', titulo, mensagem);
  }

  alerta(titulo: string, mensagem = ''): void {
    this.adicionar('warning', titulo, mensagem, 10000);
  }

  fechar(id: number): void {
    this.avisos.update((lista) => lista.filter((a) => a.id !== id));
  }

  private adicionar(tipo: Aviso['tipo'], titulo: string, mensagem: string, duracaoMs?: number): void {
    const id = ++this.seq;
    this.avisos.update((lista) => [...lista, { id, tipo, titulo, mensagem }]);
    if (duracaoMs) {
      setTimeout(() => this.fechar(id), duracaoMs);
    }
  }
}
