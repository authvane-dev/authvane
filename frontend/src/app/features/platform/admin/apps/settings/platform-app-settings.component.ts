import { Component, effect, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { LucideDynamicIcon, LucideLock as Lock } from '@lucide/angular';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui/toast/toast.service';
import { problemMessage } from '../../../../../core/errors/problem-message';
import { UpdateAppRequest, UpdateAppRequestMfaPolicyEnum } from '../../../../../core/api';
import {
  AlertComponent,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  FormErrorComponent,
  FormHintComponent,
  CopyButtonComponent,
} from '../../../../../shared/ui';
import { DangerZoneComponent, DangerZoneItemComponent } from '../../../../../shared/layout';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';

function validHttpUrl(control: { value: string | null }) {
  if (!control.value) return null;
  const val = control.value.trim();
  if (!val) return null;
  if (val.includes('?') || val.includes('#')) {
    return { noQueryOrFragment: true };
  }
  let url: URL;
  try {
    url = new URL(val);
  } catch {
    return { invalidUrl: true };
  }
  if (url.protocol === 'https:') {
    return url.hostname ? null : { invalidUrl: true };
  }
  if (url.protocol === 'http:') {
    return url.hostname === 'localhost' || url.hostname === '127.0.0.1'
      ? null
      : { httpsRequired: true };
  }
  return { invalidUrl: true };
}

@Component({
  selector: 'app-platform-app-settings',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    FormErrorComponent,
    FormHintComponent,
    ConfirmDialogComponent,
    AlertComponent,
    CopyButtonComponent,
    DangerZoneComponent,
    DangerZoneItemComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-app-settings.component.html',
})
export class PlatformAppSettingsComponent {
  protected readonly store = inject(AppDetailStore);
  private readonly appService = inject(PlatformAppService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly Lock = Lock;

  savingSettings = signal(false);
  settingsError = signal<string | null>(null);

  showDisableConfirm = signal(false);
  disabling = signal(false);
  disableError = signal<string | null>(null);

  enabling = signal(false);
  enableError = signal<string | null>(null);

  savingTurnstile = signal(false);
  removingTurnstile = signal(false);
  showTurnstileRemoveConfirm = signal(false);
  turnstileError = signal<string | null>(null);

  selectedMfaPolicy = signal<UpdateAppRequestMfaPolicyEnum>(
    UpdateAppRequestMfaPolicyEnum.Optional,
  );
  savingMfaPolicy = signal(false);
  mfaPolicyError = signal<string | null>(null);
  showRequireMfaConfirm = signal(false);

  protected readonly mfaPolicyOptions: ReadonlyArray<{
    value: UpdateAppRequestMfaPolicyEnum;
    label: string;
    description: string;
  }> = [
    {
      value: UpdateAppRequestMfaPolicyEnum.Off,
      label: 'Off',
      description: "Users can't set up two-step verification.",
    },
    {
      value: UpdateAppRequestMfaPolicyEnum.Optional,
      label: 'Optional',
      description: 'Users can turn it on in your app.',
    },
    {
      value: UpdateAppRequestMfaPolicyEnum.Required,
      label: 'Required',
      description: 'Users must set it up at their next sign-in.',
    },
  ];

  turnstileForm = this.fb.group({
    siteKey: ['', [Validators.required, Validators.maxLength(100)]],
    secretKey: ['', [Validators.required, Validators.maxLength(200)]],
  });

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(255)]],
    emailLinkBaseUrl: ['', [validHttpUrl, Validators.maxLength(500)]],
  });

  constructor() {
    effect(() => {
      const app = this.store.app();
      if (app) {
        this.settingsForm.patchValue({
          name: app.name || '',
          description: app.description || '',
          emailLinkBaseUrl: app.emailLinkBaseUrl || '',
        });
        this.selectedMfaPolicy.set(this.toUpdateMfaPolicy(app.mfaPolicy));
      }
    });
  }

  linkPreview(path: string): string {
    const base = (this.settingsForm.controls.emailLinkBaseUrl.value ?? '')
      .trim()
      .replace(/\/+$/, '');
    if (base) {
      return `${base}/${path}`;
    }
    return `${window.location.origin}/${this.store.app()?.slug ?? ''}/${path}`;
  }

  onSaveSettings(): void {
    if (this.settingsForm.invalid || !this.store.appId()) {
      return;
    }

    this.savingSettings.set(true);
    this.settingsError.set(null);

    const val = this.settingsForm.getRawValue();
    const req: UpdateAppRequest = {
      name: (val.name ?? '').trim(),
      description: (val.description ?? '').trim(),
      emailLinkBaseUrl: (val.emailLinkBaseUrl ?? '').trim(),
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

  onEnableTurnstile(): void {
    if (this.turnstileForm.invalid || !this.store.appId()) {
      return;
    }

    const siteKey = (this.turnstileForm.value.siteKey ?? '').trim();
    const secretKey = (this.turnstileForm.value.secretKey ?? '').trim();
    if (!siteKey || !secretKey) {
      return;
    }

    this.savingTurnstile.set(true);
    this.turnstileError.set(null);

    this.appService.configureTurnstile(this.store.appId(), { siteKey, secretKey }).subscribe({
      next: () => {
        this.savingTurnstile.set(false);
        this.turnstileForm.reset({ siteKey: '', secretKey: '' });
        this.toast.show({ variant: 'success', description: 'Bot protection turned on.' });
        this.store.reload();
      },
      error: (err) => {
        this.savingTurnstile.set(false);
        this.turnstileError.set(problemMessage(err, 'Failed to turn on bot protection.'));
      },
    });
  }

  onConfirmRemoveTurnstile(): void {
    if (!this.store.appId()) {
      return;
    }

    this.removingTurnstile.set(true);
    this.turnstileError.set(null);

    this.appService.removeTurnstile(this.store.appId()).subscribe({
      next: () => {
        this.removingTurnstile.set(false);
        this.showTurnstileRemoveConfirm.set(false);
        this.toast.show({ variant: 'success', description: 'Bot protection turned off.' });
        this.store.reload();
      },
      error: (err) => {
        this.removingTurnstile.set(false);
        this.showTurnstileRemoveConfirm.set(false);
        this.turnstileError.set(problemMessage(err, 'Failed to turn off bot protection.'));
      },
    });
  }

  onSaveMfaPolicy(): void {
    const current = this.toUpdateMfaPolicy(this.store.app()?.mfaPolicy);
    const next = this.selectedMfaPolicy();
    if (!this.store.appId() || next === current) {
      return;
    }
    if (next === UpdateAppRequestMfaPolicyEnum.Required) {
      this.mfaPolicyError.set(null);
      this.showRequireMfaConfirm.set(true);
      return;
    }
    this.saveMfaPolicy(next);
  }

  onConfirmRequireMfa(): void {
    this.saveMfaPolicy(UpdateAppRequestMfaPolicyEnum.Required);
  }

  onCancelRequireMfa(open: boolean): void {
    this.showRequireMfaConfirm.set(open);
    if (!open && !this.savingMfaPolicy()) {
      this.selectedMfaPolicy.set(this.toUpdateMfaPolicy(this.store.app()?.mfaPolicy));
    }
  }

  private toUpdateMfaPolicy(value: string | undefined): UpdateAppRequestMfaPolicyEnum {
    if (value === UpdateAppRequestMfaPolicyEnum.Off) return UpdateAppRequestMfaPolicyEnum.Off;
    if (value === UpdateAppRequestMfaPolicyEnum.Required)
      return UpdateAppRequestMfaPolicyEnum.Required;
    return UpdateAppRequestMfaPolicyEnum.Optional;
  }

  private saveMfaPolicy(policy: UpdateAppRequestMfaPolicyEnum): void {
    this.savingMfaPolicy.set(true);
    this.mfaPolicyError.set(null);

    this.appService.updateApp(this.store.appId(), { mfaPolicy: policy }).subscribe({
      next: (updated) => {
        this.savingMfaPolicy.set(false);
        this.showRequireMfaConfirm.set(false);
        this.store.setApp(updated);
        this.toast.show({
          variant: 'success',
          description: 'Multi-factor authentication policy saved.',
        });
      },
      error: (err) => {
        this.savingMfaPolicy.set(false);
        this.mfaPolicyError.set(
          problemMessage(err, 'Failed to update multi-factor authentication policy.'),
        );
      },
    });
  }
}
