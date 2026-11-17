import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';
import { AppResetPasswordComponent } from './reset-password.component';
import { AppAcceptInvitationComponent } from './accept-invitation.component';
import { AppVerifyEmailComponent } from './verify-email.component';
import { AppAuthService } from '../../../core/api/api/app-auth.service';

describe('Property User Auth Pages', () => {
  const activatedRouteMock = {
    snapshot: {
      paramMap: {
        get: (key: string) => (key === 'appSlug' ? 'test-portal' : null)
      }
    }
  };

  describe('AppResetPasswordComponent', () => {
    let component: AppResetPasswordComponent;
    let fixture: ComponentFixture<AppResetPasswordComponent>;
    let mockAppAuthService: {
      appResetPassword: ReturnType<typeof vi.fn>;
    };

    beforeEach(async () => {
      window.location.hash = '#token=sample-reset-token-123';
      mockAppAuthService = {
        appResetPassword: vi.fn()
      };

      await TestBed.configureTestingModule({
        imports: [AppResetPasswordComponent],
        providers: [
          provideHttpClient(),
          provideHttpClientTesting(),
          { provide: ActivatedRoute, useValue: activatedRouteMock },
          { provide: AppAuthService, useValue: mockAppAuthService }
        ]
      }).compileComponents();

      fixture = TestBed.createComponent(AppResetPasswordComponent);
      component = fixture.componentInstance;
      fixture.detectChanges();
    });

    afterEach(() => {
      window.location.hash = '';
    });

    it('should extract token from fragment and set appSlug', () => {
      expect(component.token).toBe('sample-reset-token-123');
      expect(component.appSlug()).toBe('test-portal');
      expect(component.noTokenError()).toBe(false);
    });

    it('should submit password and display completion message', () => {
      mockAppAuthService.appResetPassword.mockReturnValue(of({}));

      component.form.patchValue({
        newPassword: 'SecureNewPassword123!',
        confirmPassword: 'SecureNewPassword123!'
      });

      component.onSubmit();
      fixture.detectChanges();

      expect(mockAppAuthService.appResetPassword).toHaveBeenCalledWith('test-portal', {
        token: 'sample-reset-token-123',
        newPassword: 'SecureNewPassword123!'
      });
      expect(component.success()).toBe(true);

      const el: HTMLElement = fixture.nativeElement;
      expect(el.textContent).toContain('Operation completed. You may now return to your application.');
    });
  });

  describe('AppAcceptInvitationComponent', () => {
    let component: AppAcceptInvitationComponent;
    let fixture: ComponentFixture<AppAcceptInvitationComponent>;
    let mockAppAuthService: {
      appAcceptInvitation: ReturnType<typeof vi.fn>;
    };

    beforeEach(async () => {
      window.location.hash = '#token=sample-invite-token-456';
      mockAppAuthService = {
        appAcceptInvitation: vi.fn()
      };

      await TestBed.configureTestingModule({
        imports: [AppAcceptInvitationComponent],
        providers: [
          provideHttpClient(),
          provideHttpClientTesting(),
          { provide: ActivatedRoute, useValue: activatedRouteMock },
          { provide: AppAuthService, useValue: mockAppAuthService }
        ]
      }).compileComponents();

      fixture = TestBed.createComponent(AppAcceptInvitationComponent);
      component = fixture.componentInstance;
      fixture.detectChanges();
    });

    afterEach(() => {
      window.location.hash = '';
    });

    it('should extract token from fragment and set appSlug', () => {
      expect(component.token).toBe('sample-invite-token-456');
      expect(component.appSlug()).toBe('test-portal');
      expect(component.noTokenError()).toBe(false);
    });

    it('should submit invitation acceptance and display completion message', () => {
      mockAppAuthService.appAcceptInvitation.mockReturnValue(of({}));

      component.form.patchValue({
        firstName: 'Alice',
        lastName: 'Wonderland',
        password: 'SecurePassword123!',
        confirmPassword: 'SecurePassword123!'
      });

      component.onSubmit();
      fixture.detectChanges();

      expect(mockAppAuthService.appAcceptInvitation).toHaveBeenCalledWith('test-portal', {
        token: 'sample-invite-token-456',
        firstName: 'Alice',
        lastName: 'Wonderland',
        password: 'SecurePassword123!'
      });
      expect(component.success()).toBe(true);

      const el: HTMLElement = fixture.nativeElement;
      expect(el.textContent).toContain('Operation completed. You may now return to your application.');
    });
  });

  describe('AppVerifyEmailComponent', () => {
    let component: AppVerifyEmailComponent;
    let fixture: ComponentFixture<AppVerifyEmailComponent>;
    let mockAppAuthService: {
      appVerifyEmail: ReturnType<typeof vi.fn>;
    };

    beforeEach(async () => {
      window.location.hash = '#token=sample-verify-token-789';
      mockAppAuthService = {
        appVerifyEmail: vi.fn().mockReturnValue(of({}))
      };

      await TestBed.configureTestingModule({
        imports: [AppVerifyEmailComponent],
        providers: [
          { provide: ActivatedRoute, useValue: activatedRouteMock },
          { provide: AppAuthService, useValue: mockAppAuthService }
        ]
      }).compileComponents();

      fixture = TestBed.createComponent(AppVerifyEmailComponent);
      component = fixture.componentInstance;
      fixture.detectChanges();
    });

    afterEach(() => {
      window.location.hash = '';
    });

    it('should extract token from fragment, call API, and display completion message', () => {
      expect(mockAppAuthService.appVerifyEmail).toHaveBeenCalledWith('test-portal', {
        token: 'sample-verify-token-789'
      });
      expect(component.appSlug()).toBe('test-portal');
      expect(component.success()).toBe(true);

      const el: HTMLElement = fixture.nativeElement;
      expect(el.textContent).toContain('Operation completed. You may now return to your application.');
    });
  });
});
