import { Component, OnInit, TemplateRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, Subject, debounceTime } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ButtonModule } from 'carbon-components-angular/button';
import { CheckboxModule } from 'carbon-components-angular/checkbox';
import { InputModule } from 'carbon-components-angular/input';
import { ModalModule } from 'carbon-components-angular/modal';
import { NotificationModule } from 'carbon-components-angular/notification';
import { PaginationModel, PaginationModule } from 'carbon-components-angular/pagination';
import { SelectModule } from 'carbon-components-angular/select';
import { TableHeaderItem, TableItem, TableModel, TableModule } from 'carbon-components-angular/table';
import { TagModule } from 'carbon-components-angular/tag';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { mensagemDeErro } from '../../core/erros';
import { competencia } from '../../core/formato';
import { Ausencia, CentroCusto, Servidor, ServidorRequisicao } from '../../core/modelos';
import { NotificacoesService } from '../../core/notificacoes.service';

function formularioVazio(): ServidorRequisicao {
  return { matricula: '', nome: '', cpf: '', cargo: '', cargoExercido: '', regime: '', centroCustoId: null, ativo: true, removerCpf: false };
}

@Component({
  selector: 'app-servidores',
  imports: [FormsModule, ButtonModule, CheckboxModule, InputModule, ModalModule, NotificationModule, PaginationModule, SelectModule, TableModule, TagModule],
  template: `
    <h1 class="cds--type-heading-05 pagina-titulo">Servidores</h1>
    <p class="cds--type-body-01 pagina-descricao">
      Cadastro alimentado pela importação do resumo da folha. O CPF é opcional e sempre exibido mascarado.
    </p>

    @if (ausencias().length) {
      <section class="ausencias">
        <cds-inline-notification
          [notificationObj]="{
            type: 'warning',
            title: 'Possíveis desligamentos (' + ausencias().length + ')',
            message: 'Estes servidores estavam na folha anterior do seu regime e não aparecem na mais recente. Antes de confirmar, verifique se todos os resumos do mês já foram importados. Desligados deixam de ser esperados na conciliação e nos relatórios dos meses seguintes; se voltarem a aparecer num resumo, são reativados.',
            showClose: false,
            lowContrast: true,
          }"
        />
        <cds-table-container>
          <cds-table [model]="tabelaAusencias" [showSelectionColumn]="false" [sortable]="false" size="sm"></cds-table>
        </cds-table-container>
      </section>
    }

    <div class="barra-filtros">
      <cds-text-label>
        Buscar
        <input cdsText placeholder="Nome ou matrícula" [ngModel]="busca" (ngModelChange)="buscar($event)" />
      </cds-text-label>
      <cds-select label="Centro de custo" [(ngModel)]="centroCustoId" (valueChange)="carregar(1)">
        <option value="">Todos</option>
        @for (cc of centros(); track cc.id) {
          <option [value]="cc.id">{{ cc.codigo }} – {{ cc.descricao }}</option>
        }
      </cds-select>
      <cds-select label="Situação" [(ngModel)]="ativo" (valueChange)="carregar(1)">
        <option value="">Todos</option>
        <option value="true">Ativos</option>
        <option value="false">Inativos</option>
      </cds-select>
      @if (auth.admin()) {
        <button cdsButton="primary" (click)="novo()">Novo servidor</button>
      }
    </div>

    <cds-table-container>
      <cds-table [model]="tabela" [showSelectionColumn]="false" [sortable]="false" size="sm" [skeleton]="carregando()"></cds-table>
      <cds-pagination [model]="paginacao" [itemsPerPageOptions]="[25, 50, 100]" (selectPage)="carregar($event)"></cds-pagination>
    </cds-table-container>

    <ng-template #tplAtivo let-data="data">
      <cds-tag [type]="data.ativo ? 'green' : 'gray'" size="sm">
        {{ data.ativo ? 'Ativo' : data.desligadoEm ? 'Desligado desde ' + comp(data.desligadoEm) : 'Inativo' }}
      </cds-tag>
    </ng-template>
    <ng-template #tplDecisao let-data="data">
      @if (auth.admin()) {
        <button cdsButton="danger--ghost" size="sm" [disabled]="decidindo() === data.servidorId" (click)="desligar(data)">Confirmar desligamento</button>
        <button cdsButton="ghost" size="sm" [disabled]="decidindo() === data.servidorId" (click)="manterAtivo(data)">Manter ativo</button>
      } @else {
        <span class="cds--type-helper-text-01">Aguardando o administrador</span>
      }
    </ng-template>
    <ng-template #tplAcoes let-data="data">
      <button cdsButton="ghost" size="sm" (click)="editar(data)">Editar</button>
    </ng-template>

    <cds-modal [open]="modalAberto()" size="md" [hasScrollingContent]="true" (overlaySelected)="fechar()">
      <cds-modal-header (closeSelect)="fechar()">
        <h3 cdsModalHeaderHeading>{{ editandoId() === null ? 'Novo servidor' : 'Editar servidor' }}</h3>
      </cds-modal-header>
      <section cdsModalContent [hasForm]="true">
        @if (erroForm()) {
          <cds-inline-notification [notificationObj]="{ type: 'error', title: 'Não foi possível salvar.', message: erroForm()!, showClose: false, lowContrast: true }" />
        }
        <form class="formulario" id="form-servidor" (ngSubmit)="salvar()">
          <cds-text-label helperText="Como no sistema de folha, sem zeros à esquerda.">
            Matrícula
            <input cdsText name="matricula" required inputmode="numeric" [(ngModel)]="form.matricula" />
          </cds-text-label>
          <cds-text-label>
            Nome
            <input cdsText name="nome" required maxlength="120" [(ngModel)]="form.nome" />
          </cds-text-label>
          <cds-text-label [helperText]="editandoId() === null ? 'Opcional.' : 'Deixe vazio para manter o CPF atual (' + (cpfAtual() ?? 'não informado') + ').'">
            CPF
            <input cdsText name="cpf" inputmode="numeric" autocomplete="off" [(ngModel)]="form.cpf" />
          </cds-text-label>
          @if (editandoId() !== null && cpfAtual()) {
            <cds-checkbox name="removerCpf" [(ngModel)]="form.removerCpf">Remover o CPF cadastrado</cds-checkbox>
          }
          <cds-select label="Centro de custo" name="centroCustoId" [(ngModel)]="centroForm">
            <option value="" disabled>Selecione</option>
            @for (cc of centros(); track cc.id) {
              <option [value]="cc.id">{{ cc.codigo }} – {{ cc.descricao }}</option>
            }
          </cds-select>
          <cds-text-label>
            Cargo
            <input cdsText name="cargo" maxlength="120" [(ngModel)]="form.cargo" />
          </cds-text-label>
          <cds-text-label>
            Cargo exercido
            <input cdsText name="cargoExercido" maxlength="120" [(ngModel)]="form.cargoExercido" />
          </cds-text-label>
          <cds-text-label>
            Regime
            <input cdsText name="regime" maxlength="60" [(ngModel)]="form.regime" />
          </cds-text-label>
          <cds-checkbox name="ativo" [(ngModel)]="form.ativo">Servidor ativo</cds-checkbox>
        </form>
      </section>
      <cds-modal-footer>
        <button cdsButton="secondary" (click)="fechar()">Cancelar</button>
        <button cdsButton="primary" type="submit" form="form-servidor" [disabled]="salvando()">{{ salvando() ? 'Salvando…' : 'Salvar' }}</button>
      </cds-modal-footer>
    </cds-modal>
  `,
  styles: `
    .ausencias { display: flex; flex-direction: column; gap: 0.5rem; margin-bottom: 1.5rem; }
  `,
})
export class ServidoresComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly notificacoes = inject(NotificacoesService);
  protected readonly auth = inject(AuthService);

  protected readonly centros = signal<CentroCusto[]>([]);
  protected readonly carregando = signal(false);
  protected busca = '';
  protected centroCustoId = '';
  protected ativo = '';
  private readonly buscas = new Subject<string>();

  protected readonly tabela = new TableModel();
  protected readonly paginacao = new PaginationModel();
  private readonly tplAtivo = viewChild.required<TemplateRef<unknown>>('tplAtivo');
  private readonly tplAcoes = viewChild.required<TemplateRef<unknown>>('tplAcoes');
  private readonly tplDecisao = viewChild.required<TemplateRef<unknown>>('tplDecisao');

  protected readonly ausencias = signal<Ausencia[]>([]);
  protected readonly tabelaAusencias = new TableModel();
  protected readonly decidindo = signal<number | null>(null);
  protected readonly comp = competencia;

  protected readonly modalAberto = signal(false);
  protected readonly editandoId = signal<number | null>(null);
  protected readonly cpfAtual = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly erroForm = signal<string | null>(null);
  protected form: ServidorRequisicao = formularioVazio();
  /** Valor do select (texto); convertido para número ao salvar. */
  protected centroForm = '';

  constructor() {
    this.paginacao.currentPage = 1;
    this.paginacao.pageLength = 50;
    this.paginacao.totalDataLength = 0;
    const colunas = ['Matrícula', 'Nome', 'CPF', 'Cargo', 'Centro de custo', 'Regime', 'Situação'];
    if (this.auth.admin()) {
      colunas.push('');
    }
    this.tabela.header = colunas.map((c) => new TableHeaderItem({ data: c }));
    this.tabelaAusencias.header = ['Matrícula', 'Nome', 'Centro de custo', 'Regime', 'Última folha', 'Ausente em', '']
      .map((c) => new TableHeaderItem({ data: c }));
    this.buscas.pipe(debounceTime(300), takeUntilDestroyed()).subscribe(() => this.carregar(1));
  }

  ngOnInit(): void {
    this.api.centrosCusto().subscribe((c) => this.centros.set(c));
    this.carregar(1);
    this.carregarAusencias();
  }

  protected carregarAusencias(): void {
    this.api.ausencias().subscribe({
      next: (lista) => {
        this.ausencias.set(lista);
        this.tabelaAusencias.data = lista.map((a) => [
          new TableItem({ data: a.matricula }),
          new TableItem({ data: a.nome }),
          new TableItem({ data: `${a.centroCusto.codigo} – ${a.centroCusto.descricao}` }),
          new TableItem({ data: a.regime }),
          new TableItem({ data: competencia(a.ultimaCompetencia) }),
          new TableItem({ data: competencia(a.competenciaAusente) }),
          new TableItem({ data: a, template: this.tplDecisao() }),
        ]);
      },
      error: (e) => this.notificacoes.erro('Falha ao verificar ausências na folha.', mensagemDeErro(e)),
    });
  }

  protected desligar(a: Ausencia): void {
    this.decidir(a, this.api.desligarServidor(a.servidorId, a.competenciaAusente),
      `${a.nome} desligado a partir de ${competencia(a.competenciaAusente)}.`);
  }

  protected manterAtivo(a: Ausencia): void {
    this.decidir(a, this.api.manterServidorAtivo(a.servidorId, a.competenciaAusente), `${a.nome} mantido ativo.`);
  }

  private decidir(a: Ausencia, acao: Observable<Servidor>, mensagem: string): void {
    this.decidindo.set(a.servidorId);
    acao.subscribe({
      next: () => {
        this.decidindo.set(null);
        this.notificacoes.sucesso(mensagem);
        this.carregarAusencias();
        this.carregar(this.paginacao.currentPage);
      },
      error: (e) => {
        this.decidindo.set(null);
        this.notificacoes.erro('Não foi possível registrar.', mensagemDeErro(e));
      },
    });
  }

  protected buscar(termo: string): void {
    this.busca = termo;
    this.buscas.next(termo);
  }

  protected carregar(pagina: number): void {
    this.carregando.set(true);
    this.api
      .servidores({
        centroCustoId: this.centroCustoId ? Number(this.centroCustoId) : null,
        ativo: this.ativo === '' ? null : this.ativo === 'true',
        busca: this.busca,
        pagina: pagina - 1,
        tamanho: this.paginacao.pageLength ?? 50,
      })
      .subscribe({
        next: (p) => {
          this.paginacao.currentPage = pagina;
          this.paginacao.totalDataLength = p.page.totalElements;
          this.tabela.data = p.content.map((s) => this.linha(s));
          this.carregando.set(false);
        },
        error: (e) => {
          this.carregando.set(false);
          this.notificacoes.erro('Falha ao carregar servidores.', mensagemDeErro(e));
        },
      });
  }

  protected novo(): void {
    this.form = formularioVazio();
    this.centroForm = '';
    this.editandoId.set(null);
    this.cpfAtual.set(null);
    this.abrir();
  }

  protected editar(s: Servidor): void {
    this.form = {
      matricula: s.matricula,
      nome: s.nome,
      cpf: '',
      cargo: s.cargo ?? '',
      cargoExercido: s.cargoExercido ?? '',
      regime: s.regime ?? '',
      centroCustoId: s.centroCusto.id,
      ativo: s.ativo,
      removerCpf: false,
    };
    this.centroForm = String(s.centroCusto.id);
    this.editandoId.set(s.id);
    this.cpfAtual.set(s.cpf);
    this.abrir();
  }

  protected salvar(): void {
    this.form.centroCustoId = this.centroForm ? Number(this.centroForm) : null;
    if (!this.form.matricula.trim() || !this.form.nome.trim() || this.form.centroCustoId === null) {
      this.erroForm.set('Preencha matrícula, nome e centro de custo.');
      return;
    }
    this.salvando.set(true);
    this.erroForm.set(null);
    const dados: ServidorRequisicao = { ...this.form, cpf: this.form.cpf?.trim() || null };
    this.api.salvarServidor(this.editandoId(), dados).subscribe({
      next: () => {
        this.salvando.set(false);
        this.fechar();
        this.notificacoes.sucesso('Servidor salvo.');
        this.carregar(this.paginacao.currentPage);
      },
      error: (e) => {
        this.salvando.set(false);
        this.erroForm.set(mensagemDeErro(e));
      },
    });
  }

  protected fechar(): void {
    this.modalAberto.set(false);
    this.form = formularioVazio(); // não deixa CPF digitado em memória
  }

  private abrir(): void {
    this.erroForm.set(null);
    this.modalAberto.set(true);
  }

  private linha(s: Servidor): TableItem[] {
    const linha = [
      new TableItem({ data: s.matricula }),
      new TableItem({ data: s.nome }),
      new TableItem({ data: s.cpf ?? '—' }),
      new TableItem({ data: s.cargo ?? '—' }),
      new TableItem({ data: `${s.centroCusto.codigo} – ${s.centroCusto.descricao}` }),
      new TableItem({ data: s.regime ?? '—' }),
      new TableItem({ data: s, template: this.tplAtivo() }),
    ];
    if (this.auth.admin()) {
      linha.push(new TableItem({ data: s, template: this.tplAcoes() }));
    }
    return linha;
  }
}
