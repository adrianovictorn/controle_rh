import { Component, OnInit, TemplateRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'carbon-components-angular/button';
import { CheckboxModule } from 'carbon-components-angular/checkbox';
import { InputModule } from 'carbon-components-angular/input';
import { ModalModule } from 'carbon-components-angular/modal';
import { NotificationModule } from 'carbon-components-angular/notification';
import { SelectModule } from 'carbon-components-angular/select';
import { TableHeaderItem, TableItem, TableModel, TableModule } from 'carbon-components-angular/table';
import { TagModule } from 'carbon-components-angular/tag';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';
import { dataHora } from '../../core/formato';
import { Perfil, Usuario } from '../../core/modelos';
import { NotificacoesService } from '../../core/notificacoes.service';
import { bytesUtf8 } from '../../core/regras';

@Component({
  selector: 'app-usuarios',
  imports: [FormsModule, ButtonModule, CheckboxModule, InputModule, ModalModule, NotificationModule, SelectModule, TableModule, TagModule],
  template: `
    <h1 class="cds--type-heading-05 pagina-titulo">Usuários</h1>
    <p class="cds--type-body-01 pagina-descricao">
      Operadores consultam, importam e exportam. Administradores também alteram cadastros, códigos de ocorrência e usuários.
      Quem recebe uma senha definida aqui precisa trocá-la no primeiro acesso.
    </p>
    <div class="barra-filtros">
      <button cdsButton="primary" (click)="abrir(null)">Novo usuário</button>
    </div>
    <cds-table-container>
      <cds-table [model]="tabela" [showSelectionColumn]="false" [sortable]="false" size="sm" [skeleton]="carregando()"></cds-table>
    </cds-table-container>

    <ng-template #tplPerfil let-data="data">
      <cds-tag [type]="data === 'ADMIN' ? 'purple' : 'blue'" size="sm">{{ data === 'ADMIN' ? 'Administrador' : 'Operador' }}</cds-tag>
    </ng-template>
    <ng-template #tplAtivo let-data="data">
      <cds-tag [type]="data ? 'green' : 'gray'" size="sm">{{ data ? 'Ativo' : 'Inativo' }}</cds-tag>
    </ng-template>
    <ng-template #tplAcoes let-data="data">
      <button cdsButton="ghost" size="sm" (click)="abrir(data)">Editar</button>
    </ng-template>

    <cds-modal [open]="modalAberto()" size="sm" (overlaySelected)="fechar()">
      <cds-modal-header (closeSelect)="fechar()">
        <h3 cdsModalHeaderHeading>{{ editando() ? 'Editar ' + editando()!.login : 'Novo usuário' }}</h3>
      </cds-modal-header>
      <section cdsModalContent [hasForm]="true">
        @if (erroForm()) {
          <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Não foi possível salvar.', message: erroForm()!, showClose: false, lowContrast: true }" />
        }
        <form class="formulario" id="form-usuario" (ngSubmit)="salvar()">
          <cds-text-label>
            Nome
            <input cdsText name="nome" required maxlength="120" [(ngModel)]="nome" />
          </cds-text-label>
          @if (!editando()) {
            <cds-text-label helperText="3 a 60 caracteres: letras, números, ponto, hífen ou sublinhado.">
              Login
              <input cdsText name="login" required autocomplete="off" [(ngModel)]="login" />
            </cds-text-label>
          }
          <cds-select label="Perfil" name="perfil" [(ngModel)]="perfil">
            <option value="OPERADOR">Operador</option>
            <option value="ADMIN">Administrador</option>
          </cds-select>
          <cds-password-label [helperText]="editando() ? 'Opcional: redefine a senha e encerra as sessões abertas do usuário.' : 'Provisória, de 10 a 72 caracteres.'">
            {{ editando() ? 'Nova senha' : 'Senha' }}
            <input cdsPassword type="password" name="senha" autocomplete="new-password" [(ngModel)]="senha" />
          </cds-password-label>
          @if (editando()) {
            <cds-checkbox name="ativo" [(ngModel)]="ativo">Usuário ativo</cds-checkbox>
          }
        </form>
      </section>
      <cds-modal-footer>
        <button cdsButton="secondary" (click)="fechar()">Cancelar</button>
        <button cdsButton="primary" type="submit" form="form-usuario" [disabled]="salvando()">Salvar</button>
      </cds-modal-footer>
    </cds-modal>
  `,
})
export class UsuariosComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly notificacoes = inject(NotificacoesService);
  private readonly auth = inject(AuthService);

  protected readonly carregando = signal(false);
  protected readonly tabela = new TableModel();
  private readonly tplPerfil = viewChild.required<TemplateRef<unknown>>('tplPerfil');
  private readonly tplAtivo = viewChild.required<TemplateRef<unknown>>('tplAtivo');
  private readonly tplAcoes = viewChild.required<TemplateRef<unknown>>('tplAcoes');

  protected readonly modalAberto = signal(false);
  protected readonly editando = signal<Usuario | null>(null);
  protected readonly salvando = signal(false);
  protected readonly erroForm = signal<string | null>(null);
  protected nome = '';
  protected login = '';
  protected perfil: Perfil = 'OPERADOR';
  protected senha = '';
  protected ativo = true;

  constructor() {
    this.tabela.header = ['Nome', 'Login', 'Perfil', 'Situação', 'Último acesso', ''].map((c) => new TableHeaderItem({ data: c }));
  }

  ngOnInit(): void {
    this.carregar();
  }

  protected abrir(u: Usuario | null): void {
    this.editando.set(u);
    this.nome = u?.nome ?? '';
    this.login = u?.login ?? '';
    this.perfil = u?.perfil ?? 'OPERADOR';
    this.ativo = u?.ativo ?? true;
    this.senha = '';
    this.erroForm.set(null);
    this.modalAberto.set(true);
  }

  protected fechar(): void {
    this.modalAberto.set(false);
    this.senha = '';
  }

  protected salvar(): void {
    const u = this.editando();
    const senhaInformada = this.senha.length > 0;
    if (!this.nome.trim() || (!u && !this.login.trim())) {
      this.erroForm.set('Preencha nome e login.');
      return;
    }
    if ((!u || senhaInformada) && (this.senha.length < 10 || bytesUtf8(this.senha) > 72)) {
      this.erroForm.set('A senha deve ter de 10 a 72 caracteres (acentos contam como 2 bytes).');
      return;
    }
    if (u && u.login === this.auth.usuario()?.login && (this.perfil !== 'ADMIN' || !this.ativo)) {
      this.erroForm.set('Você não pode remover o próprio acesso de administrador.');
      return;
    }
    this.salvando.set(true);
    const envio = u
      ? this.api.atualizarUsuario(u.id, { nome: this.nome.trim(), perfil: this.perfil, ativo: this.ativo, novaSenha: senhaInformada ? this.senha : null })
      : this.api.criarUsuario({ nome: this.nome.trim(), login: this.login.trim(), senha: this.senha, perfil: this.perfil });
    envio.subscribe({
      next: () => {
        this.salvando.set(false);
        this.fechar();
        this.notificacoes.sucesso('Usuário salvo.', senhaInformada || !u ? 'O usuário deverá trocar a senha no próximo acesso.' : '');
        this.carregar();
      },
      error: (e) => {
        this.salvando.set(false);
        this.erroForm.set(mensagemDeErro(e));
      },
    });
  }

  private carregar(): void {
    this.carregando.set(true);
    this.api.usuarios().subscribe({
      next: (lista) => {
        this.tabela.data = lista.map((u) => [
          new TableItem({ data: u.nome }),
          new TableItem({ data: u.login }),
          new TableItem({ data: u.perfil, template: this.tplPerfil() }),
          new TableItem({ data: u.ativo, template: this.tplAtivo() }),
          new TableItem({ data: dataHora(u.ultimoLoginEm) }),
          new TableItem({ data: u, template: this.tplAcoes() }),
        ]);
        this.carregando.set(false);
      },
      error: (e) => {
        this.carregando.set(false);
        this.notificacoes.erro('Falha ao carregar.', mensagemDeErro(e));
      },
    });
  }
}
