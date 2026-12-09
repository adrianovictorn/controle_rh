import { Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { ButtonModule } from 'carbon-components-angular/button';
import { InputModule } from 'carbon-components-angular/input';
import { NotificationModule } from 'carbon-components-angular/notification';
import { TilesModule } from 'carbon-components-angular/tiles';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';

@Component({
  selector: 'app-login',
  imports: [FormsModule, ButtonModule, InputModule, NotificationModule, TilesModule],
  template: `
    <div class="fundo">
      <cds-tile class="cartao">
        <h1 class="cds--type-heading-04">Controle de Pagamento</h1>
        <p class="cds--type-body-01 subtitulo">Conciliação do pagamento de servidores</p>

        @if (motivo() === 'expirada') {
          <cds-inline-notification
            [notificationObj]="{ type: 'info', title: 'Sessão encerrada.', message: 'Entre novamente para continuar.', showClose: false, lowContrast: true }"
          />
        }
        @if (erro()) {
          <cds-inline-notification
            [notificationObj]="{ type: 'error', title: 'Não foi possível entrar.', message: erro()!, showClose: false, lowContrast: true }"
          />
        }

        <form class="formulario" (ngSubmit)="entrar()" #f="ngForm">
          <cds-text-label>
            Login
            <input cdsText name="login" autocomplete="username" required [(ngModel)]="login" />
          </cds-text-label>
          <cds-password-label>
            Senha
            <input cdsPassword type="password" name="senha" autocomplete="current-password" required [(ngModel)]="senha" />
          </cds-password-label>
          <button cdsButton="primary" type="submit" [disabled]="enviando() || !f.valid">
            {{ enviando() ? 'Entrando…' : 'Entrar' }}
          </button>
        </form>
      </cds-tile>
    </div>
  `,
  styles: `
    .fundo {
      min-height: 100vh;
      display: grid;
      place-items: center;
      padding: 1rem;
    }
    .cartao { width: 100%; max-width: 26rem; padding: 2rem; }
    .subtitulo { margin: 0.5rem 0 1.5rem; }
    .formulario { margin-top: 1rem; }
  `,
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  /** Query params (withComponentInputBinding). */
  readonly motivo = input<string>();
  readonly voltar = input<string>();

  protected login = '';
  protected senha = '';
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected entrar(): void {
    this.enviando.set(true);
    this.erro.set(null);
    this.auth.login(this.login, this.senha).subscribe({
      next: (sessao) => {
        this.senha = '';
        if (sessao.usuario.trocaSenhaObrigatoria) {
          this.router.navigate(['/trocar-senha']);
        } else {
          this.router.navigateByUrl(this.destinoSeguro());
        }
      },
      error: (e) => {
        this.enviando.set(false);
        this.senha = '';
        this.erro.set(mensagemDeErro(e));
      },
    });
  }

  /** Só aceita caminhos internos, para não virar redirecionamento aberto. */
  private destinoSeguro(): string {
    const v = this.voltar();
    return v && v.startsWith('/') && !v.startsWith('//') ? v : '/conciliacao';
  }
}
