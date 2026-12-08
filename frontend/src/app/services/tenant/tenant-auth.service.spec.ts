import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { TenantAuthService } from './tenant-auth.service';
import { SessionStore } from '../../core/auth/session-store';
import { BASE_PATH } from '../../core/api';

describe('TenantAuthService', () => {
  let service: TenantAuthService;
  let httpTesting: HttpTestingController;
  let sessionStore: SessionStore;

  const basePath = 'http://api.test';

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        TenantAuthService,
        SessionStore,
        { provide: BASE_PATH, useValue: basePath },
        { provide: Router, useValue: { navigate: vi.fn() } },
      ],
    });

    service = TestBed.inject(TenantAuthService);
    httpTesting = TestBed.inject(HttpTestingController);
    sessionStore = TestBed.inject(SessionStore);
  });

  afterEach(() => {
    httpTesting.verify();
    localStorage.clear();
  });

  it('login sends password grant to /v1/{appSlug}/auth/token and stores session', () => {
    service
      .login('acme', {
        clientId: 'console_acme',
        email: 'admin@acme.test',
        password: 'Password123!',
      })
      .subscribe();

    const req = httpTesting.expectOne(`${basePath}/v1/acme/auth/token`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      grantType: 'password',
      clientId: 'console_acme',
      email: 'admin@acme.test',
      password: 'Password123!',
    });

    req.flush({
      accessToken: 'access-1',
      refreshToken: 'refresh-1',
      tokenType: 'Bearer',
      expiresIn: 600,
    });

    expect(sessionStore.getAppAccessToken('acme')).toBe('access-1');
    expect(sessionStore.getAppRefreshToken('acme')).toBe('refresh-1');
  });
});
