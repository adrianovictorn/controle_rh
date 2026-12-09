import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Exige sessão; com troca de senha pendente, só a tela de troca é acessível (o servidor também bloqueia). */
export const autenticadoGuard: CanActivateFn = (_rota, estado) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!auth.autenticado()) {
    return router.createUrlTree(['/login'], { queryParams: { voltar: estado.url } });
  }
  if (auth.trocaSenhaObrigatoria()) {
    return router.createUrlTree(['/trocar-senha']);
  }
  return true;
};

export const adminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.admin() ? true : inject(Router).createUrlTree(['/conciliacao']);
};

export const sessaoGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.autenticado() ? true : inject(Router).createUrlTree(['/login']);
};

/** Quem já está logado não vê a tela de login. */
export const anonimoGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.autenticado() ? inject(Router).createUrlTree(['/conciliacao']) : true;
};
