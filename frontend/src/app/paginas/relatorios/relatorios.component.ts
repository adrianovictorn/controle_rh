import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'carbon-components-angular/button';
import { NotificationModule } from 'carbon-components-angular/notification';
import { SelectModule } from 'carbon-components-angular/select';
import { TableHeaderItem, TableItem, TableModel, TableModule } from 'carbon-components-angular/table';
import { TilesModule } from 'carbon-components-angular/tiles';
import { Observable } from 'rxjs';
import { ApiService, Arquivo, baixar } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';
import { CompetenciaPipe, DataHoraPipe, MoedaPipe, ROTULO_MOTIVO, moeda } from '../../core/formato';
import { LinhaRelatorio, RelatorioTotais } from '../../core/modelos';
import { NotificacoesService } from '../../core/notificacoes.service';

@Component({
  selector: 'app-relatorios',
  imports: [FormsModule, ButtonModule, NotificationModule, SelectModule, TableModule, TilesModule, CompetenciaPipe, DataHoraPipe, MoedaPipe],
  template: `
    <h1 class="cds--type-heading-05 pagina-titulo">Relatórios</h1>
    <p class="cds--type-body-01 pagina-descricao">
      Totais pagos e rejeitados por centro de custo, sem nomes, contas nem CPF. A relação nominal é um documento à parte, só para administradores.
      Cada exportação fica registrada na auditoria.
    </p>

    @if (competencias().length === 0 && carregou()) {
      <cds-inline-notification [notificationObj]="{ type: 'info', title: 'Sem dados.', message: 'Nenhuma competência conciliada ainda.', showClose: false, lowContrast: true }" />
    } @else {
      <div class="barra-filtros">
        <cds-select label="Competência" [(ngModel)]="competencia" (valueChange)="carregar()">
          @for (c of competencias(); track c) {
            <option [value]="c">{{ c | competencia }}</option>
          }
        </cds-select>
        <button cdsButton="secondary" [disabled]="!relatorio() || baixando()" (click)="exportar('xlsx')">Geral em Excel</button>
        <button cdsButton="secondary" [disabled]="!relatorio() || baixando()" (click)="exportar('pdf')">Geral em PDF</button>
      </div>
      <div class="barra-filtros">
        <cds-select label="Centro de custo" [(ngModel)]="centro">
          <option value="">Todos (ZIP com um PDF de cada)</option>
          @for (c of relatorio()?.centrosCusto ?? []; track c.codigo) {
            <option [value]="c.codigo">{{ c.codigo }} - {{ c.descricao }}</option>
          }
        </cds-select>
        <button cdsButton="secondary" [disabled]="!relatorio() || baixando()" (click)="exportarCentros('centros')">Totais por centro</button>
        @if (auth.admin()) {
          <button cdsButton="tertiary" [disabled]="!relatorio() || baixando()" (click)="exportarCentros('nominal')">Relação nominal em PDF (dados pessoais)</button>
          <button cdsButton="tertiary" [disabled]="!relatorio() || baixando()" (click)="exportarNominalExcel()">Relação nominal em Excel (dados pessoais)</button>
        }
      </div>

      @if (erro()) {
        <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Falha ao gerar o relatório.', message: erro()!, showClose: false }" />
      }

      @if (relatorio(); as r) {
        @if (r.impedimentos.length) {
          <cds-inline-notification [notificationObj]="{ type: 'warning', title: 'Ainda não enviar ao TCM.', message: 'Os arquivos sairão marcados como prévia: ' + r.impedimentos.join('; ') + '.', showClose: false, lowContrast: true }" />
        } @else {
          <cds-inline-notification [notificationObj]="{ type: 'success', title: 'Sem pendências na conciliação.', message: 'Confira se todos os resumos e retornos do mês foram importados antes de enviar ao TCM.', showClose: false, lowContrast: true }" />
        }
        <div class="grade-indicadores">
          <cds-tile>
            <span class="cds--type-label-01">Pago</span>
            <span class="cds--type-heading-03 indicador-valor">{{ r.total.valorPago | moeda }}</span>
            <span class="cds--type-body-01">{{ r.total.pagos }} créditos</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Rejeitado</span>
            <span class="cds--type-heading-03 indicador-valor">{{ r.total.valorRejeitado | moeda }}</span>
            <span class="cds--type-body-01">{{ r.total.rejeitados }} créditos</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Pendente</span>
            <span class="cds--type-heading-03 indicador-valor">{{ r.total.valorPendente | moeda }}</span>
            <span class="cds--type-body-01">{{ r.total.pendentes }} registros</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Divergente</span>
            <span class="cds--type-heading-03 indicador-valor">{{ r.total.valorDivergente | moeda }}</span>
            <span class="cds--type-body-01">{{ r.total.divergentes }} registros</span>
          </cds-tile>
        </div>

        <h2 class="cds--type-heading-03 pagina-descricao">Conferência folha × banco</h2>
        <div class="grade-indicadores">
          <cds-tile>
            <span class="cds--type-label-01">Creditado pelo banco</span>
            <span class="cds--type-heading-03 indicador-valor">{{ r.conferencia.valorCreditado | moeda }}</span>
            <span class="cds--type-body-01">{{ r.conferencia.creditados }} créditos</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Diferença (creditado - folha)</span>
            <span class="cds--type-heading-03 indicador-valor">{{ r.conferencia.diferenca | moeda }}</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Total da folha</span>
            <span class="cds--type-heading-03 indicador-valor">{{ r.conferencia.valorFolha | moeda }}</span>
            <span class="cds--type-body-01">{{ r.centrosCusto.length }} centros de custo</span>
          </cds-tile>
        </div>
        @if (r.conferencia.valorForaDaConciliacao !== 0) {
          <cds-inline-notification [notificationObj]="{ type: 'warning', title: 'Folha fora da conciliação.', message: avisoFora(r), showClose: false, lowContrast: true }" />
        }
        @if (r.divergencias.length) {
          <cds-table-container>
            <cds-table [model]="tabelaDivergencias" [showSelectionColumn]="false" [sortable]="false" size="sm"></cds-table>
          </cds-table-container>
        }
        <p class="cds--type-helper-text-01">Gerado em {{ r.geradoEm | dataHora }}</p>
      }

      <cds-table-container>
        <cds-table [model]="tabela" [showSelectionColumn]="false" [sortable]="false" size="sm" [skeleton]="carregando()"></cds-table>
      </cds-table-container>
    }
  `,
})
export class RelatoriosComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly notificacoes = inject(NotificacoesService);

  protected readonly competencias = signal<string[]>([]);
  protected readonly carregou = signal(false);
  protected readonly relatorio = signal<RelatorioTotais | null>(null);
  protected readonly carregando = signal(false);
  protected readonly baixando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected competencia = '';
  protected centro = '';
  protected readonly auth = inject(AuthService);
  protected readonly tabela = new TableModel();
  protected readonly tabelaDivergencias = new TableModel();

  constructor() {
    this.tabela.header = [
      'Código', 'Centro de custo', 'Registros', 'Pagos', 'Valor pago', 'Rejeitados', 'Valor rejeitado',
      'Pendentes', 'Valor pendente', 'Divergentes', 'Valor divergente', 'Valor previsto',
    ].map((t) => new TableHeaderItem({ data: t }));
    this.tabelaDivergencias.header = ['Motivo da divergência', 'Quantidade', 'Previsto (folha)', 'Informado pelo banco']
      .map((t) => new TableHeaderItem({ data: t }));
  }

  ngOnInit(): void {
    this.api.competencias().subscribe({
      next: (c) => {
        this.competencias.set(c);
        this.carregou.set(true);
        if (c.length) {
          this.competencia = c[0];
          this.carregar();
        }
      },
      error: (e) => this.erro.set(mensagemDeErro(e)),
    });
  }

  protected carregar(): void {
    this.carregando.set(true);
    this.erro.set(null);
    this.centro = '';
    this.api.relatorio(this.competencia).subscribe({
      next: (r) => {
        this.relatorio.set(r);
        const linhas = [...r.centrosCusto, ...(r.semCentroCusto ? [r.semCentroCusto] : []), r.total];
        this.tabela.data = linhas.map((l) => this.linha(l));
        this.tabelaDivergencias.data = r.divergencias.map((d) =>
          [ROTULO_MOTIVO[d.motivo], d.quantidade, moeda(d.valorPrevisto), moeda(d.valorRetorno)]
            .map((v) => new TableItem({ data: v })));
        this.carregando.set(false);
      },
      error: (e) => {
        this.relatorio.set(null);
        this.tabela.data = [];
        this.carregando.set(false);
        this.erro.set(mensagemDeErro(e));
      },
    });
  }

  protected exportar(formato: 'xlsx' | 'pdf'): void {
    this.salvar(this.api.exportarRelatorio(this.competencia, formato));
  }

  protected exportarCentros(tipo: 'centros' | 'nominal'): void {
    this.salvar(this.api.exportarCentros(tipo, this.competencia, this.centro));
  }

  protected exportarNominalExcel(): void {
    this.salvar(this.api.exportarNominalExcel(this.competencia, this.centro));
  }

  private salvar(download: Observable<Arquivo>): void {
    this.baixando.set(true);
    download.subscribe({
      next: (arquivo) => {
        baixar(arquivo);
        this.baixando.set(false);
      },
      error: (e) => {
        this.baixando.set(false);
        this.notificacoes.erro('Falha na exportação.', mensagemDeErro(e));
      },
    });
  }

  protected avisoFora(r: RelatorioTotais): string {
    return `${moeda(r.conferencia.valorForaDaConciliacao)} da folha não entraram nos centros de custo abaixo `
      + '(matrícula ambígua ou mais de uma folha do mesmo servidor no mês).';
  }

  private linha(l: LinhaRelatorio): TableItem[] {
    return [
      l.codigo ?? '',
      l.descricao,
      l.registros,
      l.pagos,
      moeda(l.valorPago),
      l.rejeitados,
      moeda(l.valorRejeitado),
      l.pendentes,
      moeda(l.valorPendente),
      l.divergentes,
      moeda(l.valorDivergente),
      moeda(l.valorPrevisto),
    ].map((d) => new TableItem({ data: d }));
  }
}
