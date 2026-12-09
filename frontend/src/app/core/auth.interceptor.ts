import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

const URL_LOGIN = '/api/auth/login';

/**
 * Envia o token só para a própria API (/api) e encerra a sessão quando o servidor responde 401
 * (token expirado, senha trocada em outra aba, usuário desativado).
 *
 * O login nunca leva token: logo após uma troca de senha o token antigo já é inválido, e o filtro JWT
 * do servidor recusaria a requisição antes mesmo de verificar a senha.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const paraApi = req.url.startsWith('/api/');
  const ehLogin = req.url === URL_LOGIN;
  const token = auth.token();
  const autenticada = paraApi && !ehLogin && token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

  return next(autenticada).pipe(
    catchError((erro: unknown) => {
      if (erro instanceof HttpErrorResponse && erro.status === 401 && paraApi && !ehLogin && auth.autenticado()) {
        auth.logout('expirada');
      }
      return throwError(() => erro);
    }),
  );
};
