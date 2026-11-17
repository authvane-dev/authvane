import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { PlatformVerifyEmailComponent } from './platform-verify-email.component';
import { PlatformAuthService } from '../../../../services/platform';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';

describe('PlatformVerifyEmailComponent', () => {
  let fixture: ComponentFixture<PlatformVerifyEmailComponent>;
  let component: PlatformVerifyEmailComponent;
  let mockAuthService: {
    verifyEmail: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      verifyEmail: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformVerifyEmailComponent],
      providers: [provideRouter([]), { provide: PlatformAuthService, useValue: mockAuthService }],
    }).compileComponents();
  });

  afterEach(() => {
    window.location.hash = '';
  });

  it('should display error if no token is present in the fragment', () => {
    window.location.hash = '';
    fixture = TestBed.createComponent(PlatformVerifyEmailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(mockAuthService.verifyEmail).not.toHaveBeenCalled();
    expect(component.errorMessage()).toContain('No verification token provided');
    expect(component.verifying()).toBe(false);
  });

  it('should NOT read token from query parameters when fragment is missing', () => {
    // If someone sends query param ?token=xyz but hash is empty
    window.location.hash = '';
    fixture = TestBed.createComponent(PlatformVerifyEmailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(mockAuthService.verifyEmail).not.toHaveBeenCalled();
    expect(component.success()).toBe(false);
  });

  it('should extract token from fragment, call authService, and show success', () => {
    const testToken = 'valid-verification-token-123';
    window.location.hash = `#token=${testToken}`;
    mockAuthService.verifyEmail.mockReturnValue(of(void 0));

    fixture = TestBed.createComponent(PlatformVerifyEmailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(mockAuthService.verifyEmail).toHaveBeenCalledWith(testToken);
    expect(component.success()).toBe(true);
    expect(component.verifying()).toBe(false);
    expect(component.errorMessage()).toBeNull();
  });

  it('should display error message when verifyEmail fails', () => {
    window.location.hash = '#token=expired-token';
    mockAuthService.verifyEmail.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { code: 'invalid_token' },
          }),
      ),
    );

    fixture = TestBed.createComponent(PlatformVerifyEmailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component.success()).toBe(false);
    expect(component.verifying()).toBe(false);
    expect(component.errorMessage()).toBe(
      'This link is invalid or has expired. Please request a new one.',
    );
  });
});
