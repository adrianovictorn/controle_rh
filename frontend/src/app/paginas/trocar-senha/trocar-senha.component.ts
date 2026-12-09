import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { switchMap } from 'rxjs';
import { ButtonModule } from 'carbon-components-angular/button';
import { InputModule } from 'carbon-components-angular/input';
import { NotificationModule } from 'carbon-components-angular/notification';
import { TilesModule } from 'carbon-components-angular/tiles';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';
import { NotificacoesService } from '../../core/notificacoes.service';
import { problemaNovaSenha } from '../../core/regras';

@Component({
  selector: 'app-trocar-senha',
  imports: [FormsModule, ButtonModule, InputModule, NotificationModule, TilesModule],
  template: `
    <div class="fundo">
      <cds-tile class="cartao">
        <h1 class="cds--type-heading-03">Trocar senha</h1>
        @if (obrigatoria()) {
          <cds-inline-notification
            [notificationObj]="{
              type: 'warning',
              title: 'Troca de senha obrigatória.',
              message: 'Sua senha foi definida por outra pessoa. Crie uma senha pessoal para continuar.',
              showClose: false,
              lowContrast: true,
            }"
          />
        }
        @if (erro()) {
          <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Não foi possível trocar a senha.', message: erro()!, showClose: false, lowContrast: true }" />
        }
        <form class="formulario" (ngSubmit)="salvar()">
          <cds-password-label>
            Senha atual
            <input cdsPassword type="password" name="atual" autocomplete="current-password" required [(ngModel)]="atual" />
          </cds-password-label>
          <cds-password-label helperText="De 10 a 72 caracteres.">
            Nova senha
            <input cdsPassword type="password" name="nova" autocomplete="new-password" required [(ngModel)]="nova" />
          </cds-password-label>
          <cds-password-label>
            Confirme a nova senha
            <input cdsPassword type="password" name="confirmacao" autocomplete="new-password" required [(ngModel)]="confirmacao" />
          </cds-password-label>
          <div class="acoes">
            <button cdsButton="primary" type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Trocar senha' }}</button>
            @if (!obrigatoria()) {
              <button cdsButton="secondary" type="button" (click)="voltar()">Cancelar</button>
            } @else {
              <button cdsButton="ghost" type="button" (click)="auth.logout()">Sair</button>
            }
          </div>
        </form>
      </cds-tile>
    </div>
  `,
  styles: `
    .fundo { min-height: 100vh; display: grid; place-items: center; padding: 1rem; }
    .cartao { width: 100%; max-width: 28rem; padding: 2rem; }
    .formulario { margin-top: 1.5rem; }
    .acoes { display: flex; gap: 0.5rem; }
  `,
})
export class TrocarSenhaComponent {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly notificacoes = inject(NotificacoesService);

  protected readonly obrigatoria = computed(() => this.auth.trocaSenhaObrigatoria());
  protected atual = '';
  protected nova = '';
  protected confirmacao = '';
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected salvar(): void {
    const problema = problemaNovaSenha(this.nova, this.confirmacao, this.atual);
    if (problema) {
      this.erro.set(problema);
      return;
    }
    const login = this.auth.usuario()!.login;
    const nova = this.nova;
    this.enviando.set(true);
    this.erro.set(null);
    // A troca invalida o token atual no servidor: entra de novo com a nova senha.
    this.auth
      .trocarSenha(this.atual, nova)
      .pipe(switchMap(() => this.auth.login(login, nova)))
      .subscribe({
        next: () => {
          this.limpar();
          this.notificacoes.sucesso('Senha alterada.');
          this.router.navigate(['/conciliacao']);
        },
        error: (e) => {
          this.enviando.set(false);
          this.erro.set(mensagemDeErro(e));
        },
      });
  }

  protected voltar(): void {
    this.limpar();
    this.router.navigate(['/conciliacao']);
  }

  private limpar(): void {
    this.atual = '';
    this.nova = '';
    this.confirmacao = '';
  }
}
