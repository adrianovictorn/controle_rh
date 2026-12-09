import { Component, OnInit, TemplateRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { ButtonModule } from 'carbon-components-angular/button';
import { FileItem, FileUploaderModule } from 'carbon-components-angular/file-uploader';
import { InputModule } from 'carbon-components-angular/input';
import { ModalModule } from 'carbon-components-angular/modal';
import { NotificationModule } from 'carbon-components-angular/notification';
import { PaginationModel, PaginationModule } from 'carbon-components-angular/pagination';
import { TableHeaderItem, TableItem, TableModel, TableModule } from 'carbon-components-angular/table';
import { TagModule } from 'carbon-components-angular/tag';
import { TilesModule } from 'carbon-components-angular/tiles';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';
import { competencia, dataHora, moeda } from '../../core/formato';
import { Importacao, ResultadoImportacaoResumo, ResultadoImportacaoRetorno } from '../../core/modelos';
import { NotificacoesService } from '../../core/notificacoes.service';

type Tipo = 'resumo' | 'retorno';

@Component({
  selector: 'app-importacoes',
  imports: [FormsModule, RouterLink, ButtonModule, FileUploaderModule, InputModule, ModalModule, NotificationModule, PaginationModule, TableModule, TagModule, TilesModule],
  template: `
    <h1 class="cds--type-heading-05 pagina-titulo">Importações</h1>
    <p class="cds--type-body-01 pagina-descricao">
      Importe primeiro <strong>todos os resumos por centro de custo</strong> da competência (PDFs do sistema de folha)
      e depois o <strong>arquivo de retorno</strong> do banco. A conciliação é recalculada automaticamente a cada importação.
      Os arquivos são processados em memória e não ficam guardados no servidor.
    </p>

    <div class="cartoes">
      <cds-tile>
        <h2 class="cds--type-heading-03">1. Resumo da folha</h2>
        <cds-file-uploader
          title=""
          description="PDF “Servidores Provento X Desconto X Líquido”, até 10 MB."
          buttonText="Escolher PDF"
          buttonType="tertiary"
          [accept]="['.pdf']"
          [multiple]="false"
          [drop]="true"
          dropText="Arraste o PDF aqui ou clique para escolher"
          [(files)]="arquivosResumo"
        />
        <button cdsButton="primary" [disabled]="!selecionado('resumo') || enviando() !== null" (click)="importar('resumo')">
          {{ enviando() === 'resumo' ? 'Importando…' : 'Importar resumo' }}
        </button>
        @if (resultadoResumo(); as r) {
          <cds-inline-notification
            [notificationObj]="{
              type: r.avisos.length ? 'warning' : 'success',
              title: 'Resumo de ' + comp(r.competencia) + ' importado.',
              message: r.lancamentos + ' servidores em ' + r.centrosCusto + ' centros de custo (' + r.servidoresNovos + ' novos), líquido ' + valor(r.totalLiquido) + '.' + (r.lancamentosSubstituidos ? ' Substituiu ' + r.lancamentosSubstituidos + ' lançamentos de um resumo anterior.' : '') + (r.avisos.length ? ' Avisos: ' + r.avisos.join('; ') : ''),
              showClose: true,
              lowContrast: true,
            }"
          />
          @if (r.possiveisDesligamentos) {
            <cds-inline-notification
              [notificationObj]="{
                type: 'warning',
                title: r.possiveisDesligamentos + (r.possiveisDesligamentos === 1 ? ' servidor não consta' : ' servidores não constam') + ' neste resumo.',
                message: 'Estavam na folha anterior deste regime. Se foram desligados, confirme em Servidores; até lá continuam ativos.',
                showClose: false,
                lowContrast: true,
              }"
            />
            <a routerLink="/servidores" class="cds--link">Revisar possíveis desligamentos</a>
          }
          @if (r.transferencias.length) {
            <div>
              <h3 class="cds--type-heading-compact-01">Transferências de lotação ({{ r.transferencias.length }})</h3>
              <ul class="lista">
                @for (t of r.transferencias; track t.matricula) {
                  <li>{{ t.matricula }} – {{ t.nome }}: {{ t.de }} → {{ t.para }}</li>
                }
              </ul>
            </div>
          }
          @if (r.reativados.length) {
            <div>
              <h3 class="cds--type-heading-compact-01">Voltaram à folha e foram reativados ({{ r.reativados.length }})</h3>
              <ul class="lista">
                @for (s of r.reativados; track s.matricula) {
                  <li>{{ s.matricula }} – {{ s.nome }}</li>
                }
              </ul>
            </div>
          }
        }
      </cds-tile>

      <cds-tile>
        <h2 class="cds--type-heading-03">2. Retorno do banco</h2>
        <cds-file-uploader
          title=""
          description="Arquivo de RETORNO CNAB 200 do Bradesco (não a remessa)."
          buttonText="Escolher arquivo"
          buttonType="tertiary"
          [accept]="['.txt', '.ret']"
          [multiple]="false"
          [drop]="true"
          dropText="Arraste o arquivo aqui ou clique para escolher"
          [(files)]="arquivosRetorno"
        />
        <cds-text-label helperText="Normalmente deixe em branco: o sistema identifica a competência pela folha importada que confere com o retorno. Se informada e não conferir, a importação é recusada.">
          Competência (opcional)
          <input cdsText type="month" name="competencia" [(ngModel)]="competenciaRetorno" />
        </cds-text-label>
        <button cdsButton="primary" [disabled]="!selecionado('retorno') || enviando() !== null" (click)="importar('retorno')">
          {{ enviando() === 'retorno' ? 'Importando…' : 'Importar retorno' }}
        </button>
        @if (resultadoRetorno(); as r) {
          <cds-inline-notification
            [notificationObj]="{
              type: r.codigosDesconhecidos.length || r.conciliacao.divergentes ? 'warning' : 'success',
              title: 'Retorno do banco ' + r.banco + ' (' + comp(r.competencia) + ') importado.',
              message: 'Banco de origem: ' + r.banco + '. Competência definida ' + r.criterioCompetencia + '. ' + r.registros + ' créditos, ' + valor(r.valorTotal) + '. Conciliação: ' + r.conciliacao.pagos + ' pagos, ' + r.conciliacao.rejeitados + ' rejeitados, ' + r.conciliacao.pendentes + ' pendentes, ' + r.conciliacao.divergentes + ' divergentes.' + (r.codigosDesconhecidos.length ? ' Códigos de ocorrência não cadastrados: ' + r.codigosDesconhecidos.join(', ') + ' (créditos ficaram pendentes).' : ''),
              showClose: true,
              lowContrast: true,
            }"
          />
        }
      </cds-tile>
    </div>

    @if (erro()) {
      <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Arquivo não importado.', message: erro()!, showClose: true }" />
    }

    <h2 class="cds--type-heading-04 pagina-titulo">Histórico</h2>
    <cds-table-container>
      <cds-table [model]="tabela" [showSelectionColumn]="false" [sortable]="false" size="sm" [skeleton]="carregandoHistorico()"></cds-table>
      <cds-pagination [model]="paginacao" [itemsPerPageOptions]="[10, 20, 50]" (selectPage)="carregarHistorico($event)"></cds-pagination>
    </cds-table-container>

    <ng-template #tplStatus let-data="data">
      <cds-tag [type]="data.status === 'CONCLUIDA' ? 'green' : data.status === 'EXCLUIDA' ? 'gray' : 'red'" size="sm">
        {{ data.status === 'CONCLUIDA' ? 'Concluída' : data.status === 'EXCLUIDA' ? 'Excluída' : 'Rejeitada' }}
      </cds-tag>
      @if (data.status === 'EXCLUIDA') {
        <div class="cds--type-helper-text-01">em {{ quando(data.excluidaEm) }}{{ data.excluidaPor ? ' por ' + data.excluidaPor : '' }}</div>
      }
      @if (data.mensagemErro) {
        <div class="cds--type-helper-text-01">{{ data.mensagemErro }}</div>
      }
    </ng-template>

    <ng-template #tplAcoes let-data="data">
      @if (data.status === 'CONCLUIDA') {
        <button cdsButton="danger--ghost" size="sm" (click)="pedirExclusao(data)">Excluir</button>
      }
    </ng-template>

    <cds-modal [open]="excluindo() !== null" size="sm" (overlaySelected)="excluindo.set(null)">
      <cds-modal-header (closeSelect)="excluindo.set(null)">
        <h3 cdsModalHeaderHeading>Excluir importação?</h3>
      </cds-modal-header>
      @if (excluindo(); as i) {
        <section cdsModalContent>
          <p class="cds--type-body-01">
            <strong>{{ i.tipo === 'RESUMO_FOLHA' ? 'Resumo da folha' : 'Retorno bancário' }}</strong> “{{ i.nomeArquivo }}”,
            competência {{ comp(i.competencia) }}, {{ i.totalRegistros }} registros.
          </p>
          <p class="cds--type-body-01">
            @if (i.tipo === 'RESUMO_FOLHA') {
              Os lançamentos deste resumo serão apagados e a lotação dos servidores volta à da folha mais recente que sobrar.
            } @else {
              Os créditos deste retorno serão apagados; os servidores voltam a aparecer como sem crédito.
            }
            A conciliação é recalculada. O cadastro de servidores e centros de custo não é apagado.
            A linha fica no histórico como excluída e o arquivo pode ser importado de novo.
          </p>
        </section>
      }
      <cds-modal-footer>
        <button cdsButton="secondary" (click)="excluindo.set(null)">Cancelar</button>
        <button cdsButton="danger" [disabled]="confirmandoExclusao()" (click)="excluir()">{{ confirmandoExclusao() ? 'Excluindo…' : 'Excluir' }}</button>
      </cds-modal-footer>
    </cds-modal>
  `,
  styles: `
    .cartoes {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(22rem, 1fr));
      gap: 1rem;
      margin-bottom: 1rem;
    }
    cds-tile { display: flex; flex-direction: column; gap: 1rem; }
    .lista { margin: 0.5rem 0 0 1.25rem; list-style: disc; font-size: 0.875rem; max-height: 12rem; overflow-y: auto; }
  `,
})
export class ImportacoesComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly notificacoes = inject(NotificacoesService);
  protected readonly auth = inject(AuthService);

  protected arquivosResumo = new Set<FileItem>();
  protected arquivosRetorno = new Set<FileItem>();
  protected competenciaRetorno = '';
  protected readonly enviando = signal<Tipo | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly resultadoResumo = signal<ResultadoImportacaoResumo | null>(null);
  protected readonly resultadoRetorno = signal<ResultadoImportacaoRetorno | null>(null);
  protected readonly carregandoHistorico = signal(false);

  protected readonly tabela = new TableModel();
  protected readonly paginacao = new PaginationModel();
  private readonly tplStatus = viewChild.required<TemplateRef<unknown>>('tplStatus');
  private readonly tplAcoes = viewChild.required<TemplateRef<unknown>>('tplAcoes');
  protected readonly excluindo = signal<Importacao | null>(null);
  protected readonly confirmandoExclusao = signal(false);
  protected readonly quando = dataHora;

  protected readonly comp = competencia;
  protected readonly valor = moeda;

  constructor() {
    this.paginacao.currentPage = 1;
    this.paginacao.pageLength = 20;
    this.paginacao.totalDataLength = 0;
    this.tabela.header = [
      new TableHeaderItem({ data: 'Data' }),
      new TableHeaderItem({ data: 'Tipo' }),
      new TableHeaderItem({ data: 'Arquivo' }),
      new TableHeaderItem({ data: 'Banco / regime' }),
      new TableHeaderItem({ data: 'Competência' }),
      new TableHeaderItem({ data: 'Status' }),
      new TableHeaderItem({ data: 'Registros' }),
      new TableHeaderItem({ data: 'Valor' }),
      new TableHeaderItem({ data: 'Divergências' }),
      new TableHeaderItem({ data: 'Usuário' }),
      ...(this.auth.admin() ? [new TableHeaderItem({ data: '' })] : []),
    ];
  }

  ngOnInit(): void {
    this.carregarHistorico(1);
  }

  protected selecionado(tipo: Tipo): boolean {
    return (tipo === 'resumo' ? this.arquivosResumo : this.arquivosRetorno).size > 0;
  }

  protected importar(tipo: Tipo): void {
    const conjunto = tipo === 'resumo' ? this.arquivosResumo : this.arquivosRetorno;
    const item = [...conjunto][0];
    if (!item) {
      return;
    }
    item.state = 'upload';
    this.enviando.set(tipo);
    this.erro.set(null);
    const envio: Observable<ResultadoImportacaoResumo | ResultadoImportacaoRetorno> =
      tipo === 'resumo' ? this.api.importarResumo(item.file) : this.api.importarRetorno(item.file, this.competenciaRetorno || null);

    envio.subscribe({
      next: (r) => {
        item.state = 'complete';
        item.uploaded = true;
        if (tipo === 'resumo') {
          this.resultadoResumo.set(r as ResultadoImportacaoResumo);
          this.arquivosResumo = new Set();
        } else {
          this.resultadoRetorno.set(r as ResultadoImportacaoRetorno);
          this.arquivosRetorno = new Set();
          this.competenciaRetorno = '';
        }
        this.enviando.set(null);
        this.notificacoes.sucesso('Importação concluída.');
        this.carregarHistorico(1);
      },
      error: (e) => {
        item.state = 'edit';
        item.invalid = true;
        item.invalidTitle = 'Arquivo recusado';
        item.invalidText = mensagemDeErro(e);
        this.enviando.set(null);
        this.erro.set(mensagemDeErro(e));
        this.carregarHistorico(1); // tentativas recusadas também ficam no histórico
      },
    });
  }

  protected pedirExclusao(i: Importacao): void {
    this.excluindo.set(i);
  }

  protected excluir(): void {
    const i = this.excluindo();
    if (!i) {
      return;
    }
    this.confirmandoExclusao.set(true);
    this.api.excluirImportacao(i.id).subscribe({
      next: () => {
        this.confirmandoExclusao.set(false);
        this.excluindo.set(null);
        this.notificacoes.sucesso('Importação excluída e conciliação recalculada.');
        this.carregarHistorico(this.paginacao.currentPage);
      },
      error: (e) => {
        this.confirmandoExclusao.set(false);
        this.excluindo.set(null);
        this.notificacoes.erro('Não foi possível excluir.', mensagemDeErro(e));
      },
    });
  }

  protected carregarHistorico(pagina: number): void {
    this.carregandoHistorico.set(true);
    const tamanho = this.paginacao.pageLength ?? 20;
    this.api.historico(pagina - 1, tamanho).subscribe({
      next: (p) => {
        this.paginacao.currentPage = pagina;
        this.paginacao.totalDataLength = p.page.totalElements;
        this.tabela.data = p.content.map((i: Importacao) => [
          new TableItem({ data: dataHora(i.importadoEm) }),
          new TableItem({ data: i.tipo === 'RESUMO_FOLHA' ? 'Resumo da folha' : 'Retorno bancário' }),
          new TableItem({ data: i.nomeArquivo }),
          new TableItem({ data: i.banco ?? i.regime ?? '—' }),
          new TableItem({ data: competencia(i.competencia) }),
          new TableItem({ data: i, template: this.tplStatus() }),
          new TableItem({ data: i.totalRegistros }),
          new TableItem({ data: moeda(i.valorTotal) }),
          new TableItem({ data: i.status === 'CONCLUIDA' ? i.qtdDivergencias : '—' }),
          new TableItem({ data: i.usuario ?? '—' }),
          ...(this.auth.admin() ? [new TableItem({ data: i, template: this.tplAcoes() })] : []),
        ]);
        this.carregandoHistorico.set(false);
      },
      error: (e) => {
        this.carregandoHistorico.set(false);
        this.notificacoes.erro('Falha ao carregar o histórico.', mensagemDeErro(e));
      },
    });
  }
}
