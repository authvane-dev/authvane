import { Component, inject, input, output, signal } from '@angular/core';
import { Clipboard } from '@angular/cdk/clipboard';
import { LucideCopy as Copy, LucideDownload as Download, LucideDynamicIcon } from '@lucide/angular';
import { ButtonDirective } from '../ui/button/button.directive';
import { CheckboxDirective } from '../ui/checkbox/checkbox.directive';
import { ToastService } from '../ui/toast/toast.service';

@Component({
  selector: 'app-mfa-recovery-codes',
  standalone: true,
  imports: [ButtonDirective, CheckboxDirective, LucideDynamicIcon],
  template: `
    <div class="space-y-4">
      <div class="space-y-1">
        <h2 class="text-lg font-semibold text-foreground">Save your recovery codes</h2>
        <p class="text-sm text-muted-foreground">
          Each code works once. Use one if you lose access to your authenticator app.
        </p>
      </div>

      <div
        class="grid grid-cols-2 gap-2 rounded-md border border-border bg-muted/40 p-4 font-mono text-sm"
        data-testid="mfa-recovery-codes-grid"
      >
        @for (code of codes(); track code) {
          <div class="text-center tracking-wider select-all">{{ code }}</div>
        }
      </div>

      <div class="flex gap-2">
        <button hlmBtn variant="outline" type="button" class="flex-1" (click)="copyCodes()">
          <svg [lucideIcon]="icons.Copy" [size]="16" aria-hidden="true"></svg>
          Copy
        </button>
        <button hlmBtn variant="outline" type="button" class="flex-1" (click)="downloadCodes()">
          <svg [lucideIcon]="icons.Download" [size]="16" aria-hidden="true"></svg>
          Download
        </button>
      </div>

      <label class="flex items-center gap-2.5 text-sm text-foreground cursor-pointer select-none">
        <input
          hlmCheckbox
          type="checkbox"
          [checked]="savedConfirmed()"
          (change)="onCheckboxChange($event)"
        />
        <span>I saved these codes</span>
      </label>

      <button
        hlmBtn
        type="button"
        class="w-full"
        [disabled]="!savedConfirmed()"
        (click)="continued.emit()"
      >
        {{ continueLabel() }}
      </button>
    </div>
  `,
})
export class MfaRecoveryCodesComponent {
  readonly codes = input.required<string[]>();
  readonly continueLabel = input<string>('Continue');

  readonly continued = output<void>();

  private readonly clipboard = inject(Clipboard);
  private readonly toast = inject(ToastService);

  protected readonly savedConfirmed = signal(false);
  protected readonly icons = { Copy, Download };

  protected onCheckboxChange(event: Event): void {
    const target = event.target as HTMLInputElement;
    this.savedConfirmed.set(target.checked);
  }

  protected copyCodes(): void {
    const content = this.codes().join('\n');
    if (this.clipboard.copy(content)) {
      this.toast.show({ description: 'Recovery codes copied', variant: 'success' });
    }
  }

  protected downloadCodes(): void {
    const content = this.codes().join('\n') + '\n';
    const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'authvane-recovery-codes.txt';
    link.click();
    URL.revokeObjectURL(url);
  }
}
