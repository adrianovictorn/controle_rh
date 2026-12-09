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
import { mensagemDeErro } from '../../core/erros';
import { competencia } from '../../core/formato';
import { CodigoOcorrencia, ResultadoOcorrencia } from '../../core/modelos';
import { NotificacoesService } from '../../core/notificacoes.service';

const BANCO_BRADESCO = '237';

@Component({
  selector: 'app-codigos-ocorrencia',
  imports: [FormsModule, ButtonModule, CheckboxModule, InputModule, ModalModule, NotificationModule, SelectModule, TableModule, TagModule],
  template: `
    <h1 class="cds--type-heading-05 pagina-titulo">Códigos de ocorrência</h1>
    <p class="cds--type-body-01 pagina-descricao">
      Traduzem os códigos do arquivo de retorno do Bradesco em Pago, Rejeitado ou Pendente. Códigos ausentes desta
      tabela deixam o crédito <strong>Pendente</strong>. Ao salvar, os créditos já importados são reclassificados e a
      conciliação das competências afetadas é recalculada.
    </p>
    <div class="barra-filtros">
      <button cdsButton="primary" (click)="abrir(null)">Novo código</button>
    </div>
    <cds-table-container>
      <cds-table [model]="tabela" [showSelectionColumn]="false" [sortable]="false" size="sm" [skeleton]="carregando()"></cds-table>
    </cds-table-container>

    <ng-template #tplResultado let-data="data">
      <cds-tag [type]="data === 'PAGO' ? 'green' : data === 'REJEITADO' ? 'red' : 'warm-gray'" size="sm">
        {{ data === 'PAGO' ? 'Pago' : data === 'REJEITADO' ? 'Rejeitado' : 'Pendente' }}
      </cds-tag>
    </ng-template>
    <ng-template #tplConfirmado let-data="data">
      <cds-tag [type]="data ? 'teal' : 'outline'" size="sm">{{ data ? 'Conferido no manual' : 'Hipótese' }}</cds-tag>
    </ng-template>
    <ng-template #tplAcoes let-data="data">
      <button cdsButton="ghost" size="sm" (click)="abrir(data)">Editar</button>
    </ng-template>

    <cds-modal [open]="modalAberto()" size="sm" (overlaySelected)="modalAberto.set(false)">
      <cds-modal-header (closeSelect)="modalAberto.set(false)">
        <h3 cdsModalHeaderHeading>{{ editando() ? 'Código ' + codigo : 'Novo código' }}</h3>
      </cds-modal-header>
      <section cdsModalContent [hasForm]="true">
        @if (erroForm()) {
          <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Não foi possível salvar.', message: erroForm()!, showClose: false, lowContrast: true }" />
        }
        <form class="formulario" id="form-codigo" (ngSubmit)="salvar()">
          @if (!editando()) {
            <cds-text-label helperText="2 caracteres, como aparece nas posições 143–150 do retorno (ex.: BD).">
              Código
              <input cdsText name="codigo" maxlength="2" required [(ngModel)]="codigo" />
            </cds-text-label>
          }
          <cds-text-label>
            Descrição
            <input cdsText name="descricao" maxlength="200" required [(ngModel)]="descricao" />
          </cds-text-label>
          <cds-select label="Resultado" name="resultado" [(ngModel)]="resultado">
            <option value="PAGO">Pago</option>
            <option value="REJEITADO">Rejeitado</option>
            <option value="PENDENTE">Pendente</option>
          </cds-select>
          <cds-checkbox name="confirmado" [(ngModel)]="confirmado">Conferido no manual do banco</cds-checkbox>
        </form>
      </section>
      <cds-modal-footer>
        <button cdsButton="secondary" (click)="modalAberto.set(false)">Cancelar</button>
        <button cdsButton="primary" type="submit" form="form-codigo" [disabled]="salvando()">Salvar</button>
      </cds-modal-footer>
    </cds-modal>
  `,
})
export class CodigosOcorrenciaComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly notificacoes = inject(NotificacoesService);

  protected readonly carregando = signal(false);
  protected readonly tabela = new TableModel();
  private readonly tplResultado = viewChild.required<TemplateRef<unknown>>('tplResultado');
  private readonly tplConfirmado = viewChild.required<TemplateRef<unknown>>('tplConfirmado');
  private readonly tplAcoes = viewChild.required<TemplateRef<unknown>>('tplAcoes');

  protected readonly modalAberto = signal(false);
  protected readonly editando = signal(false);
  protected readonly salvando = signal(false);
  protected readonly erroForm = signal<string | null>(null);
  protected codigo = '';
  protected descricao = '';
  protected resultado: ResultadoOcorrencia = 'REJEITADO';
  protected confirmado = false;

  constructor() {
    this.tabela.header = ['Código', 'Descrição', 'Resultado', 'Origem', ''].map((c) => new TableHeaderItem({ data: c }));
  }

  ngOnInit(): void {
    this.carregar();
  }

  protected abrir(c: CodigoOcorrencia | null): void {
    this.editando.set(c !== null);
    this.codigo = c?.codigo ?? '';
    this.descricao = c?.descricao ?? '';
    this.resultado = c?.resultado ?? 'REJEITADO';
    this.confirmado = c?.confirmado ?? false;
    this.erroForm.set(null);
    this.modalAberto.set(true);
  }

  protected salvar(): void {
    const codigo = this.codigo.trim().toUpperCase();
    if (!/^[0-9A-Z]{2}$/.test(codigo) || !this.descricao.trim()) {
      this.erroForm.set('Informe um código de 2 caracteres (0–9, A–Z) e a descrição.');
      return;
    }
    this.salvando.set(true);
    this.api.salvarCodigo(BANCO_BRADESCO, codigo, { descricao: this.descricao.trim(), resultado: this.resultado, confirmado: this.confirmado }).subscribe({
      next: (r) => {
        this.salvando.set(false);
        this.modalAberto.set(false);
        const efeito = r.creditosReclassificados
          ? `${r.creditosReclassificados} créditos reclassificados; recalculadas: ${r.competenciasRecalculadas.map(competencia).join(', ')}.`
          : 'Nenhum crédito já importado foi afetado.';
        this.notificacoes.sucesso(`Código ${codigo} salvo.`, efeito);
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
    this.api.codigosOcorrencia(BANCO_BRADESCO).subscribe({
      next: (lista) => {
        this.tabela.data = lista.map((c) => [
          new TableItem({ data: c.codigo }),
          new TableItem({ data: c.descricao }),
          new TableItem({ data: c.resultado, template: this.tplResultado() }),
          new TableItem({ data: c.confirmado, template: this.tplConfirmado() }),
          new TableItem({ data: c, template: this.tplAcoes() }),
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
