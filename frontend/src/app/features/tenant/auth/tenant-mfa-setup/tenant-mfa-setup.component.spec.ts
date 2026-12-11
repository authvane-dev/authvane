import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantMfaSetupComponent } from './tenant-mfa-setup.component';
import { TenantAuthService } from '../../../../services/tenant';

vi.mock('qrcode', () => ({
  default: { toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR') },
  toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR'),
}));

describe('TenantMfaSetupComponent', () => {
  let fixture: ComponentFixture<TenantMfaSetupComponent>;
  let router: Router;
  let mockTenantAuth: {
    setupMfa: ReturnType<typeof vi.fn>;
    verifyMfaOtp: ReturnType<typeof vi.fn>;
    getMe: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockTenantAuth = {
      setupMfa: vi.fn(),
      verifyMfaOtp: vi.fn(),
      getMe: vi.fn(),
    };
    window.history.replaceState({ mfaToken: 'tm-enroll-1', digits: 6 }, '');

    await TestBed.configureTestingModule({
      imports: [TenantMfaSetupComponent],
      providers: [
        provideRouter([]),
        { provide: TenantAuthService, useValue: mockTenantAuth },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
  });

  it('completes forced setup, shows recovery codes, and navigates to tenant overview', () => {
    const navSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    mockTenantAuth.setupMfa.mockReturnValue(
      of({
        secret: 'JBSWY3DPEHPK3PXP',
        otpauthUri: 'otpauth://totp/Demo:tm@example.com?secret=JBSWY3DPEHPK3PXP',
        algorithm: 'SHA1',
        digits: 6,
        period: 30,
      }),
    );
    mockTenantAuth.verifyMfaOtp.mockReturnValue(
      of({ accessToken: 'at', refreshToken: 'rt', mfaRecoveryCodes: ['AAAAA-BBBBB'] }),
    );
    mockTenantAuth.getMe.mockReturnValue(
      of({ principalType: 'USER', isTenantManager: true, appSlug: 'demo-app' }),
    );

    fixture = TestBed.createComponent(TenantMfaSetupComponent);
    fixture.componentRef.setInput('appSlug', 'demo-app');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Set up two-step verification');

    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
    input.value = '123456';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const form: HTMLFormElement = fixture.nativeElement.querySelector('form');
    form.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Save your recovery codes');

    const checkbox: HTMLInputElement = fixture.nativeElement.querySelector(
      'input[type="checkbox"]',
    );
    checkbox.checked = true;
    checkbox.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    const continueBtn = Array.from(
      fixture.nativeElement.querySelectorAll('button'),
    ).find((b) => (b as HTMLButtonElement).textContent?.trim() === 'Continue') as HTMLButtonElement;
    continueBtn.click();

    expect(navSpy).toHaveBeenCalledWith(['demo-app', 'tenant', 'overview']);
  });
});
