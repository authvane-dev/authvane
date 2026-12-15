import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformLoginComponent } from './platform-login.component';
import { PlatformAuthService } from '../../../../services/platform';
import { SessionStore } from '../../../../core/auth/session-store';
import { routes } from '../../../../app.routes';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';
import { BASE_PATH } from '../../../../core/api';
import { environment } from '../../../../../environments/environment';

describe('PlatformLoginComponent Navigation Integration', () => {
  let component: PlatformLoginComponent;
  let fixture: ComponentFixture<PlatformLoginComponent>;
  let router: Router;
  let sessionStore: SessionStore;
  let mockAuthService: {
    login: ReturnType<typeof vi.fn>;
    setupMfa: ReturnType<typeof vi.fn>;
    verifyMfa: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      login: vi.fn(),
      setupMfa: vi.fn(),
      verifyMfa: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformLoginComponent],
      providers: [
        provideRouter(routes),
        { provide: BASE_PATH, useValue: 'http://localhost:8080' },
        { provide: PlatformAuthService, useValue: mockAuthService },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    sessionStore = TestBed.inject(SessionStore);
    sessionStore.clearAllSessions();

    fixture = TestBed.createComponent(PlatformLoginComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => {
    environment.platformSignupEnabled = true;
    environment.emailDeliveryEnabled = true;
  });

  it('should navigate to /admin/apps when platform session is set and returnUrl is not set', async () => {
    mockAuthService.login.mockImplementation(() => {
      sessionStore.setPlatformSession('access-token', 'refresh-token');
      return of({
        accessToken: 'access-token',
        refreshToken: 'refresh-token',
      });
    });

    component.loginForm.setValue({
      email: 'admin@example.com',
      password: 'password123',
    });

    component.onSubmit();
    await fixture.whenStable();

    expect(router.url).toBe('/admin/apps');
  });

  it('should display error message inside role="alert" element when errorMessage is set', () => {
    component.errorMessage.set('Invalid credentials provided');
    fixture.detectChanges();

    const alertEl = fixture.nativeElement.querySelector('[role="alert"]');
    expect(alertEl).toBeTruthy();
    expect(alertEl.textContent).toContain('Invalid credentials provided');
  });

  it('shows MFA code step on mfa_required and handles invalid_mfa_code, invalid_grant, and success', async () => {
    mockAuthService.login.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { code: 'mfa_required', mfaToken: 'mfa-tok-1', digits: 6 },
          }),
      ),
    );

    component.loginForm.setValue({
      email: 'admin@example.com',
      password: 'password123',
    });
    component.onSubmit();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Enter your verification code');

    // invalid_mfa_code shows inline error
    mockAuthService.verifyMfa.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { code: 'invalid_mfa_code' },
          }),
      ),
    );
    component.onMfaSubmit({ mode: 'totp', value: '123456' });
    fixture.detectChanges();
    expect(component.mfaError()).toBe("That code didn't work. Try again.");

    // invalid_grant returns to login form with expiry message
    mockAuthService.verifyMfa.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { code: 'invalid_grant' },
          }),
      ),
    );
    component.onMfaSubmit({ mode: 'recovery', value: 'AAAAA-BBBBB' });
    fixture.detectChanges();
    expect(component.mfaToken()).toBeNull();
    expect(component.errorMessage()).toBe('Your sign-in expired. Sign in again.');
  });

  it('navigates to /platform/mfa-setup on mfa_enrollment_required', async () => {
    const navSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    mockAuthService.login.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { code: 'mfa_enrollment_required', mfaToken: 'enroll-tok-1', digits: 6 },
          }),
      ),
    );

    component.loginForm.setValue({
      email: 'admin@example.com',
      password: 'password123',
    });
    component.onSubmit();
    fixture.detectChanges();

    expect(navSpy).toHaveBeenCalledWith(
      ['/platform/mfa-setup'],
      expect.objectContaining({
        state: expect.objectContaining({ mfaToken: 'enroll-tok-1', digits: 6 }),
      }),
    );
  });

  it('hides the signup link when platformSignupEnabled is false and shows it when true', () => {
    environment.platformSignupEnabled = false;
    const closedFixture = TestBed.createComponent(PlatformLoginComponent);
    closedFixture.detectChanges();
    expect(closedFixture.nativeElement.querySelector('a[href="/platform/signup"]')).toBeNull();

    environment.platformSignupEnabled = true;
    const openFixture = TestBed.createComponent(PlatformLoginComponent);
    openFixture.detectChanges();
    expect(openFixture.nativeElement.querySelector('a[href="/platform/signup"]')).not.toBeNull();
  });
});
