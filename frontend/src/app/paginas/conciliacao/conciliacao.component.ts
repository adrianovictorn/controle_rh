import { Component, OnInit, TemplateRef, computed, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { ButtonModule } from 'carbon-components-angular/button';
import { InputModule } from 'carbon-components-angular/input';
import { LoadingModule } from 'carbon-components-angular/loading';
import { NotificationModule } from 'carbon-components-angular/notification';
import { PaginationModel, PaginationModule } from 'carbon-components-angular/pagination';
import { SelectModule } from 'carbon-components-angular/select';
import { TableHeaderItem, TableItem, TableModel, TableModule } from 'carbon-components-angular/table';
import { TagModule } from 'carbon-components-angular/tag';
import { TilesModule } from 'carbon-components-angular/tiles';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';
import { COR_STATUS, CompetenciaPipe, MoedaPipe, ROTULO_MOTIVO, ROTULO_STATUS } from '../../core/formato';
import { CentroCusto, ConsultaConciliacao, ItemConciliacao, MotivoDivergencia, StatusConciliacao } from '../../core/modelos';
import { NotificacoesService } from '../../core/notificacoes.service';
import { filtrarItens } from '../../core/regras';

@Component({
  selector: 'app-conciliacao',
  imports: [
    FormsModule, RouterLink, ButtonModule, InputModule, LoadingModule, NotificationModule, PaginationModule,
    SelectModule, TableModule, TagModule, TilesModule, MoedaPipe, CompetenciaPipe,
  ],
  styles: `
    .celula-status { display: flex; flex-direction: column; gap: 0.25rem; min-width: 10rem; }
    .tags { display: flex; flex-wrap: wrap; gap: 0.25rem; }
    cds-tag { white-space: nowrap; }
  `,
  template: `
    <h1 class="cds--type-heading-05 pagina-titulo">Conciliação</h1>
    <p class="cds--type-body-01 pagina-descricao">
      Status do pagamento de cada servidor, cruzando o resumo da folha com o retorno do banco.
    </p>

    @if (semDados()) {
      <cds-inline-notification
        [notificationObj]="{
          type: 'info',
          title: 'Nenhuma conciliação ainda.',
          message: 'Importe o resumo da folha e o arquivo de retorno do banco para começar.',
          showClose: false,
          lowContrast: true,
        }"
      />
      <a cdsButton="primary" routerLink="/importacoes">Ir para Importações</a>
    } @else {
      <div class="barra-filtros">
        <cds-select label="Competência" [(ngModel)]="competencia" (valueChange)="consultar()">
          @for (c of competencias(); track c) {
            <option [value]="c">{{ c | competencia }}</option>
          }
        </cds-select>
        <cds-select label="Centro de custo" [(ngModel)]="centroCustoId" (valueChange)="consultar()">
          <option value="">Todos</option>
          @for (cc of centros(); track cc.id) {
            <option [value]="cc.id">{{ cc.codigo }} – {{ cc.descricao }}</option>
          }
        </cds-select>
        <cds-select label="Status" [(ngModel)]="status" (valueChange)="consultar()">
          <option value="">Todos</option>
          @for (s of statusDisponiveis; track s) {
            <option [value]="s">{{ rotuloStatus[s] }}</option>
          }
        </cds-select>
        <cds-text-label>
          Buscar
          <input cdsText placeholder="Nome ou matrícula" [ngModel]="busca()" (ngModelChange)="buscar($event)" />
        </cds-text-label>
        @if (auth.admin()) {
          <button cdsButton="tertiary" size="md" [disabled]="carregando()" (click)="recalcular()">Recalcular</button>
        }
      </div>

      @if (erro()) {
        <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Falha ao carregar.', message: erro()!, showClose: false }" />
      }

      @if (consulta(); as c) {
        <div class="grade-indicadores">
          <cds-tile>
            <span class="cds--type-label-01">Servidores / registros</span>
            <span class="cds--type-heading-04 indicador-valor">{{ c.totais.itens }}</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Pagos</span>
            <span class="cds--type-heading-04 indicador-valor">{{ c.totais.pagos }}</span>
            <span class="cds--type-body-01">{{ c.totais.valorPago | moeda }}</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Rejeitados</span>
            <span class="cds--type-heading-04 indicador-valor">{{ c.totais.rejeitados }}</span>
            <span class="cds--type-body-01">{{ c.totais.valorRejeitado | moeda }}</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Pendentes</span>
            <span class="cds--type-heading-04 indicador-valor">{{ c.totais.pendentes }}</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Divergentes</span>
            <span class="cds--type-heading-04 indicador-valor">{{ c.totais.divergentes }}</span>
          </cds-tile>
          <cds-tile>
            <span class="cds--type-label-01">Valor previsto (folha)</span>
            <span class="cds--type-heading-03 indicador-valor">{{ c.totais.valorPrevisto | moeda }}</span>
          </cds-tile>
        </div>
      }

      <cds-table-container>
        <cds-table [model]="tabela" [showSelectionColumn]="false" [sortable]="false" size="sm" [skeleton]="carregando()"></cds-table>
        <cds-pagination [model]="paginacao" [itemsPerPageOptions]="[25, 50, 100, 250]" (selectPage)="paginar($event)"></cds-pagination>
      </cds-table-container>
    }

    <ng-template #tplNome let-data="data">
      @if (data.nome) {
        {{ data.nome }}
      } @else {
        <em>Sem cadastro</em>
      }
      @if (data.nomeFavorecido) {
        <div class="cds--type-helper-text-01">Titular no banco: {{ data.nomeFavorecido }}</div>
      }
    </ng-template>

    <ng-template #tplStatus let-data="data">
      <div class="celula-status">
        <div class="tags">
          <cds-tag [type]="$any(cor(data.status))" size="sm">{{ rotulo(data.status) }}</cds-tag>
          @if (data.alertaNome) {
            <cds-tag type="outline" size="sm" title="O nome do titular da conta não confere com o do servidor">Titular diferente</cds-tag>
          }
        </div>
        @if (data.motivo) {
          <span class="cds--type-helper-text-01">{{ descricaoMotivo(data.motivo) }}</span>
        }
      </div>
    </ng-template>

    <ng-template #tplValor let-data="data">
      <span class="texto-direita">{{ data | moeda }}</span>
    </ng-template>
  `,
})
export class ConciliacaoComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly notificacoes = inject(NotificacoesService);
  protected readonly auth = inject(AuthService);

  protected readonly statusDisponiveis: StatusConciliacao[] = ['PAGO', 'REJEITADO', 'PENDENTE', 'DIVERGENTE'];
  protected readonly rotuloStatus = ROTULO_STATUS;

  protected readonly competencias = signal<string[]>([]);
  protected readonly centros = signal<CentroCusto[]>([]);
  protected readonly consulta = signal<ConsultaConciliacao | null>(null);
  protected readonly busca = signal('');
  protected readonly carregando = signal(false);
  protected readonly erro = signal<string | null>(null);
  private readonly carregouCompetencias = signal(false);
  protected readonly semDados = computed(() => this.carregouCompetencias() && this.competencias().length === 0);

  protected competencia = '';
  protected centroCustoId = '';
  protected status = '';

  protected readonly tabela = new TableModel();
  protected readonly paginacao = new PaginationModel();

  private readonly tplNome = viewChild.required<TemplateRef<unknown>>('tplNome');
  private readonly tplStatus = viewChild.required<TemplateRef<unknown>>('tplStatus');
  private readonly tplValor = viewChild.required<TemplateRef<unknown>>('tplValor');

  constructor() {
    this.paginacao.currentPage = 1;
    this.paginacao.pageLength = 50;
    this.paginacao.totalDataLength = 0;
    this.tabela.header = [
      new TableHeaderItem({ data: 'Centro de custo' }),
      new TableHeaderItem({ data: 'Matrícula' }),
      new TableHeaderItem({ data: 'Servidor' }),
      new TableHeaderItem({ data: 'Status' }),
      new TableHeaderItem({ data: 'Previsto (folha)' }),
      new TableHeaderItem({ data: 'Creditado' }),
      new TableHeaderItem({ data: 'Agência / Conta' }),
      new TableHeaderItem({ data: 'Ocorrência' }),
    ];
  }

  ngOnInit(): void {
    forkJoin({ competencias: this.api.competencias(), centros: this.api.centrosCusto() }).subscribe({
      next: ({ competencias, centros }) => {
        this.competencias.set(competencias);
        this.centros.set(centros);
        this.carregouCompetencias.set(true);
        if (competencias.length > 0) {
          this.competencia = competencias[0];
          this.consultar();
        }
      },
      error: (e) => this.erro.set(mensagemDeErro(e)),
    });
  }

  protected consultar(): void {
    if (!this.competencia) {
      return;
    }
    this.carregando.set(true);
    this.erro.set(null);
    const centro = this.centroCustoId ? Number(this.centroCustoId) : null;
    const status = (this.status || null) as StatusConciliacao | null;
    this.api.conciliacao(this.competencia, centro, status).subscribe({
      next: (c) => {
        this.consulta.set(c);
        this.paginacao.currentPage = 1;
        this.carregando.set(false);
        this.atualizarTabela();
      },
      error: (e) => {
        this.carregando.set(false);
        this.erro.set(mensagemDeErro(e));
      },
    });
  }

  protected rotulo(status: StatusConciliacao): string {
    return ROTULO_STATUS[status];
  }

  protected cor(status: StatusConciliacao): string {
    return COR_STATUS[status];
  }

  protected descricaoMotivo(motivo: MotivoDivergencia): string {
    return ROTULO_MOTIVO[motivo];
  }

  protected buscar(termo: string): void {
    this.busca.set(termo);
    this.paginacao.currentPage = 1;
    this.atualizarTabela();
  }

  protected paginar(pagina: number): void {
    this.paginacao.currentPage = pagina;
    this.atualizarTabela();
  }

  protected recalcular(): void {
    this.carregando.set(true);
    this.api.recalcular(this.competencia).subscribe({
      next: (t) => {
        this.notificacoes.sucesso('Conciliação recalculada.', `${t.total} registros, ${t.divergentes} divergências.`);
        this.consultar();
      },
      error: (e) => {
        this.carregando.set(false);
        this.notificacoes.erro('Falha ao recalcular.', mensagemDeErro(e));
      },
    });
  }

  private atualizarTabela(): void {
    const itens = filtrarItens(this.consulta()?.itens ?? [], this.busca());
    const tamanho = this.paginacao.pageLength ?? 50;
    this.paginacao.totalDataLength = itens.length;
    const inicio = (this.paginacao.currentPage - 1) * tamanho;
    this.tabela.data = itens.slice(inicio, inicio + tamanho).map((i) => [
      new TableItem({ data: i.centroCusto ? `${i.centroCusto.codigo} – ${i.centroCusto.descricao}` : 'Sem centro de custo' }),
      new TableItem({ data: i.matricula }),
      new TableItem({ data: i, template: this.tplNome() }),
      new TableItem({ data: i, template: this.tplStatus() }),
      new TableItem({ data: i.valorPrevisto, template: this.tplValor() }),
      new TableItem({ data: i.valorRetorno, template: this.tplValor() }),
      new TableItem({ data: i.conta ? (i.agencia ? `${i.agencia} / ${i.conta}` : i.conta) : '—' }),
      new TableItem({ data: i.codigosOcorrencia.join(', ') || '—' }),
    ]);
  }
}
