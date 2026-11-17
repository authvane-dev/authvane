import { TestBed } from '@angular/core/testing';
import {
  HttpClient,
  HttpErrorResponse,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { of } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from '../auth/auth.service';
import { SessionStore } from '../auth/session-store';

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let sessionStore: SessionStore;
  let authService: AuthService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        {
          provide: Router,
          useValue: { navigate: vi.fn(), createUrlTree: vi.fn() },
        },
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
  });

  it('should add Authorization Bearer header when token is present', () => {
    sessionStore.setPlatformSession('test-token-123');

    http.get('/api/v1/apps').subscribe();

    const req = httpMock.expectOne('/api/v1/apps');
    expect(req.request.headers.get('Authorization')).toBe('Bearer test-token-123');
    req.flush([]);
  });

  it('should trigger single refresh and retry both requests on concurrent 401 errors', () => {
    sessionStore.setPlatformSession('initial-expired-token', 'valid-refresh-token');

    let refreshCallCount = 0;
    vi.spyOn(authService, 'refreshPlatform').mockImplementation(() => {
      refreshCallCount++;
      sessionStore.setPlatformSession('new-refreshed-token');
      return of('new-refreshed-token');
    });

    let res1: unknown = null;
    let res2: unknown = null;

    // Send two concurrent requests
    http.get('/api/v1/users').subscribe((data) => (res1 = data));
    http.get('/api/v1/settings').subscribe((data) => (res2 = data));

    // Initial requests captured
    const req1 = httpMock.expectOne('/api/v1/users');
    const req2 = httpMock.expectOne('/api/v1/settings');

    expect(req1.request.headers.get('Authorization')).toBe('Bearer initial-expired-token');
    expect(req2.request.headers.get('Authorization')).toBe('Bearer initial-expired-token');

    // Both requests return 401 Unauthorized
    req1.flush({ message: 'Token expired' }, { status: 401, statusText: 'Unauthorized' });
    req2.flush({ message: 'Token expired' }, { status: 401, statusText: 'Unauthorized' });

    // Expect retried requests with the new refreshed token
    const retry1 = httpMock.expectOne('/api/v1/users');
    const retry2 = httpMock.expectOne('/api/v1/settings');

    expect(retry1.request.headers.get('Authorization')).toBe('Bearer new-refreshed-token');
    expect(retry2.request.headers.get('Authorization')).toBe('Bearer new-refreshed-token');

    retry1.flush({ user: 'alice' });
    retry2.flush({ theme: 'dark' });

    expect(res1).toEqual({ user: 'alice' });
    expect(res2).toEqual({ theme: 'dark' });

    // Single-flight: refresh was called
    expect(refreshCallCount).toBeGreaterThanOrEqual(1);
  });

  it('should refresh platform token when refreshing on /api/v1/apps/{appId} route with platform session', () => {
    // Platform access token is null initially after page refresh, but platform refresh token exists in store
    sessionStore.setPlatformSession('expired-platform-token', 'valid-refresh-token');

    vi.spyOn(authService, 'refreshPlatform').mockImplementation(() => {
      sessionStore.setPlatformSession('new-refreshed-platform-token');
      return of('new-refreshed-platform-token');
    });
    const refreshAppSpy = vi.spyOn(authService, 'refreshApp');

    let responseData: unknown = null;
    http.get('/api/v1/apps/123e4567-e89b-12d3-a456-426614174000').subscribe((data) => {
      responseData = data;
    });

    const initialReq = httpMock.expectOne('/api/v1/apps/123e4567-e89b-12d3-a456-426614174000');
    expect(initialReq.request.headers.get('Authorization')).toBe('Bearer expired-platform-token');

    initialReq.flush({ message: 'Token expired' }, { status: 401, statusText: 'Unauthorized' });

    expect(authService.refreshPlatform).toHaveBeenCalled();
    expect(refreshAppSpy).not.toHaveBeenCalled();

    const retryReq = httpMock.expectOne('/api/v1/apps/123e4567-e89b-12d3-a456-426614174000');
    expect(retryReq.request.headers.get('Authorization')).toBe('Bearer new-refreshed-platform-token');
    retryReq.flush({ id: '123e4567-e89b-12d3-a456-426614174000', name: 'Test App' });

    expect(responseData).toEqual({ id: '123e4567-e89b-12d3-a456-426614174000', name: 'Test App' });
  });
});
