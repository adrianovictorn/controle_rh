import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { Eu, Sessao } from './modelos';

const CHAVE = 'controle-pagamento.sessao';

/**
 * Sessão do usuário. O token fica em memória e em sessionStorage (sobrevive a um F5, some ao fechar a aba);
 * nunca em localStorage nem na URL.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly sessao = signal<Sessao | null>(this.restaurar());
  private temporizadorExpiracao?: ReturnType<typeof setTimeout>;

  readonly usuario = computed(() => this.sessao()?.usuario ?? null);
  readonly autenticado = computed(() => this.sessao() !== null);
  readonly admin = computed(() => this.usuario()?.perfil === 'ADMIN');
  readonly trocaSenhaObrigatoria = computed(() => this.usuario()?.trocaSenhaObrigatoria ?? false);

  constructor() {
    this.agendarExpiracao();
  }

  token(): string | null {
    return this.sessao()?.token ?? null;
  }

  login(login: string, senha: string): Observable<Sessao> {
    return this.http.post<Sessao>('/api/auth/login', { login, senha }).pipe(tap((s) => this.definir(s)));
  }

  trocarSenha(senhaAtual: string, novaSenha: string): Observable<void> {
    return this.http.put<void>('/api/auth/senha', { senhaAtual, novaSenha });
  }

  /** Atualiza os dados do usuário (perfil, troca de senha pendente) sem trocar o token. */
  atualizarUsuario(eu: Eu): void {
    const atual = this.sessao();
    if (atual) {
      this.definir({ ...atual, usuario: eu });
    }
  }

  /** Encerra a sessão local. O token deixa de ser enviado; ele expira sozinho no servidor. */
  logout(motivo?: 'expirada'): void {
    clearTimeout(this.temporizadorExpiracao);
    this.sessao.set(null);
    try {
      sessionStorage.removeItem(CHAVE);
    } catch {
      // armazenamento indisponível: nada a limpar
    }
    this.router.navigate(['/login'], motivo ? { queryParams: { motivo } } : {});
  }

  private definir(s: Sessao): void {
    this.sessao.set(s);
    try {
      sessionStorage.setItem(CHAVE, JSON.stringify(s));
    } catch {
      // sem sessionStorage (modo privado restrito): a sessão vale só nesta página
    }
    this.agendarExpiracao();
  }

  private restaurar(): Sessao | null {
    try {
      const bruto = sessionStorage.getItem(CHAVE);
      if (!bruto) {
        return null;
      }
      const s = JSON.parse(bruto) as Sessao;
      return new Date(s.expiraEm).getTime() > Date.now() ? s : null;
    } catch {
      return null;
    }
  }

  private agendarExpiracao(): void {
    clearTimeout(this.temporizadorExpiracao);
    const s = this.sessao();
    if (!s) {
      return;
    }
    const restante = new Date(s.expiraEm).getTime() - Date.now();
    this.temporizadorExpiracao = setTimeout(() => this.logout('expirada'), Math.max(restante, 0));
  }
}
