import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantLoginComponent } from './tenant-login.component';
import { TenantAuthService } from '../../../../services/tenant';
import { SessionStore } from '../../../../core/auth/session-store';

describe('TenantLoginComponent MFA', () => {
  let fixture: ComponentFixture<TenantLoginComponent>;
  let component: TenantLoginComponent;
  let router: Router;
  let mockTenantAuth: {
    login: ReturnType<typeof vi.fn>;
    verifyMfaOtp: ReturnType<typeof vi.fn>;
    verifyMfaRecoveryCode: ReturnType<typeof vi.fn>;
    getMe: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockTenantAuth = {
      login: vi.fn(),
      verifyMfaOtp: vi.fn(),
      verifyMfaRecoveryCode: vi.fn(),
      getMe: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [TenantLoginComponent],
      providers: [
        provideRouter([]),
        { provide: TenantAuthService, useValue: mockTenantAuth },
      ],
    }).compileComponents();

    TestBed.inject(SessionStore).clearAllSessions();
    router = TestBed.inject(Router);
    fixture = TestBed.createComponent(TenantLoginComponent);
    fixture.componentRef.setInput('appSlug', 'demo-app');
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('switches to MFA verification step on mfa_required and completes login on valid OTP', () => {
    const navSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    mockTenantAuth.login.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { code: 'mfa_required', mfaToken: 'tm-tok-1', digits: 6 },
          }),
      ),
    );
    mockTenantAuth.verifyMfaOtp.mockReturnValue(of({ accessToken: 'at', refreshToken: 'rt' }));
    mockTenantAuth.getMe.mockReturnValue(
      of({ principalType: 'USER', isTenantManager: true, appSlug: 'demo-app' }),
    );

    component.form.setValue({ email: 'tm@example.com', password: 'Password123!' });
    component.onSubmit();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Enter your verification code');

    component.onMfaSubmit({ mode: 'totp', value: '123456' });
    fixture.detectChanges();

    expect(navSpy).toHaveBeenCalledWith(['demo-app', 'tenant', 'overview']);
  });

  it('navigates to mfa-setup on mfa_enrollment_required', () => {
    const navSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    mockTenantAuth.login.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { code: 'mfa_enrollment_required', mfaToken: 'tm-enroll-1', digits: 6 },
          }),
      ),
    );

    component.form.setValue({ email: 'tm@example.com', password: 'Password123!' });
    component.onSubmit();

    expect(navSpy).toHaveBeenCalledWith(
      ['/', 'demo-app', 'mfa-setup'],
      expect.objectContaining({
        state: expect.objectContaining({ mfaToken: 'tm-enroll-1', digits: 6 }),
      }),
    );
  });
});
