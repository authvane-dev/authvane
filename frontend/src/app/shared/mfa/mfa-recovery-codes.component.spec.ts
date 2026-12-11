import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { MfaRecoveryCodesComponent } from './mfa-recovery-codes.component';

describe('MfaRecoveryCodesComponent', () => {
  let fixture: ComponentFixture<MfaRecoveryCodesComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MfaRecoveryCodesComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(MfaRecoveryCodesComponent);
  });

  it('keeps Continue disabled until checkbox is checked and downloads codes as txt', () => {
    fixture.componentRef.setInput('codes', ['AAAAA-BBBBB', 'CCCCC-DDDDD']);
    fixture.detectChanges();

    let continuedCount = 0;
    fixture.componentInstance.continued.subscribe(() => continuedCount++);

    const buttons = Array.from(
      fixture.nativeElement.querySelectorAll('button'),
    ) as HTMLButtonElement[];
    const continueBtn = buttons.find((b) => b.textContent?.trim() === 'Continue')!;
    const downloadBtn = buttons.find((b) => b.textContent?.includes('Download'))!;
    expect(continueBtn.disabled).toBe(true);

    // Download creates a Blob with one code per line
    let capturedBlob: Blob | null = null;
    const createObjectURLSpy = vi.spyOn(URL, 'createObjectURL').mockImplementation((obj: Blob | MediaSource) => {
      capturedBlob = obj as Blob;
      return 'blob:mock-url';
    });
    const revokeSpy = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});

    downloadBtn.click();
    expect(createObjectURLSpy).toHaveBeenCalledTimes(1);
    expect(capturedBlob).not.toBeNull();
    expect(clickSpy).toHaveBeenCalledTimes(1);
    expect(revokeSpy).toHaveBeenCalledWith('blob:mock-url');

    createObjectURLSpy.mockRestore();
    revokeSpy.mockRestore();
    clickSpy.mockRestore();

    // Check confirmation checkbox -> enables Continue
    const checkbox: HTMLInputElement = fixture.nativeElement.querySelector(
      'input[type="checkbox"]',
    );
    checkbox.checked = true;
    checkbox.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(continueBtn.disabled).toBe(false);
    continueBtn.click();
    expect(continuedCount).toBe(1);
  });
});
