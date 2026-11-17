import { TestBed } from '@angular/core/testing';
import { Router, ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { tenantManagerGuard } from './tenant-manager.guard';
import { SessionStore } from '../auth/session-store';
import { MeService } from '../api/api/me.service';

describe('tenantManagerGuard', () => {
  let sessionStore: SessionStore;
  let meService: { me: ReturnType<typeof vi.fn> };
  let router: { createUrlTree: ReturnType<typeof vi.fn> };

  const mockRoute = {
    paramMap: {
      get: (key: string) => (key === 'appSlug' ? 'test-app' : null),
    },
    parent: null,
  } as unknown as ActivatedRouteSnapshot;

  const mockState = {
    url: '/test-app/tenant/overview',
  } as RouterStateSnapshot;

  beforeEach(() => {
    meService = {
      me: vi.fn(),
    };
    router = {
      createUrlTree: vi.fn().mockImplementation((commands, extras) => ({ commands, extras })),
    };

    TestBed.configureTestingModule({
      providers: [
        SessionStore,
        { provide: MeService, useValue: meService },
        { provide: Router, useValue: router },
      ],
    });

    sessionStore = TestBed.inject(SessionStore);
    sessionStore.clearAllSessions();
  });

  it('should redirect to login when user has no app session', () => {
    const result = TestBed.runInInjectionContext(() => tenantManagerGuard(mockRoute, mockState));

    expect(router.createUrlTree).toHaveBeenCalledWith(['/test-app/login'], {
      queryParams: { returnUrl: '/test-app/tenant/overview' },
    });
  });

  it('should allow access when user is a Tenant Manager for that app', async () => {
    sessionStore.setAppSession('test-app', 'valid-token');
    meService.me.mockReturnValue(
      of({
        principalType: 'USER',
        isTenantManager: true,
        appSlug: 'test-app',
        tenantId: 'tenant-1',
      }),
    );

    const result$ = TestBed.runInInjectionContext(() => tenantManagerGuard(mockRoute, mockState));
    if (result$ && typeof (result$ as any).subscribe === 'function') {
      (result$ as any).subscribe((res: boolean) => {
        expect(res).toBe(true);
      });
    }
  });

  it('should redirect with error=forbidden when user is not a Tenant Manager', async () => {
    sessionStore.setAppSession('test-app', 'valid-token');
    meService.me.mockReturnValue(
      of({
        principalType: 'USER',
        isTenantManager: false,
        appSlug: 'test-app',
      }),
    );

    const result$ = TestBed.runInInjectionContext(() => tenantManagerGuard(mockRoute, mockState));
    if (result$ && typeof (result$ as any).subscribe === 'function') {
      (result$ as any).subscribe((tree: UrlTree) => {
        expect(router.createUrlTree).toHaveBeenCalledWith(['/test-app/login'], {
          queryParams: { error: 'forbidden' },
        });
      });
    }
  });

  it('should redirect to login when me() call fails', async () => {
    sessionStore.setAppSession('test-app', 'valid-token');
    meService.me.mockReturnValue(throwError(() => new Error('Unauthorized')));

    const result$ = TestBed.runInInjectionContext(() => tenantManagerGuard(mockRoute, mockState));
    if (result$ && typeof (result$ as any).subscribe === 'function') {
      (result$ as any).subscribe((tree: UrlTree) => {
        expect(router.createUrlTree).toHaveBeenCalledWith(['/test-app/login'], {
          queryParams: { returnUrl: '/test-app/tenant/overview' },
        });
      });
    }
  });

  it('sets the active scope before calling me()', () => {
    sessionStore.setAppSession('test-app', 'valid-token');
    let scopeDuringMeCall: any = null;
    meService.me.mockImplementation(() => {
      scopeDuringMeCall = sessionStore.getActiveScope();
      return of({
        principalType: 'USER',
        isTenantManager: true,
        appSlug: 'test-app',
      });
    });

    const result$ = TestBed.runInInjectionContext(() => tenantManagerGuard(mockRoute, mockState));
    if (result$ && typeof (result$ as any).subscribe === 'function') {
      (result$ as any).subscribe();
    }

    expect(scopeDuringMeCall).toEqual({ kind: 'app', appSlug: 'test-app' });
    expect(sessionStore.getActiveScope()).toEqual({ kind: 'app', appSlug: 'test-app' });
  });
});
