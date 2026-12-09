import { Routes } from '@angular/router';
import { adminGuard, anonimoGuard, autenticadoGuard, sessaoGuard } from './core/guards';

export const routes: Routes = [
  {
    path: 'login',
    title: 'Entrar · Controle de Pagamento',
    canActivate: [anonimoGuard],
    loadComponent: () => import('./paginas/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'trocar-senha',
    title: 'Trocar senha · Controle de Pagamento',
    canActivate: [sessaoGuard],
    loadComponent: () => import('./paginas/trocar-senha/trocar-senha.component').then((m) => m.TrocarSenhaComponent),
  },
  {
    path: '',
    canActivate: [autenticadoGuard],
    canActivateChild: [autenticadoGuard],
    loadComponent: () => import('./layout/shell.component').then((m) => m.ShellComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'conciliacao' },
      {
        path: 'conciliacao',
        title: 'Conciliação · Controle de Pagamento',
        loadComponent: () => import('./paginas/conciliacao/conciliacao.component').then((m) => m.ConciliacaoComponent),
      },
      {
        path: 'importacoes',
        title: 'Importações · Controle de Pagamento',
        loadComponent: () => import('./paginas/importacoes/importacoes.component').then((m) => m.ImportacoesComponent),
      },
      {
        path: 'relatorios',
        title: 'Relatórios · Controle de Pagamento',
        loadComponent: () => import('./paginas/relatorios/relatorios.component').then((m) => m.RelatoriosComponent),
      },
      {
        path: 'servidores',
        title: 'Servidores · Controle de Pagamento',
        loadComponent: () => import('./paginas/servidores/servidores.component').then((m) => m.ServidoresComponent),
      },
      {
        path: 'centros-custo',
        title: 'Centros de custo · Controle de Pagamento',
        loadComponent: () => import('./paginas/centros-custo/centros-custo.component').then((m) => m.CentrosCustoComponent),
      },
      {
        path: 'usuarios',
        title: 'Usuários · Controle de Pagamento',
        canActivate: [adminGuard],
        loadComponent: () => import('./paginas/usuarios/usuarios.component').then((m) => m.UsuariosComponent),
      },
      {
        path: 'codigos-ocorrencia',
        title: 'Códigos de ocorrência · Controle de Pagamento',
        canActivate: [adminGuard],
        loadComponent: () => import('./paginas/codigos-ocorrencia/codigos-ocorrencia.component').then((m) => m.CodigosOcorrenciaComponent),
      },
    ],
  },
  { path: '**', redirectTo: 'conciliacao' },
];
