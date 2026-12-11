import { Component, computed, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonDirective } from '../ui/button/button.directive';
import { InputDirective } from '../ui/input/input.directive';
import { LabelDirective } from '../ui/label/label.directive';
import { SpinnerComponent } from '../ui/spinner/spinner.component';

export interface MfaCodeSubmission {
  mode: 'totp' | 'recovery';
  value: string;
}

@Component({
  selector: 'app-mfa-code-input',
  standalone: true,
  imports: [FormsModule, ButtonDirective, InputDirective, LabelDirective, SpinnerComponent],
  template: `
    <form (ngSubmit)="onSubmit()" class="space-y-4">
      @if (mode() === 'totp') {
        <div class="space-y-1.5">
          <label hlmLabel [for]="inputId()">Verification code</label>
          <input
            hlmInput
            [id]="inputId()"
            name="mfaCode"
            type="text"
            inputmode="numeric"
            autocomplete="one-time-code"
            [attr.maxlength]="digits()"
            [placeholder]="totpPlaceholder()"
            class="font-mono tracking-widest text-center text-base"
            [value]="value()"
            (input)="onTotpInput($event)"
            (paste)="onTotpPaste($event)"
            [disabled]="loading()"
            required
          />
        </div>
      } @else {
        <div class="space-y-1.5">
          <label hlmLabel [for]="inputId()">Recovery code</label>
          <input
            hlmInput
            [id]="inputId()"
            name="mfaRecoveryCode"
            type="text"
            autocomplete="off"
            placeholder="XXXXX-XXXXX"
            class="font-mono tracking-wider text-center text-base uppercase"
            [value]="value()"
            (input)="onRecoveryInput($event)"
            [disabled]="loading()"
            required
          />
        </div>
      }

      @if (error()) {
        <p class="text-sm text-destructive" role="alert">{{ error() }}</p>
      }

      <button
        hlmBtn
        type="submit"
        class="w-full"
        [disabled]="loading() || !canSubmit()"
      >
        @if (loading()) {
          <app-spinner [size]="16" />
          {{ submittingLabel() }}
        } @else {
          {{ submitLabel() }}
        }
      </button>

      @if (allowRecoveryCode()) {
        <div class="text-center">
          <button
            type="button"
            class="text-sm text-muted-foreground hover:text-foreground underline underline-offset-4 cursor-pointer"
            (click)="toggleMode()"
            [disabled]="loading()"
          >
            @if (mode() === 'totp') {
              Use a recovery code instead
            } @else {
              Use an authenticator code instead
            }
          </button>
        </div>
      }
    </form>
  `,
})
export class MfaCodeInputComponent {
  private static nextId = 0;

  readonly digits = input<number>(6);
  readonly allowRecoveryCode = input<boolean>(false);
  readonly loading = input<boolean>(false);
  readonly error = input<string | null>(null);
  readonly submitLabel = input<string>('Verify');
  readonly submittingLabel = input<string>('Verifying…');

  readonly submitted = output<MfaCodeSubmission>();
  readonly modeChange = output<'totp' | 'recovery'>();

  protected readonly inputId = signal(`mfa-code-input-${++MfaCodeInputComponent.nextId}`);
  protected readonly mode = signal<'totp' | 'recovery'>('totp');
  protected readonly value = signal('');

  protected readonly totpPlaceholder = computed(() => '0'.repeat(this.digits()));
  protected readonly canSubmit = computed(() => {
    const trimmed = this.value().trim();
    if (this.mode() === 'totp') {
      return trimmed.length === this.digits();
    }
    return trimmed.length > 0;
  });

  protected onTotpInput(event: Event): void {
    const inputEl = event.target as HTMLInputElement;
    const cleaned = (inputEl.value ?? '').replace(/\D+/g, '').slice(0, this.digits());
    inputEl.value = cleaned;
    this.value.set(cleaned);
  }

  protected onRecoveryInput(event: Event): void {
    const inputEl = event.target as HTMLInputElement;
    this.value.set(inputEl.value ?? '');
  }

  protected onTotpPaste(event: ClipboardEvent): void {
    const text = event.clipboardData?.getData('text') ?? '';
    const cleaned = text.replace(/\D+/g, '').slice(0, this.digits());
    if (cleaned) {
      event.preventDefault();
      this.value.set(cleaned);
    }
  }

  protected toggleMode(): void {
    const next = this.mode() === 'totp' ? 'recovery' : 'totp';
    this.mode.set(next);
    this.value.set('');
    this.modeChange.emit(next);
  }

  protected onSubmit(): void {
    if (!this.canSubmit() || this.loading()) {
      return;
    }
    this.submitted.emit({
      mode: this.mode(),
      value: this.value().trim(),
    });
  }

  reset(): void {
    this.value.set('');
  }
}
