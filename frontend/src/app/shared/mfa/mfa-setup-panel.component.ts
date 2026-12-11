import { Component, effect, input, output, signal } from '@angular/core';
import { CopyButtonComponent } from '../ui/copy-button/copy-button.component';
import { MfaCodeInputComponent, MfaCodeSubmission } from './mfa-code-input.component';

@Component({
  selector: 'app-mfa-setup-panel',
  standalone: true,
  imports: [CopyButtonComponent, MfaCodeInputComponent],
  template: `
    <div class="space-y-5">
      <div class="flex flex-col items-center gap-3">
        @if (qrDataUrl()) {
          <div class="rounded-lg border border-border bg-white p-3">
            <img
              [src]="qrDataUrl()"
              alt="Authenticator QR code"
              width="200"
              height="200"
              class="block h-[200px] w-[200px]"
            />
          </div>
        } @else {
          <div
            class="flex h-[226px] w-[226px] items-center justify-center rounded-lg border border-border bg-muted/30 text-sm text-muted-foreground"
          >
            Generating QR code…
          </div>
        }
      </div>

      <div class="space-y-1.5">
        <p class="text-sm text-muted-foreground">Can't scan? Enter this key instead.</p>
        <div
          class="flex items-center justify-between gap-2 rounded-md border border-border bg-muted/40 px-3 py-2"
        >
          <code class="font-mono text-sm break-all select-all" data-testid="mfa-setup-secret">{{
            secret()
          }}</code>
          <app-copy-button [value]="secret()" label="Copy setup key" />
        </div>
      </div>

      <app-mfa-code-input
        [digits]="digits()"
        [allowRecoveryCode]="false"
        [loading]="loading()"
        [error]="error()"
        [submitLabel]="submitLabel()"
        [submittingLabel]="submittingLabel()"
        (submitted)="onCodeSubmitted($event)"
      />
    </div>
  `,
})
export class MfaSetupPanelComponent {
  readonly secret = input.required<string>();
  readonly otpauthUri = input.required<string>();
  readonly digits = input<number>(6);
  readonly loading = input<boolean>(false);
  readonly error = input<string | null>(null);
  readonly submitLabel = input<string>('Verify and continue');
  readonly submittingLabel = input<string>('Verifying…');

  readonly confirmCode = output<string>();

  protected readonly qrDataUrl = signal<string | null>(null);

  constructor() {
    effect(() => {
      const uri = this.otpauthUri();
      if (!uri) {
        this.qrDataUrl.set(null);
        return;
      }
      void this.renderQr(uri);
    });
  }

  private async renderQr(uri: string): Promise<void> {
    try {
      const mod = (await import('qrcode')) as {
        toDataURL?: (text: string, opts: { width: number; margin: number }) => Promise<string>;
        default?: {
          toDataURL?: (text: string, opts: { width: number; margin: number }) => Promise<string>;
        };
      };
      const toDataURL = mod.toDataURL ?? mod.default?.toDataURL;
      if (!toDataURL) {
        this.qrDataUrl.set(null);
        return;
      }
      const dataUrl = await toDataURL(uri, { width: 200, margin: 1 });
      if (this.otpauthUri() === uri) {
        this.qrDataUrl.set(dataUrl);
      }
    } catch {
      this.qrDataUrl.set(null);
    }
  }

  protected onCodeSubmitted(submission: MfaCodeSubmission): void {
    this.confirmCode.emit(submission.value);
  }
}
