import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { NotificationModule } from 'carbon-components-angular/notification';
import { NotificacoesService } from './core/notificacoes.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, NotificationModule],
  template: `
    <router-outlet />
    <div class="pilha-notificacoes" aria-live="polite">
      @for (aviso of notificacoes.avisos(); track aviso.id) {
        <cds-toast
          [notificationObj]="{
            type: aviso.tipo,
            title: aviso.titulo,
            subtitle: aviso.mensagem,
            caption: '',
            showClose: true,
          }"
          (close)="notificacoes.fechar(aviso.id)"
        />
      }
    </div>
  `,
})
export class App {
  protected readonly notificacoes = inject(NotificacoesService);
}
