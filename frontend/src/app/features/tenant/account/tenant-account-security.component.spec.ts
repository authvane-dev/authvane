import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantAccountSecurityComponent } from './tenant-account-security.component';
import { AccountMFAService } from '../../../core/api/api/account-mfa.service';

vi.mock('qrcode', () => ({
  default: { toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR') },
  toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR'),
}));

describe('TenantAccountSecurityComponent', () => {
  let fixture: ComponentFixture<TenantAccountSecurityComponent>;
  let mockMfaApi: {
    getAccountMfaStatus: ReturnType<typeof vi.fn>;
    setupAccountTotp: ReturnType<typeof vi.fn>;
    confirmAccountTotp: ReturnType<typeof vi.fn>;
    regenerateAccountRecoveryCodes: ReturnType<typeof vi.fn>;
    disableAccountMfa: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockMfaApi = {
      getAccountMfaStatus: vi.fn(),
      setupAccountTotp: vi.fn(),
      confirmAccountTotp: vi.fn(),
      regenerateAccountRecoveryCodes: vi.fn(),
      disableAccountMfa: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [TenantAccountSecurityComponent],
      providers: [
        { provide: AccountMFAService, useValue: mockMfaApi },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ appSlug: 'demo-app' }) } },
        },
      ],
    }).compileComponents();
  });

  it('respects OFF and REQUIRED policies for Turn on and Turn off', () => {
    mockMfaApi.getAccountMfaStatus.mockReturnValue(
      of({ enabled: false, recoveryCodesRemaining: 0, policy: 'OFF' }),
    );
    fixture = TestBed.createComponent(TenantAccountSecurityComponent);
    fixture.detectChanges();

    expect(mockMfaApi.getAccountMfaStatus).toHaveBeenCalledWith('demo-app');
    expect(fixture.nativeElement.textContent).not.toContain('Turn on');

    mockMfaApi.getAccountMfaStatus.mockReturnValue(
      of({ enabled: true, method: 'TOTP', recoveryCodesRemaining: 5, policy: 'REQUIRED' }),
    );
    fixture.componentInstance.loadStatus();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Recovery codes: 5 left');
    expect(fixture.nativeElement.textContent).toContain(
      'Your organization requires two-step verification.',
    );
    expect(fixture.nativeElement.textContent).not.toContain('Turn off');
  });
});
