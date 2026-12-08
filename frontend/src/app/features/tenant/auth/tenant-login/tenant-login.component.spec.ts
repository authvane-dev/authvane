import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { TenantLoginComponent } from './tenant-login.component';
import { TenantAuthService } from '../../../../services/tenant';
import { MeService } from '../../../../core/api/api/api';
import { SessionStore } from '../../../../core/auth/session-store';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';

describe('TenantLoginComponent', () => {
  let component: TenantLoginComponent;
  let fixture: ComponentFixture<TenantLoginComponent>;
  let router: Router;
  let sessionStore: SessionStore;

  let mockAppAuthService: {
    login: ReturnType<typeof vi.fn>;
    getMe: ReturnType<typeof vi.fn>;
  };

  let mockMeService: {
    me: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockMeService = {
      me: vi.fn(),
    };
    mockAppAuthService = {
      login: vi.fn(),
      getMe: mockMeService.me,
    };

    await TestBed.configureTestingModule({
      imports: [TenantLoginComponent],
      providers: [
        provideRouter([]),
        SessionStore,
        { provide: TenantAuthService, useValue: mockAppAuthService },
        { provide: MeService, useValue: mockMeService },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: {
                get: (key: string) => (key === 'appSlug' ? 'test-company' : null),
              },
              queryParamMap: {
                get: (key: string) => null,
              },
            },
          },
        },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    sessionStore = TestBed.inject(SessionStore);
    sessionStore.clearAllSessions();
    vi.spyOn(router, 'navigate');

    fixture = TestBed.createComponent(TenantLoginComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appSlug', 'test-company');
    fixture.detectChanges();
  });

  it('should initialize with app slug from route parameters', () => {
    expect(component.appSlug()).toBe('test-company');
    expect(component.form.valid).toBe(false);
  });

  it('should call tenant auth login with console client ID and redirect to tenant overview on success', () => {
    component.form.controls.email.setValue('admin@tenant.com');
    component.form.controls.password.setValue('ValidPassword123!');

    mockAppAuthService.login.mockReturnValue(
      of({
        accessToken: 'access-token-123',
        refreshToken: 'refresh-token-456',
      }),
    );

    mockMeService.me.mockReturnValue(
      of({
        principalType: 'USER',
        isTenantManager: true,
        appSlug: 'test-company',
        tenantId: 't-1',
      }),
    );

    component.onSubmit();

    expect(mockAppAuthService.login).toHaveBeenCalledWith('test-company', {
      email: 'admin@tenant.com',
      password: 'ValidPassword123!',
      clientId: 'console_test-company',
    });

    expect(sessionStore.getAppAccessToken('test-company')).toBe('access-token-123');
    expect(router.navigate).toHaveBeenCalledWith(['test-company', 'tenant', 'overview']);
  });

  it('should clear session and show error when authenticated user is not a Tenant Manager', () => {
    component.form.controls.email.setValue('user@tenant.com');
    component.form.controls.password.setValue('ValidPassword123!');

    mockAppAuthService.login.mockReturnValue(
      of({
        accessToken: 'access-token-123',
        refreshToken: 'refresh-token-456',
      }),
    );

    mockMeService.me.mockReturnValue(
      of({
        principalType: 'USER',
        isTenantManager: false,
        appSlug: 'test-company',
      }),
    );

    component.onSubmit();

    expect(sessionStore.getAppAccessToken('test-company')).toBeNull();
    expect(component.errorMessage()).toContain('You do not have permission');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('should handle authentication errors properly', () => {
    component.form.controls.email.setValue('wrong@tenant.com');
    component.form.controls.password.setValue('WrongPassword!');

    mockAppAuthService.login.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { code: 'invalid_credentials' },
          }),
      ),
    );

    component.onSubmit();

    expect(component.errorMessage()).toBe('The email or password is incorrect.');
    expect(sessionStore.getAppAccessToken('test-company')).toBeNull();
  });

  it('should show account disabled message on account_disabled response', () => {
    component.form.controls.email.setValue('disabled@tenant.com');
    component.form.controls.password.setValue('ValidPassword123!');

    mockAppAuthService.login.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 403,
            error: { code: 'account_disabled' },
          }),
      ),
    );

    component.onSubmit();

    expect(component.errorMessage()).toBe(
      'This account has been disabled. Please contact your administrator.',
    );
  });
});
