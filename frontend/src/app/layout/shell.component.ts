import { Component, DestroyRef, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs';
import { ButtonModule } from 'carbon-components-angular/button';
import { UIShellModule } from 'carbon-components-angular/ui-shell';
import { AuthService } from '../core/auth.service';

interface ItemMenu {
  rota: string;
  rotulo: string;
  somenteAdmin?: boolean;
  somenteTelaEstreita?: boolean;
}

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, UIShellModule, ButtonModule],
  template: `
    <cds-header name="Controle de Pagamento" brand="Folha" [route]="['/conciliacao']" [useRouter]="true">
      <cds-hamburger
        [active]="menuAberto()"
        activeTitle="Fechar menu"
        inactiveTitle="Abrir menu"
        (selected)="menuAberto.set(!menuAberto())"
      />
      <cds-header-global>
        <div class="usuario so-tela-larga">
          <span class="usuario-nome">{{ auth.usuario()?.nome }}</span>
          <span class="usuario-perfil">{{ auth.usuario()?.perfil === 'ADMIN' ? 'Administrador' : 'Operador' }}</span>
        </div>
        <button cdsButton="ghost" size="sm" class="botao-header so-tela-larga" (click)="trocarSenha()">Trocar senha</button>
        <button cdsButton="ghost" size="sm" class="botao-header" (click)="auth.logout()">Sair</button>
      </cds-header-global>
    </cds-header>

    <!-- Em tela estreita, o menu fechado fica oculto (senão o Carbon desenha uma faixa recolhida sobre o conteúdo). -->
    <cds-sidenav
      [expanded]="menuAberto() || telaLarga()"
      [hidden]="!menuAberto() && !telaLarga()"
      ariaLabel="Navegação principal"
    >
      @for (item of itensVisiveis(); track item.rota) {
        <cds-sidenav-item
          [route]="[item.rota]"
          [useRouter]="true"
          [active]="rotaAtual().startsWith(item.rota)"
          (navigation)="menuAberto.set(false)"
        >
          {{ item.rotulo }}
        </cds-sidenav-item>
      }
    </cds-sidenav>

    <main class="app-conteudo" id="main-content">
      <router-outlet />
    </main>
  `,
  styles: `
    .usuario {
      display: flex;
      flex-direction: column;
      justify-content: center;
      padding: 0 1rem;
      line-height: 1.1;
    }
    .usuario-nome { font-size: 0.875rem; }
    .usuario-perfil { font-size: 0.75rem; opacity: 0.7; }
    .botao-header { align-self: center; }
    /* Em telas estreitas o cabeçalho só mantém o botão Sair; a troca de senha continua no menu lateral. */
    @media (max-width: 42rem) {
      .so-tela-larga { display: none; }
    }
  `,
})
export class ShellComponent {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly menuAberto = signal(false);

  /** Em telas largas (breakpoint "lg" do Carbon, 66rem) o menu fica sempre aberto; abaixo disso, abre pelo hambúrguer. */
  private readonly consultaLarga = window.matchMedia('(min-width: 66rem)');
  protected readonly telaLarga = signal(this.consultaLarga.matches);

  constructor() {
    const aoMudar = (e: MediaQueryListEvent) => this.telaLarga.set(e.matches);
    this.consultaLarga.addEventListener('change', aoMudar);
    inject(DestroyRef).onDestroy(() => this.consultaLarga.removeEventListener('change', aoMudar));
  }
  protected readonly rotaAtual = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      map((e) => (e as NavigationEnd).urlAfterRedirects),
    ),
    { initialValue: this.router.url },
  );

  private readonly itens: ItemMenu[] = [
    { rota: '/conciliacao', rotulo: 'Conciliação' },
    { rota: '/importacoes', rotulo: 'Importações' },
    { rota: '/relatorios', rotulo: 'Relatórios' },
    { rota: '/servidores', rotulo: 'Servidores' },
    { rota: '/centros-custo', rotulo: 'Centros de custo' },
    { rota: '/codigos-ocorrencia', rotulo: 'Códigos de ocorrência', somenteAdmin: true },
    { rota: '/usuarios', rotulo: 'Usuários', somenteAdmin: true },
    { rota: '/trocar-senha', rotulo: 'Trocar senha', somenteTelaEstreita: true },
  ];

  protected itensVisiveis(): ItemMenu[] {
    return this.itens.filter((i) => (!i.somenteAdmin || this.auth.admin()) && (!i.somenteTelaEstreita || !this.telaLarga()));
  }

  protected trocarSenha(): void {
    this.router.navigate(['/trocar-senha']);
  }
}
