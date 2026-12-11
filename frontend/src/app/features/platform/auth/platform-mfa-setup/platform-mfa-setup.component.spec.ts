import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { PlatformMfaSetupComponent } from './platform-mfa-setup.component';
import { PlatformAuthService } from '../../../../services/platform';
import { routes } from '../../../../app.routes';

vi.mock('qrcode', () => ({
  default: { toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR') },
  toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR'),
}));

describe('PlatformMfaSetupComponent', () => {
  let fixture: ComponentFixture<PlatformMfaSetupComponent>;
  let router: Router;
  let mockAuthService: {
    setupMfa: ReturnType<typeof vi.fn>;
    verifyMfa: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockAuthService = {
      setupMfa: vi.fn(),
      verifyMfa: vi.fn(),
    };

    window.history.replaceState({ mfaToken: 'enroll-tok-1', digits: 6 }, '');

    await TestBed.configureTestingModule({
      imports: [PlatformMfaSetupComponent],
      providers: [
        provideRouter(routes),
        { provide: PlatformAuthService, useValue: mockAuthService },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
  });

  it('loads setup secret, verifies code, shows recovery codes, and navigates on continue', async () => {
    const navSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    mockAuthService.setupMfa.mockReturnValue(
      of({
        secret: 'JBSWY3DPEHPK3PXP',
        otpauthUri: 'otpauth://totp/Authvane:a@b.com?secret=JBSWY3DPEHPK3PXP',
        algorithm: 'SHA1',
        digits: 6,
        period: 30,
      }),
    );
    mockAuthService.verifyMfa.mockReturnValue(
      of({
        accessToken: 'at',
        refreshToken: 'rt',
        mfaRecoveryCodes: ['AAAAA-BBBBB', 'CCCCC-DDDDD'],
      }),
    );

    fixture = TestBed.createComponent(PlatformMfaSetupComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Set up two-step verification');
    expect(fixture.nativeElement.textContent).toContain('JBSWY3DPEHPK3PXP');

    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
    input.value = '123456';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const form: HTMLFormElement = fixture.nativeElement.querySelector('form');
    form.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Save your recovery codes');
    expect(fixture.nativeElement.textContent).toContain('AAAAA-BBBBB');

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

    expect(navSpy).toHaveBeenCalledWith(['/admin/apps']);
  });
});
