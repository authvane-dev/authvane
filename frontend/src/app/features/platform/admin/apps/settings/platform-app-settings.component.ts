import { Component, computed, effect, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui/toast/toast.service';
import { problemMessage } from '../../../../../core/errors/problem-message';
import { ButtonDirective, InputDirective, LabelDirective } from '../../../../../shared/ui';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';

function validHttpUrl(control: { value: string | null }) {
  if (!control.value) return null;
  const val = control.value.trim();
  if (!val.startsWith('http://') && !val.startsWith('https://')) {
    return { invalidUrl: true };
  }
  if (val.includes('?') || val.includes('#')) {
    return { noQueryOrFragment: true };
  }
  try {
    new URL(val);
    return null;
  } catch {
    return { invalidUrl: true };
  }
}

@Component({
  selector: 'app-platform-app-settings',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    ConfirmDialogComponent,
  ],
  templateUrl: './platform-app-settings.component.html',
})
export class PlatformAppSettingsComponent {
  protected readonly store = inject(AppDetailStore);
  private readonly appService = inject(PlatformAppService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  savingSettings = signal(false);
  settingsError = signal<string | null>(null);

  showDisableConfirm = signal(false);
  disabling = signal(false);
  disableError = signal<string | null>(null);

  enabling = signal(false);
  enableError = signal<string | null>(null);

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(255)]],
    verifyEmailUrl: ['', [Validators.required, validHttpUrl]],
    resetPasswordUrl: ['', [Validators.required, validHttpUrl]],
    acceptInvitationUrl: ['', [Validators.required, validHttpUrl]],
  });

  readonly forgotPasswordUrl = computed(() => {
    const raw = this.settingsForm.get('resetPasswordUrl')?.value?.trim() || '';
    if (raw.endsWith('/reset-password')) {
      return raw.slice(0, -'/reset-password'.length) + '/forgot-password';
    }
    return raw ? `${raw}/forgot-password` : '';
  });

  constructor() {
    effect(() => {
      const app = this.store.app();
      if (app) {
        this.settingsForm.patchValue({
          name: app.name || '',
          description: app.description || '',
          verifyEmailUrl: app.verifyEmailUrl || '',
          resetPasswordUrl: app.resetPasswordUrl || '',
          acceptInvitationUrl: app.acceptInvitationUrl || '',
        });
      }
    });
  }

  onSaveSettings(): void {
    if (this.settingsForm.invalid || !this.store.appId()) {
      return;
    }

    this.savingSettings.set(true);
    this.settingsError.set(null);

    const val = this.settingsForm.value;
    const req = {
      name: val.name!,
      description: val.description || undefined,
      verifyEmailUrl: val.verifyEmailUrl!,
      resetPasswordUrl: val.resetPasswordUrl!,
      acceptInvitationUrl: val.acceptInvitationUrl!,
    };

    this.appService.updateApp(this.store.appId(), req).subscribe({
      next: (updated) => {
        this.savingSettings.set(false);
        this.store.setApp(updated);
        this.toast.show({ variant: 'success', description: 'Application settings saved.' });
      },
      error: (err) => {
        this.savingSettings.set(false);
        this.settingsError.set(problemMessage(err, 'Failed to update settings.'));
      },
    });
  }

  onConfirmDisable(): void {
    this.disabling.set(true);
    this.disableError.set(null);

    this.appService.disableApp(this.store.appId()).subscribe({
      next: () => {
        this.disabling.set(false);
        this.showDisableConfirm.set(false);
        this.toast.show({ variant: 'success', description: 'Application disabled.' });
        this.store.reload();
      },
      error: (err) => {
        this.disabling.set(false);
        this.disableError.set(problemMessage(err, 'Failed to disable application.'));
      },
    });
  }

  onEnableApp(): void {
    this.enabling.set(true);
    this.enableError.set(null);

    this.appService.enableApp(this.store.appId()).subscribe({
      next: () => {
        this.enabling.set(false);
        this.toast.show({ variant: 'success', description: 'Application enabled.' });
        this.store.reload();
      },
      error: (err) => {
        this.enabling.set(false);
        this.enableError.set(problemMessage(err, 'Failed to enable application.'));
      },
    });
  }
}
