import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { adminGuard, autenticadoGuard } from './guards';
import { Sessao } from './modelos';

const CHAVE = 'controle-pagamento.sessao';

function sessao(parcial: Partial<Sessao['usuario']> = {}, expiraEmMs = 3_600_000): Sessao {
  return {
    token: 'token-de-teste',
    tipo: 'Bearer',
    expiraEm: new Date(Date.now() + expiraEmMs).toISOString(),
    usuario: { login: 'operador', nome: 'Operador', perfil: 'OPERADOR', trocaSenhaObrigatoria: false, ...parcial },
  };
}

function configurar(): void {
  TestBed.configureTestingModule({
    providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
  });
}

function guarda(guard: typeof autenticadoGuard, url = '/conciliacao'): boolean | UrlTree {
  return TestBed.runInInjectionContext(() =>
    guard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
  ) as boolean | UrlTree;
}

describe('autenticação no frontend', () => {
  beforeEach(() => sessionStorage.clear());
  afterEach(() => sessionStorage.clear());

  it('login guarda a sessão em sessionStorage, nunca em localStorage', () => {
    configurar();
    const auth = TestBed.inject(AuthService);
    const http = TestBed.inject(HttpTestingController);

    auth.login('operador', 'senha-qualquer').subscribe();
    const req = http.expectOne('/api/auth/login');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush(sessao());

    expect(auth.autenticado()).toBe(true);
    expect(sessionStorage.getItem(CHAVE)).toContain('token-de-teste');
    expect(JSON.stringify(localStorage)).not.toContain('token-de-teste');
  });

  it('login nunca leva o token, mesmo com sessão aberta (após trocar a senha o token antigo é inválido)', () => {
    sessionStorage.setItem(CHAVE, JSON.stringify(sessao()));
    configurar();
    const auth = TestBed.inject(AuthService);
    const http = TestBed.inject(HttpTestingController);

    auth.login('operador', 'senha-nova-qualquer').subscribe();
    const req = http.expectOne('/api/auth/login');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush(sessao());
  });

  it('restaura a sessão do sessionStorage, mas descarta sessão expirada', () => {
    sessionStorage.setItem(CHAVE, JSON.stringify(sessao({}, -1000)));
    configurar();
    expect(TestBed.inject(AuthService).autenticado()).toBe(false);

    TestBed.resetTestingModule();
    sessionStorage.setItem(CHAVE, JSON.stringify(sessao()));
    configurar();
    expect(TestBed.inject(AuthService).autenticado()).toBe(true);
  });

  it('interceptor envia o token só para /api e encerra a sessão em 401', () => {
    sessionStorage.setItem(CHAVE, JSON.stringify(sessao()));
    configurar();
    const auth = TestBed.inject(AuthService);
    const httpClient = TestBed.inject(HttpClient);
    const http = TestBed.inject(HttpTestingController);
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    httpClient.get('/api/centros-custo').subscribe({ error: () => undefined });
    httpClient.get('https://outro-site.example/dados').subscribe();
    const paraApi = http.expectOne('/api/centros-custo');
    const externa = http.expectOne('https://outro-site.example/dados');
    expect(paraApi.request.headers.get('Authorization')).toBe('Bearer token-de-teste');
    expect(externa.request.headers.has('Authorization')).toBe(false);

    paraApi.flush({ detail: 'token inválido' }, { status: 401, statusText: 'Unauthorized' });
    externa.flush({});
    expect(auth.autenticado()).toBe(false);
    expect(sessionStorage.getItem(CHAVE)).toBeNull();
    expect(navegar).toHaveBeenCalledWith(['/login'], { queryParams: { motivo: 'expirada' } });
  });

  it('guards: sem sessão vai para o login; troca pendente vai para a troca; operador não entra em área de ADMIN', () => {
    configurar();
    const router = TestBed.inject(Router);
    expect(router.serializeUrl(guarda(autenticadoGuard) as UrlTree)).toBe('/login?voltar=%2Fconciliacao');

    TestBed.resetTestingModule();
    sessionStorage.setItem(CHAVE, JSON.stringify(sessao({ trocaSenhaObrigatoria: true })));
    configurar();
    expect(TestBed.inject(Router).serializeUrl(guarda(autenticadoGuard) as UrlTree)).toBe('/trocar-senha');

    TestBed.resetTestingModule();
    sessionStorage.setItem(CHAVE, JSON.stringify(sessao()));
    configurar();
    expect(guarda(autenticadoGuard)).toBe(true);
    expect(TestBed.inject(Router).serializeUrl(guarda(adminGuard) as UrlTree)).toBe('/conciliacao');
  });
});
