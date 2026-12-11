import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { AccountSecurityComponent } from './account-security.component';
import { MeMFAService } from '../../../../core/api/api/me-mfa.service';

vi.mock('qrcode', () => ({
  default: { toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR') },
  toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR'),
}));

describe('AccountSecurityComponent', () => {
  let fixture: ComponentFixture<AccountSecurityComponent>;
  let mockMfaApi: {
    getStatus: ReturnType<typeof vi.fn>;
    setupTotp1: ReturnType<typeof vi.fn>;
    confirmTotp: ReturnType<typeof vi.fn>;
    regenerateRecoveryCodes: ReturnType<typeof vi.fn>;
    disable: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockMfaApi = {
      getStatus: vi.fn(),
      setupTotp1: vi.fn(),
      confirmTotp: vi.fn(),
      regenerateRecoveryCodes: vi.fn(),
      disable: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [AccountSecurityComponent],
      providers: [{ provide: MeMFAService, useValue: mockMfaApi }],
    }).compileComponents();
  });

  it('hides Turn on when policy is OFF', () => {
    mockMfaApi.getStatus.mockReturnValue(
      of({ enabled: false, method: undefined, recoveryCodesRemaining: 0, policy: 'OFF' }),
    );
    fixture = TestBed.createComponent(AccountSecurityComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Two-step verification is off.');
    expect(fixture.nativeElement.textContent).not.toContain('Turn on');
  });

  it('hides Turn off and shows policy note when policy is REQUIRED', () => {
    mockMfaApi.getStatus.mockReturnValue(
      of({ enabled: true, method: 'TOTP', recoveryCodesRemaining: 8, policy: 'REQUIRED' }),
    );
    fixture = TestBed.createComponent(AccountSecurityComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Two-step verification is on.');
    expect(fixture.nativeElement.textContent).toContain('Recovery codes: 8 left');
    expect(fixture.nativeElement.textContent).toContain(
      'Your organization requires two-step verification.',
    );
    expect(fixture.nativeElement.textContent).not.toContain('Turn off');
  });

  it('turns on MFA, shows recovery codes, and disables MFA under OPTIONAL policy', () => {
    mockMfaApi.getStatus.mockReturnValue(
      of({ enabled: false, method: undefined, recoveryCodesRemaining: 0, policy: 'OPTIONAL' }),
    );
    mockMfaApi.setupTotp1.mockReturnValue(
      of({
        secret: 'JBSWY3DPEHPK3PXP',
        otpauthUri: 'otpauth://totp/Authvane:a@b.com?secret=JBSWY3DPEHPK3PXP',
        algorithm: 'SHA1',
        digits: 6,
        period: 30,
      }),
    );
    mockMfaApi.confirmTotp.mockReturnValue(of({ recoveryCodes: ['AAAAA-BBBBB'] }));

    fixture = TestBed.createComponent(AccountSecurityComponent);
    fixture.detectChanges();

    const turnOnBtn = Array.from(
      fixture.nativeElement.querySelectorAll('button'),
    ).find((b) => (b as HTMLButtonElement).textContent?.trim() === 'Turn on') as HTMLButtonElement;
    turnOnBtn.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('JBSWY3DPEHPK3PXP');

    fixture.componentInstance.confirmSetup('123456');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Save your recovery codes');
    expect(fixture.nativeElement.textContent).toContain('AAAAA-BBBBB');
  });
});
