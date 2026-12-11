import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { MfaCodeInputComponent, MfaCodeSubmission } from './mfa-code-input.component';

describe('MfaCodeInputComponent', () => {
  let fixture: ComponentFixture<MfaCodeInputComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MfaCodeInputComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(MfaCodeInputComponent);
  });

  it('strips non-digits and submits a 6-digit TOTP code', () => {
    fixture.componentRef.setInput('digits', 6);
    fixture.detectChanges();

    const submissions: MfaCodeSubmission[] = [];
    fixture.componentInstance.submitted.subscribe((s) => submissions.push(s));

    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
    input.value = '12a34 5678';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect(input.value).toBe('123456');

    const form: HTMLFormElement = fixture.nativeElement.querySelector('form');
    form.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(submissions).toEqual([{ mode: 'totp', value: '123456' }]);
  });

  it('switches to recovery code mode when allowRecoveryCode is true', () => {
    fixture.componentRef.setInput('allowRecoveryCode', true);
    fixture.detectChanges();

    const submissions: MfaCodeSubmission[] = [];
    fixture.componentInstance.submitted.subscribe((s) => submissions.push(s));

    const buttons = Array.from(
      fixture.nativeElement.querySelectorAll('button'),
    ) as HTMLButtonElement[];
    const switchBtn = buttons.find((b) =>
      b.textContent?.includes('Use a recovery code instead'),
    );
    expect(switchBtn).toBeTruthy();

    switchBtn!.click();
    fixture.detectChanges();

    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
    input.value = 'K7QM2-XP4RA';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const form: HTMLFormElement = fixture.nativeElement.querySelector('form');
    form.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(submissions).toEqual([{ mode: 'recovery', value: 'K7QM2-XP4RA' }]);
  });
});
