import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AccountMFAService } from '../../../core/api/api/account-mfa.service';
import { MfaSetupResponse, MfaStatusResponse } from '../../../core/api/model/models';
import { problemCode, problemMessage } from '../../../core/errors/problem-message';
import { PageHeaderComponent } from '../../../shared/layout/page-header/page-header.component';
import { MfaSetupPanelComponent } from '../../../shared/mfa/mfa-setup-panel.component';
import { MfaRecoveryCodesComponent } from '../../../shared/mfa/mfa-recovery-codes.component';
import {
  MfaCodeInputComponent,
  MfaCodeSubmission,
} from '../../../shared/mfa/mfa-code-input.component';
import {
  AlertComponent,
  ButtonDirective,
  CardComponent,
  SpinnerComponent,
  ToastService,
} from '../../../shared/ui';

type SecurityPanel = 'idle' | 'setup' | 'recovery-codes' | 'regenerate' | 'disable';

@Component({
  selector: 'app-tenant-account-security',
  standalone: true,
  imports: [
    PageHeaderComponent,
    MfaSetupPanelComponent,
    MfaRecoveryCodesComponent,
    MfaCodeInputComponent,
    AlertComponent,
    ButtonDirective,
    CardComponent,
    SpinnerComponent,
  ],
  templateUrl: './tenant-account-security.component.html',
})
export class TenantAccountSecurityComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly mfaApi = inject(AccountMFAService);
  private readonly toast = inject(ToastService);

  readonly appSlug = signal<string>('');
  readonly loading = signal(true);
  readonly errorMessage = signal<string | null>(null);
  readonly status = signal<MfaStatusResponse | null>(null);

  readonly panel = signal<SecurityPanel>('idle');
  readonly setupData = signal<MfaSetupResponse | null>(null);
  readonly recoveryCodes = signal<string[]>([]);
  readonly actionLoading = signal(false);
  readonly actionError = signal<string | null>(null);

  ngOnInit(): void {
    let currentRoute: ActivatedRoute | null = this.route;
    let slug = currentRoute.snapshot.paramMap.get('appSlug');
    while (!slug && currentRoute.parent) {
      currentRoute = currentRoute.parent;
      slug = currentRoute.snapshot.paramMap.get('appSlug');
    }
    this.appSlug.set(slug ?? '');
    this.loadStatus();
  }

  loadStatus(): void {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.mfaApi.getAccountMfaStatus(this.appSlug()).subscribe({
      next: (res) => {
        this.status.set(res);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err, 'Could not load account security settings.'));
        this.loading.set(false);
      },
    });
  }

  startSetup(): void {
    this.actionLoading.set(true);
    this.actionError.set(null);
    this.mfaApi.setupAccountTotp(this.appSlug()).subscribe({
      next: (res) => {
        this.setupData.set(res);
        this.panel.set('setup');
        this.actionLoading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err, 'Could not start two-step verification setup.'));
        this.actionLoading.set(false);
      },
    });
  }

  confirmSetup(code: string): void {
    this.actionLoading.set(true);
    this.actionError.set(null);
    this.mfaApi.confirmAccountTotp(this.appSlug(), { code }).subscribe({
      next: (res) => {
        this.recoveryCodes.set(res.recoveryCodes ?? []);
        this.panel.set('recovery-codes');
        this.actionLoading.set(false);
        this.toast.show({ description: 'Two-step verification turned on', variant: 'success' });
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.actionError.set(
          problemCode(err) === 'invalid_mfa_code'
            ? "That code didn't work. Try again."
            : problemMessage(err, "That code didn't work. Try again."),
        );
      },
    });
  }

  openRegenerate(): void {
    this.actionError.set(null);
    this.panel.set('regenerate');
  }

  submitRegenerate(submission: MfaCodeSubmission): void {
    this.actionLoading.set(true);
    this.actionError.set(null);
    this.mfaApi.regenerateAccountRecoveryCodes(this.appSlug(), { code: submission.value }).subscribe({
      next: (res) => {
        this.recoveryCodes.set(res.recoveryCodes ?? []);
        this.panel.set('recovery-codes');
        this.actionLoading.set(false);
        this.toast.show({ description: 'New recovery codes generated', variant: 'success' });
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.actionError.set(
          problemCode(err) === 'invalid_mfa_code'
            ? "That code didn't work. Try again."
            : problemMessage(err, "That code didn't work. Try again."),
        );
      },
    });
  }

  openDisable(): void {
    this.actionError.set(null);
    this.panel.set('disable');
  }

  submitDisable(submission: MfaCodeSubmission): void {
    this.actionLoading.set(true);
    this.actionError.set(null);
    const payload =
      submission.mode === 'totp'
        ? { code: submission.value }
        : { recoveryCode: submission.value };
    this.mfaApi.disableAccountMfa(this.appSlug(), payload).subscribe({
      next: () => {
        this.actionLoading.set(false);
        this.panel.set('idle');
        this.toast.show({ description: 'Two-step verification turned off', variant: 'success' });
        this.loadStatus();
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.actionError.set(
          problemCode(err) === 'invalid_mfa_code'
            ? "That code didn't work. Try again."
            : problemMessage(err, "That code didn't work. Try again."),
        );
      },
    });
  }

  cancelPanel(): void {
    this.panel.set('idle');
    this.actionError.set(null);
  }

  finishRecoveryCodes(): void {
    this.recoveryCodes.set([]);
    this.panel.set('idle');
    this.loadStatus();
  }
}
