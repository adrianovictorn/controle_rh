import { Component, OnInit, TemplateRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'carbon-components-angular/button';
import { CheckboxModule } from 'carbon-components-angular/checkbox';
import { InputModule } from 'carbon-components-angular/input';
import { ModalModule } from 'carbon-components-angular/modal';
import { NotificationModule } from 'carbon-components-angular/notification';
import { TableHeaderItem, TableItem, TableModel, TableModule } from 'carbon-components-angular/table';
import { TagModule } from 'carbon-components-angular/tag';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';
import { CentroCusto } from '../../core/modelos';
import { NotificacoesService } from '../../core/notificacoes.service';

@Component({
  selector: 'app-centros-custo',
  imports: [FormsModule, ButtonModule, CheckboxModule, InputModule, ModalModule, NotificationModule, TableModule, TagModule],
  template: `
    <h1 class="cds--type-heading-05 pagina-titulo">Centros de custo</h1>
    <p class="cds--type-body-01 pagina-descricao">
      Criados automaticamente na importação do resumo da folha. Podem ser cadastrados ou ajustados manualmente.
    </p>
    @if (auth.admin()) {
      <div class="barra-filtros">
        <button cdsButton="primary" (click)="abrir(null)">Novo centro de custo</button>
      </div>
    }
    <cds-table-container>
      <cds-table [model]="tabela" [showSelectionColumn]="false" [sortable]="false" size="sm" [skeleton]="carregando()"></cds-table>
    </cds-table-container>

    <ng-template #tplAtivo let-data="data">
      <cds-tag [type]="data ? 'green' : 'gray'" size="sm">{{ data ? 'Ativo' : 'Inativo' }}</cds-tag>
    </ng-template>
    <ng-template #tplAcoes let-data="data">
      <button cdsButton="ghost" size="sm" (click)="abrir(data)">Editar</button>
    </ng-template>

    <cds-modal [open]="modalAberto()" size="sm" (overlaySelected)="modalAberto.set(false)">
      <cds-modal-header (closeSelect)="modalAberto.set(false)">
        <h3 cdsModalHeaderHeading>{{ editandoId() === null ? 'Novo centro de custo' : 'Editar centro de custo' }}</h3>
      </cds-modal-header>
      <section cdsModalContent [hasForm]="true">
        @if (erroForm()) {
          <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Não foi possível salvar.', message: erroForm()!, showClose: false, lowContrast: true }" />
        }
        <form class="formulario" id="form-cc" (ngSubmit)="salvar()">
          <cds-text-label helperText="Código do sistema de folha.">
            Código
            <input cdsText name="codigo" type="number" min="1" required [(ngModel)]="codigo" />
          </cds-text-label>
          <cds-text-label>
            Descrição
            <input cdsText name="descricao" maxlength="120" required [(ngModel)]="descricao" />
          </cds-text-label>
          <cds-checkbox name="ativo" [(ngModel)]="ativo">Ativo</cds-checkbox>
        </form>
      </section>
      <cds-modal-footer>
        <button cdsButton="secondary" (click)="modalAberto.set(false)">Cancelar</button>
        <button cdsButton="primary" type="submit" form="form-cc" [disabled]="salvando()">Salvar</button>
      </cds-modal-footer>
    </cds-modal>
  `,
})
export class CentrosCustoComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly notificacoes = inject(NotificacoesService);
  protected readonly auth = inject(AuthService);

  protected readonly carregando = signal(false);
  protected readonly tabela = new TableModel();
  private readonly tplAtivo = viewChild.required<TemplateRef<unknown>>('tplAtivo');
  private readonly tplAcoes = viewChild.required<TemplateRef<unknown>>('tplAcoes');

  protected readonly modalAberto = signal(false);
  protected readonly editandoId = signal<number | null>(null);
  protected readonly salvando = signal(false);
  protected readonly erroForm = signal<string | null>(null);
  protected codigo: number | null = null;
  protected descricao = '';
  protected ativo = true;

  constructor() {
    const colunas = ['Código', 'Descrição', 'Situação'];
    if (this.auth.admin()) {
      colunas.push('');
    }
    this.tabela.header = colunas.map((c) => new TableHeaderItem({ data: c }));
  }

  ngOnInit(): void {
    this.carregar();
  }

  protected abrir(cc: CentroCusto | null): void {
    this.editandoId.set(cc?.id ?? null);
    this.codigo = cc?.codigo ?? null;
    this.descricao = cc?.descricao ?? '';
    this.ativo = cc?.ativo ?? true;
    this.erroForm.set(null);
    this.modalAberto.set(true);
  }

  protected salvar(): void {
    if (!this.codigo || this.codigo < 1 || !this.descricao.trim()) {
      this.erroForm.set('Informe um código positivo e a descrição.');
      return;
    }
    this.salvando.set(true);
    this.api.salvarCentroCusto(this.editandoId(), { codigo: Number(this.codigo), descricao: this.descricao.trim(), ativo: this.ativo }).subscribe({
      next: () => {
        this.salvando.set(false);
        this.modalAberto.set(false);
        this.notificacoes.sucesso('Centro de custo salvo.');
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
    this.api.centrosCusto().subscribe({
      next: (lista) => {
        this.tabela.data = lista.map((cc) => {
          const linha = [
            new TableItem({ data: cc.codigo }),
            new TableItem({ data: cc.descricao }),
            new TableItem({ data: cc.ativo, template: this.tplAtivo() }),
          ];
          if (this.auth.admin()) {
            linha.push(new TableItem({ data: cc, template: this.tplAcoes() }));
          }
          return linha;
        });
        this.carregando.set(false);
      },
      error: (e) => {
        this.carregando.set(false);
        this.notificacoes.erro('Falha ao carregar.', mensagemDeErro(e));
      },
    });
  }
}
