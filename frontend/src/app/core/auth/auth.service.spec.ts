import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { AuthService } from './auth.service';
import { SessionStore } from './session-store';
import { BASE_PATH } from '../api';

describe('AuthService', () => {
  let service: AuthService;
  let httpTesting: HttpTestingController;
  let sessionStore: SessionStore;
  let router: Router;

  const basePath = 'http://api.test';

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        AuthService,
        SessionStore,
        { provide: BASE_PATH, useValue: basePath },
        {
          provide: Router,
          useValue: {
            navigate: vi.fn(),
          },
        },
      ],
    });

    service = TestBed.inject(AuthService);
    httpTesting = TestBed.inject(HttpTestingController);
    sessionStore = TestBed.inject(SessionStore);
    router = TestBed.inject(Router);
  });

  afterEach(() => {
    httpTesting.verify();
    localStorage.clear();
  });

  it('refreshApp("acme") sends POST to /acme/auth/refresh with console_acme and stored refresh token', () => {
    sessionStore.setAppSession('acme', 'old-access', 'stored-refresh-token');

    let responseToken = '';
    service.refreshApp('acme').subscribe((token) => {
      responseToken = token;
    });

    const req = httpTesting.expectOne(`${basePath}/acme/auth/refresh`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      clientId: 'console_acme',
      refreshToken: 'stored-refresh-token',
    });

    req.flush({ accessToken: 'new-access-token', refreshToken: 'new-refresh-token' });

    expect(responseToken).toBe('new-access-token');
    expect(sessionStore.getAppAccessToken('acme')).toBe('new-access-token');
    expect(sessionStore.getAppRefreshToken('acme')).toBe('new-refresh-token');
  });

  it('concurrent calls to refreshApp("acme") produce a single HTTP request', () => {
    sessionStore.setAppSession('acme', 'old-access', 'stored-refresh-token');

    let token1 = '';
    let token2 = '';
    service.refreshApp('acme').subscribe((t) => (token1 = t));
    service.refreshApp('acme').subscribe((t) => (token2 = t));

    const req = httpTesting.expectOne(`${basePath}/acme/auth/refresh`);
    expect(req.request.method).toBe('POST');

    req.flush({ accessToken: 'shared-token', refreshToken: 'shared-refresh' });

    expect(token1).toBe('shared-token');
    expect(token2).toBe('shared-token');
  });

  it('logoutApp("acme") request body contains clientId: console_acme and clears session after completion', () => {
    sessionStore.setAppSession('acme', 'access-token', 'refresh-token-acme');

    let completed = false;
    service.logoutApp('acme').subscribe(() => {
      completed = true;
    });

    const req = httpTesting.expectOne(`${basePath}/acme/auth/logout`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      clientId: 'console_acme',
      refreshToken: 'refresh-token-acme',
    });

    req.flush(null, { status: 204, statusText: 'No Content' });

    expect(completed).toBe(true);
    expect(sessionStore.getAppRefreshToken('acme')).toBeNull();
    expect(sessionStore.getAppAccessToken('acme')).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/acme/login']);
  });

  it('logoutPlatform() subscription produces POST /platform/auth/logout request', () => {
    sessionStore.setPlatformSession('plat-access', 'plat-refresh');

    let completed = false;
    service.logoutPlatform().subscribe(() => {
      completed = true;
    });

    const req = httpTesting.expectOne(`${basePath}/platform/auth/logout`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      refreshToken: 'plat-refresh',
    });

    req.flush(null, { status: 204, statusText: 'No Content' });

    expect(completed).toBe(true);
    expect(sessionStore.getPlatformRefreshToken()).toBeNull();
    expect(sessionStore.getPlatformAccessToken()).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/platform/login']);
  });

  it('clears session and navigates to login when refresh returns 401', () => {
    sessionStore.setAppSession('acme', 'access', 'refresh');

    let errorOccurred = false;
    service.refreshApp('acme').subscribe({
      next: () => {},
      error: () => {
        errorOccurred = true;
      },
    });

    const req = httpTesting.expectOne(`${basePath}/acme/auth/refresh`);
    req.flush({ error: 'invalid_token' }, { status: 401, statusText: 'Unauthorized' });

    expect(errorOccurred).toBe(true);
    expect(sessionStore.getAppAccessToken('acme')).toBeNull();
    expect(sessionStore.getAppRefreshToken('acme')).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/acme/login']);
  });
});
