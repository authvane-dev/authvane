import { Component, effect, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TenantDetailStore } from '../tenant-detail.store';
import { PlatformTenantService } from '../../../../../../services/platform';
import {
  ToastService,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  FormHintComponent,
  CheckboxDirective,
  SelectComponent,
  AlertComponent,
} from '../../../../../../shared/ui';
import {
  DangerZoneComponent,
  DangerZoneItemComponent,
  SectionHeaderComponent,
} from '../../../../../../shared/layout';
import { ConfirmDialogComponent } from '../../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { problemMessage } from '../../../../../../core/errors/problem-message';
import { isHandledGlobally } from '../../../../../../core/interceptors/error.interceptor';
import { RoleResponse } from '../../../../../../core/api/model/models';

@Component({
  selector: 'app-platform-tenant-settings',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    FormHintComponent,
    CheckboxDirective,
    SelectComponent,
    AlertComponent,
    DangerZoneComponent,
    DangerZoneItemComponent,
    SectionHeaderComponent,
    ConfirmDialogComponent,
  ],
  templateUrl: './platform-tenant-settings.component.html',
})
export class PlatformTenantSettingsComponent {
  readonly store = inject(TenantDetailStore);
  private tenantService = inject(PlatformTenantService);
  private router = inject(Router);
  private toast = inject(ToastService);
  private fb = inject(FormBuilder);

  isSaving = signal<boolean>(false);
  errorMessage = signal<string | null>(null);

  confirmDisableOpen = signal<boolean>(false);
  confirmEnableOpen = signal<boolean>(false);
  confirmDeleteOpen = signal<boolean>(false);
  isActionLoading = signal<boolean>(false);

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    selfRegistrationEnabled: [true],
    defaultRoleId: [null as string | null],
  });

  get selectableRoles(): RoleResponse[] {
    return this.store.roles().filter((r) => !r.builtIn);
  }

  constructor() {
    effect(() => {
      const t = this.store.tenant();
      if (t) {
        this.settingsForm.patchValue({
          name: t.name || '',
          selfRegistrationEnabled: t.selfRegistrationEnabled ?? true,
          defaultRoleId: t.defaultRoleId || null,
        });
      }
    });
  }

  onSaveSettings(): void {
    if (this.settingsForm.invalid || this.isSaving()) return;

    const appId = this.store.appId();
    const tenantId = this.store.tenantId();
    if (!appId || !tenantId) return;

    this.isSaving.set(true);
    this.errorMessage.set(null);

    const val = this.settingsForm.value;
    const request = {
      name: val.name!.trim(),
      selfRegistrationEnabled: val.selfRegistrationEnabled ?? true,
      defaultRoleId: val.defaultRoleId || undefined,
    };

    this.tenantService.updateTenant(appId, tenantId, request).subscribe({
      next: (updated) => {
        this.isSaving.set(false);
        this.store.setTenant(updated);
        this.toast.show({ variant: 'success', description: 'Tenant settings saved.' });
      },
      error: (err) => {
        this.isSaving.set(false);
        this.errorMessage.set(problemMessage(err, 'Failed to update tenant settings.'));
      },
    });
  }

  onDisable(): void {
    const appId = this.store.appId();
    const tenantId = this.store.tenantId();
    if (!appId || !tenantId) return;

    this.isActionLoading.set(true);
    this.tenantService.disableTenant(appId, tenantId).subscribe({
      next: () => {
        this.isActionLoading.set(false);
        this.confirmDisableOpen.set(false);
        this.toast.show({ variant: 'success', description: 'Tenant disabled.' });
        this.store.reloadTenant();
      },
      error: (err) => {
        this.isActionLoading.set(false);
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }

  onEnable(): void {
    const appId = this.store.appId();
    const tenantId = this.store.tenantId();
    if (!appId || !tenantId) return;

    this.isActionLoading.set(true);
    this.tenantService.enableTenant(appId, tenantId).subscribe({
      next: () => {
        this.isActionLoading.set(false);
        this.confirmEnableOpen.set(false);
        this.toast.show({ variant: 'success', description: 'Tenant enabled.' });
        this.store.reloadTenant();
      },
      error: (err) => {
        this.isActionLoading.set(false);
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }

  onDelete(): void {
    const appId = this.store.appId();
    const tenantId = this.store.tenantId();
    if (!appId || !tenantId) return;

    this.isActionLoading.set(true);
    this.tenantService.deleteTenant(appId, tenantId).subscribe({
      next: () => {
        this.isActionLoading.set(false);
        this.confirmDeleteOpen.set(false);
        this.toast.show({ variant: 'success', description: 'Tenant deleted.' });
        this.router.navigate(['/admin/apps', appId, 'tenants']);
      },
      error: (err) => {
        this.isActionLoading.set(false);
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }
}
