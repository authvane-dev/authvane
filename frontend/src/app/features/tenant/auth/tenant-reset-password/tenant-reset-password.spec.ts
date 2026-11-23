import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';
import { TenantResetPasswordComponent } from './tenant-reset-password.component';
import { TenantAuthService } from '../../../../services/tenant';

describe('TenantResetPasswordComponent', () => {
  const activatedRouteMock = {
    snapshot: {
      paramMap: {
        get: (key: string) => (key === 'appSlug' ? 'test-portal' : null),
      },
    },
  };

  let component: TenantResetPasswordComponent;
  let fixture: ComponentFixture<TenantResetPasswordComponent>;
  let mockAppAuthService: {
    resetPassword: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    window.location.hash = '#token=sample-reset-token-123';
    mockAppAuthService = {
      resetPassword: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [TenantResetPasswordComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: activatedRouteMock },
        { provide: TenantAuthService, useValue: mockAppAuthService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantResetPasswordComponent);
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
    mockAppAuthService.resetPassword.mockReturnValue(of({}));

    component.form.patchValue({
      newPassword: 'SecureNewPassword123!',
      confirmPassword: 'SecureNewPassword123!',
    });

    component.onSubmit();
    fixture.detectChanges();

    expect(mockAppAuthService.resetPassword).toHaveBeenCalledWith('test-portal', {
      token: 'sample-reset-token-123',
      newPassword: 'SecureNewPassword123!',
    });
    expect(component.success()).toBe(true);

    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain(
      'Your password has been reset. You can now sign in with your new password.',
    );
  });
});
