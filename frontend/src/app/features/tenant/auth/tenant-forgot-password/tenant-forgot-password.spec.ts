import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { TenantForgotPasswordComponent } from './tenant-forgot-password.component';
import { TenantAuthService } from '../../../../services/tenant';

describe('TenantForgotPasswordComponent', () => {
  let component: TenantForgotPasswordComponent;
  let fixture: ComponentFixture<TenantForgotPasswordComponent>;
  let mockAuthService: {
    forgotPassword: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      forgotPassword: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [TenantForgotPasswordComponent],
      providers: [provideRouter([]), { provide: TenantAuthService, useValue: mockAuthService }],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantForgotPasswordComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appSlug', 'acme');
    fixture.detectChanges();
  });

  it('1. onSubmit calls forgotPassword with correct slug, clientId and email', () => {
    mockAuthService.forgotPassword.mockReturnValue(of(void 0));
    component.form.setValue({ email: 'user@example.com' });

    component.onSubmit();

    expect(mockAuthService.forgotPassword).toHaveBeenCalledWith('acme', {
      clientId: 'console_acme',
      email: 'user@example.com',
    });
    expect(component.submitted()).toBe(true);
    expect(component.submittedEmail()).toBe('user@example.com');
  });

  it('2. shows generic success message even on 404 response to prevent user enumeration', () => {
    const error404 = new HttpErrorResponse({
      status: 404,
      error: { code: 'user_not_found', message: 'User not found' },
    });
    mockAuthService.forgotPassword.mockReturnValue(throwError(() => error404));
    component.form.setValue({ email: 'unknown@example.com' });

    component.onSubmit();

    expect(component.submitted()).toBe(true);
    expect(component.errorMessage()).toBeNull();
    const compiled = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    expect(compiled.textContent).toContain('If an account exists for');
  });

  it('3. leaves form open and displays error when rate_limited error occurs', () => {
    const rateLimitError = new HttpErrorResponse({
      status: 429,
      error: { code: 'rate_limited', message: 'Too many requests' },
    });
    mockAuthService.forgotPassword.mockReturnValue(throwError(() => rateLimitError));
    component.form.setValue({ email: 'user@example.com' });

    component.onSubmit();

    expect(component.submitted()).toBe(false);
    expect(component.errorMessage()).toBeTruthy();
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('form')).toBeTruthy();
  });
});
