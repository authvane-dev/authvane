import { Component, OnInit, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
import { SessionStore } from '../../../../core/auth/session-store';
import { MfaSetupResponse } from '../../../../core/api/model/models';
import { problemCode, problemMessage } from '../../../../core/errors/problem-message';
import { MfaSetupPanelComponent } from '../../../../shared/mfa/mfa-setup-panel.component';
import { MfaRecoveryCodesComponent } from '../../../../shared/mfa/mfa-recovery-codes.component';
import { AlertComponent, SpinnerComponent } from '../../../../shared/ui';

@Component({
  selector: 'app-tenant-mfa-setup',
  standalone: true,
  imports: [MfaSetupPanelComponent, MfaRecoveryCodesComponent, AlertComponent, SpinnerComponent],
  template: `
    <section class="w-full max-w-[440px] md:rounded-xl md:border md:bg-card md:p-8">
      @if (recoveryCodes()) {
        <app-mfa-recovery-codes [codes]="recoveryCodes()!" (continued)="onContinue()" />
      } @else {
        <div class="mb-6 grid gap-1">
          <h1 class="text-2xl leading-8 font-semibold tracking-tight">
            Set up two-step verification
          </h1>
          <p class="text-sm text-muted-foreground">
            Scan the QR code with your authenticator app, then enter the code it generates.
          </p>
        </div>

        @if (setupError()) {
          <app-alert tone="error" title="Could not start setup">
            {{ setupError() }}
          </app-alert>
        } @else if (loadingSetup() || !setup()) {
          <div class="flex items-center justify-center py-10">
            <app-spinner [size]="24" />
          </div>
        } @else {
          <app-mfa-setup-panel
            [secret]="setup()!.secret!"
            [otpauthUri]="setup()!.otpauthUri!"
            [digits]="setup()!.digits ?? digits()"
            [loading]="verifying()"
            [error]="verifyError()"
            submitLabel="Verify and continue"
            submittingLabel="Verifying…"
            (confirmCode)="onConfirm($event)"
          />
        }
      }
    </section>
  `,
})
export class TenantMfaSetupComponent implements OnInit {
  private readonly tenantAuthService = inject(TenantAuthService);
  private readonly sessionStore = inject(SessionStore);
  private readonly router = inject(Router);

  readonly appSlug = input.required<string>();

  protected readonly loadingSetup = signal(true);
  protected readonly setupError = signal<string | null>(null);
  protected readonly setup = signal<MfaSetupResponse | null>(null);
  protected readonly verifying = signal(false);
  protected readonly verifyError = signal<string | null>(null);
  protected readonly recoveryCodes = signal<string[] | null>(null);
  protected readonly digits = signal(6);

  private mfaToken: string | null = null;
  private returnUrl: string | null = null;

  ngOnInit(): void {
    const slug = this.appSlug();
    const navState = (history.state ?? {}) as {
      mfaToken?: string;
      digits?: number;
      returnUrl?: string;
    };
    this.mfaToken = navState.mfaToken ?? null;
    this.returnUrl = navState.returnUrl ?? null;
    if (typeof navState.digits === 'number') {
      this.digits.set(navState.digits);
    }

    if (!this.mfaToken) {
      this.router.navigate(['/', slug, 'login']);
      return;
    }

    this.tenantAuthService.setupMfa(slug, this.mfaToken).subscribe({
      next: (res) => {
        this.loadingSetup.set(false);
        this.setup.set(res);
      },
      error: (err) => {
        this.loadingSetup.set(false);
        if (problemCode(err) === 'invalid_grant') {
          this.router.navigate(['/', slug, 'login'], { queryParams: { mfaExpired: '1' } });
        } else {
          this.setupError.set(problemMessage(err, 'Could not start two-step verification setup.'));
        }
      },
    });
  }

  protected onConfirm(code: string): void {
    if (!this.mfaToken) return;
    const slug = this.appSlug();
    this.verifying.set(true);
    this.verifyError.set(null);

    this.tenantAuthService.verifyMfaOtp(slug, this.mfaToken, code).subscribe({
      next: (res) => {
        this.verifying.set(false);
        if (res.accessToken) {
          this.sessionStore.setAppSession(slug, res.accessToken, res.refreshToken);
          this.sessionStore.setActiveScope({ kind: 'app', appSlug: slug });
        }
        const codes = res.mfaRecoveryCodes ?? [];
        if (codes.length > 0) {
          this.recoveryCodes.set(codes);
        } else {
          this.onContinue();
        }
      },
      error: (err) => {
        this.verifying.set(false);
        const errCode = problemCode(err);
        if (errCode === 'invalid_mfa_code') {
          this.verifyError.set("That code didn't work. Try again.");
        } else if (errCode === 'invalid_grant') {
          this.router.navigate(['/', slug, 'login'], { queryParams: { mfaExpired: '1' } });
        } else {
          this.verifyError.set(problemMessage(err, "That code didn't work. Try again."));
        }
      },
    });
  }

  protected onContinue(): void {
    const slug = this.appSlug();
    this.tenantAuthService.getMe().subscribe({
      next: (me) => {
        if (me.principalType === 'USER' && me.isTenantManager && me.appSlug === slug) {
          if (this.returnUrl) {
            this.router.navigateByUrl(this.returnUrl);
          } else {
            this.router.navigate([slug, 'tenant', 'overview']);
          }
        } else {
          this.sessionStore.clearAppSession(slug);
          this.router.navigate(['/', slug, 'login'], { queryParams: { error: 'forbidden' } });
        }
      },
      error: () => {
        this.sessionStore.clearAppSession(slug);
        this.router.navigate(['/', slug, 'login']);
      },
    });
  }
}
