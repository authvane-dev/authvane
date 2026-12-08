import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { AuthService } from './auth.service';
import { SessionStore } from './session-store';
import { BASE_PATH } from '../api';

function installFakeLocks(beforeEachLock?: () => void): string[] {
  const requested: string[] = [];
  let chain: Promise<unknown> = Promise.resolve();
  Object.defineProperty(navigator, 'locks', {
    configurable: true,
    value: {
      request: (name: string, callback: () => Promise<unknown>) => {
        requested.push(name);
        const run = chain.then(() => {
          beforeEachLock?.();
          return callback();
        });
        chain = run.catch(() => undefined);
        return run;
      },
    },
  });
  return requested;
}

const flushMicrotasks = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('AuthService', () => {
  let service: AuthService;
  let httpTesting: HttpTestingController;
  let sessionStore: SessionStore;
  let router: Router;

  const basePath = 'http://api.test';

  beforeEach(() => {
    Object.defineProperty(navigator, 'locks', { configurable: true, value: undefined });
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
    Reflect.deleteProperty(navigator, 'locks');
  });

  it('refreshApp("acme") sends POST to /v1/acme/auth/token with refresh_token grant, console_acme and stored refresh token', () => {
    sessionStore.setAppSession('acme', 'old-access', 'stored-refresh-token');

    let responseToken = '';
    service.refreshApp('acme').subscribe((token) => {
      responseToken = token;
    });

    const req = httpTesting.expectOne(`${basePath}/v1/acme/auth/token`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      grantType: 'refresh_token',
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

    const req = httpTesting.expectOne(`${basePath}/v1/acme/auth/token`);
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

    const req = httpTesting.expectOne(`${basePath}/v1/acme/auth/logout`);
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

  it('logoutPlatform() subscription produces POST /v1/platform/auth/logout request', () => {
    sessionStore.setPlatformSession('plat-access', 'plat-refresh');

    let completed = false;
    service.logoutPlatform().subscribe(() => {
      completed = true;
    });

    const req = httpTesting.expectOne(`${basePath}/v1/platform/auth/logout`);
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

    const req = httpTesting.expectOne(`${basePath}/v1/acme/auth/token`);
    req.flush({ error: 'invalid_token' }, { status: 401, statusText: 'Unauthorized' });

    expect(errorOccurred).toBe(true);
    expect(sessionStore.getAppAccessToken('acme')).toBeNull();
    expect(sessionStore.getAppRefreshToken('acme')).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/acme/login']);
  });

  it('refreshPlatform() requests the authvane-refresh-platform lock', async () => {
    const requested = installFakeLocks();
    sessionStore.setPlatformSession('old-access', 'stored-refresh-token');

    let responseToken = '';
    service.refreshPlatform().subscribe((token) => {
      responseToken = token;
    });

    await flushMicrotasks();

    const req = httpTesting.expectOne(`${basePath}/v1/platform/auth/refresh`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ refreshToken: 'stored-refresh-token' });

    req.flush({ accessToken: 'new-plat-access', refreshToken: 'new-plat-refresh' });

    await flushMicrotasks();

    expect(requested).toEqual(['authvane-refresh-platform']);
    expect(responseToken).toBe('new-plat-access');
    expect(sessionStore.getPlatformAccessToken()).toBe('new-plat-access');
    expect(sessionStore.getPlatformRefreshToken()).toBe('new-plat-refresh');
  });

  it('refreshApp("acme") reads the refresh token after acquiring the lock', async () => {
    localStorage.setItem('authvane_refresh_token_app_acme', 'rt-old');

    installFakeLocks(() => {
      localStorage.setItem('authvane_refresh_token_app_acme', 'rt-new');
    });

    let responseToken = '';
    service.refreshApp('acme').subscribe((token) => {
      responseToken = token;
    });

    await flushMicrotasks();

    const req = httpTesting.expectOne(`${basePath}/v1/acme/auth/token`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      grantType: 'refresh_token',
      clientId: 'console_acme',
      refreshToken: 'rt-new',
    });

    req.flush({ accessToken: 'access-new', refreshToken: 'rt-after' });
    await flushMicrotasks();

    expect(responseToken).toBe('access-new');
  });

  it('refreshApp("acme") stores the new refresh token before the lock is released', async () => {
    installFakeLocks();
    sessionStore.setAppSession('acme', 'old-access', 'rt-1');

    let responseToken = '';
    service.refreshApp('acme').subscribe((token) => {
      responseToken = token;
    });

    await flushMicrotasks();

    const req = httpTesting.expectOne(`${basePath}/v1/acme/auth/token`);
    req.flush({ accessToken: 'new-access', refreshToken: 'rt-2' });

    await flushMicrotasks();

    expect(localStorage.getItem('authvane_refresh_token_app_acme')).toBe('rt-2');
    expect(responseToken).toBe('new-access');
  });

  it('refreshPlatform() without a stored token clears the session and navigates to login', async () => {
    installFakeLocks();
    localStorage.clear();

    let errorOccurred = false;
    service.refreshPlatform().subscribe({
      next: () => {},
      error: () => {
        errorOccurred = true;
      },
    });

    await flushMicrotasks();

    httpTesting.expectNone(`${basePath}/v1/platform/auth/refresh`);
    expect(errorOccurred).toBe(true);
    expect(router.navigate).toHaveBeenCalledWith(['/platform/login']);
  });
});
