import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { MfaSetupPanelComponent } from './mfa-setup-panel.component';

vi.mock('qrcode', () => ({
  default: { toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR') },
  toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR'),
}));

describe('MfaSetupPanelComponent', () => {
  let fixture: ComponentFixture<MfaSetupPanelComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MfaSetupPanelComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(MfaSetupPanelComponent);
  });

  it('renders QR code image and setup secret text', async () => {
    fixture.componentRef.setInput('secret', 'JBSWY3DPEHPK3PXP');
    fixture.componentRef.setInput(
      'otpauthUri',
      'otpauth://totp/Authvane:ada@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Authvane',
    );
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 10));
    fixture.detectChanges();

    const img: HTMLImageElement | null = fixture.nativeElement.querySelector('img');
    expect(img).toBeTruthy();
    expect(img!.getAttribute('src')).toBe('data:image/png;base64,MOCK_QR');

    const secretEl: HTMLElement | null = fixture.nativeElement.querySelector(
      '[data-testid="mfa-setup-secret"]',
    );
    expect(secretEl?.textContent?.trim()).toBe('JBSWY3DPEHPK3PXP');
  });
});
