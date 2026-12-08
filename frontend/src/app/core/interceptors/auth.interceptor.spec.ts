import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { of, throwError } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from '../auth/auth.service';
import { SessionStore } from '../auth/session-store';
import { BASE_PATH } from '../api';

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let sessionStore: SessionStore;
  let authService: AuthService;

  const basePath = 'http://api.test';

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        SessionStore,
        {
          provide: AuthService,
          useValue: {
            refreshPlatform: vi.fn(),
            refreshApp: vi.fn(),
          },
        },
        { provide: BASE_PATH, useValue: basePath },
      ],
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
    sessionStore = TestBed.inject(SessionStore);
    authService = TestBed.inject(AuthService);
  });

  afterEach(() => {
    httpMock.verify();
    sessionStore.clearAllSessions();
    sessionStore.setActiveScope(null);
  });

  it('1. adds platform token to /api/v1/apps when active scope is platform even if app token exists', () => {
    sessionStore.setPlatformSession('plat-token');
    sessionStore.setAppSession('acme', 'app-token');
    sessionStore.setActiveScope({ kind: 'platform' });

    http.get(`${basePath}/api/v1/apps`).subscribe();

    const req = httpMock.expectOne(`${basePath}/api/v1/apps`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer plat-token');
    req.flush([]);
  });

  it('2. adds acme app token to /api/v1/me when active scope is app: acme', () => {
    sessionStore.setPlatformSession('plat-token');
    sessionStore.setAppSession('acme', 'acme-token');
    sessionStore.setActiveScope({ kind: 'app', appSlug: 'acme' });

    http.get(`${basePath}/api/v1/me`).subscribe();

    const req = httpMock.expectOne(`${basePath}/api/v1/me`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer acme-token');
    req.flush({});
  });

  it('3. does not add Authorization header to /api/v1/me when active scope is null', () => {
    sessionStore.setPlatformSession('plat-token');
    sessionStore.setAppSession('acme', 'acme-token');
    sessionStore.setActiveScope(null);

    http.get(`${basePath}/api/v1/me`).subscribe();

    const req = httpMock.expectOne(`${basePath}/api/v1/me`);
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('4. never adds header to external URL https://example.com/x', () => {
    sessionStore.setPlatformSession('plat-token');
    sessionStore.setActiveScope({ kind: 'platform' });

    http.get('https://example.com/x').subscribe();

    const req = httpMock.expectOne('https://example.com/x');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('5. does not add header to /v1/acme/auth/token, /v1/acme/auth/logout, and /v1/platform/auth/refresh regardless of scope', () => {
    sessionStore.setPlatformSession('plat-token');
    sessionStore.setAppSession('acme', 'acme-token');
    sessionStore.setActiveScope({ kind: 'app', appSlug: 'acme' });

    http.post(`${basePath}/v1/acme/auth/token`, {}).subscribe();
    const tokenReq = httpMock.expectOne(`${basePath}/v1/acme/auth/token`);
    expect(tokenReq.request.headers.has('Authorization')).toBe(false);
    tokenReq.flush({});

    http.post(`${basePath}/v1/acme/auth/logout`, {}).subscribe();
    const logoutReq = httpMock.expectOne(`${basePath}/v1/acme/auth/logout`);
    expect(logoutReq.request.headers.has('Authorization')).toBe(false);
    logoutReq.flush({});

    sessionStore.setActiveScope({ kind: 'platform' });
    http.post(`${basePath}/v1/platform/auth/refresh`, {}).subscribe();
    const refreshReq = httpMock.expectOne(`${basePath}/v1/platform/auth/refresh`);
    expect(refreshReq.request.headers.has('Authorization')).toBe(false);
    refreshReq.flush({});
  });

  it('6. does not add header to /acme/.well-known/jwks.json', () => {
    sessionStore.setAppSession('acme', 'acme-token');
    sessionStore.setActiveScope({ kind: 'app', appSlug: 'acme' });

    http.get(`${basePath}/acme/.well-known/jwks.json`).subscribe();

    const req = httpMock.expectOne(`${basePath}/acme/.well-known/jwks.json`);
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('7. triggers single refresh and retries both requests with new token on concurrent 401s', () => {
    sessionStore.setPlatformSession('expired-token');
    sessionStore.setActiveScope({ kind: 'platform' });

    vi.spyOn(authService, 'refreshPlatform').mockReturnValue(of('new-token'));

    let res1: unknown = null;
    let res2: unknown = null;

    http.get(`${basePath}/api/v1/users`).subscribe((data) => (res1 = data));
    http.get(`${basePath}/api/v1/settings`).subscribe((data) => (res2 = data));

    const req1 = httpMock.expectOne(`${basePath}/api/v1/users`);
    const req2 = httpMock.expectOne(`${basePath}/api/v1/settings`);

    expect(req1.request.headers.get('Authorization')).toBe('Bearer expired-token');
    expect(req2.request.headers.get('Authorization')).toBe('Bearer expired-token');

    req1.flush({ message: 'Token expired' }, { status: 401, statusText: 'Unauthorized' });
    req2.flush({ message: 'Token expired' }, { status: 401, statusText: 'Unauthorized' });

    const retry1 = httpMock.expectOne(`${basePath}/api/v1/users`);
    const retry2 = httpMock.expectOne(`${basePath}/api/v1/settings`);

    expect(retry1.request.headers.get('Authorization')).toBe('Bearer new-token');
    expect(retry2.request.headers.get('Authorization')).toBe('Bearer new-token');

    retry1.flush({ ok: 1 });
    retry2.flush({ ok: 2 });

    expect(res1).toEqual({ ok: 1 });
    expect(res2).toEqual({ ok: 2 });
  });

  it('8. returns the original 401 error to caller when refresh fails', () => {
    sessionStore.setPlatformSession('expired-token');
    sessionStore.setActiveScope({ kind: 'platform' });

    vi.spyOn(authService, 'refreshPlatform').mockReturnValue(
      throwError(() => new Error('Refresh failed')),
    );

    let caughtError: any = null;
    http.get(`${basePath}/api/v1/me`).subscribe({
      next: () => {},
      error: (err) => {
        caughtError = err;
      },
    });

    const req = httpMock.expectOne(`${basePath}/api/v1/me`);
    req.flush({ message: 'Unauthorized' }, { status: 401, statusText: 'Unauthorized' });

    expect(caughtError).toBeTruthy();
    expect(caughtError.status).toBe(401);
  });
});
