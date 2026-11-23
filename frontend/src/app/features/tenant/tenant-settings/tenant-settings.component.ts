import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TenantSettingsService } from '../../../services/tenant';
import { RoleResponse, TenantResponse } from '../../../core/api/model/models';
import { problemMessage } from '../../../core/errors/problem-message';
import {
  FormFieldComponent,
  LabelDirective,
  InputDirective,
  ButtonDirective,
  ToastService,
  SelectComponent,
  CheckboxDirective,
  CopyButtonComponent,
  AlertComponent,
} from '../../../shared/ui';
import { PageHeaderComponent } from '../../../shared/layout';

@Component({
  selector: 'app-tenant-settings',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    FormFieldComponent,
    LabelDirective,
    InputDirective,
    ButtonDirective,
    SelectComponent,
    CheckboxDirective,
    CopyButtonComponent,
    AlertComponent,
    PageHeaderComponent,
  ],
  templateUrl: './tenant-settings.component.html',
})
export class TenantSettingsComponent implements OnInit {
  private tenantSettingsService = inject(TenantSettingsService);
  private route = inject(ActivatedRoute);
  private fb = inject(FormBuilder);
  private toast = inject(ToastService);

  appSlug = signal<string>('');
  appId = signal<string>('');
  tenantId = signal<string>('');

  tenant = signal<TenantResponse | null>(null);
  assignableRoles = signal<RoleResponse[]>([]);

  loading = signal<boolean>(true);
  saving = signal<boolean>(false);
  errorMessage = signal<string | null>(null);

  form: FormGroup = this.fb.group({
    selfRegistrationEnabled: [false],
    defaultRoleId: [null],
  });

  ngOnInit(): void {
    const slug =
      this.route.snapshot.paramMap.get('appSlug') ||
      this.route.parent?.snapshot.paramMap.get('appSlug') ||
      '';
    this.appSlug.set(slug);

    this.tenantSettingsService.getMe().subscribe({
      next: (meData) => {
        const resolvedAppId = meData.appId || '';
        const resolvedTenantId = meData.tenantId || '';
        this.appId.set(resolvedAppId);
        this.tenantId.set(resolvedTenantId);

        if (resolvedAppId && resolvedTenantId) {
          this.loadData();
        } else {
          this.loading.set(false);
          this.errorMessage.set('Tenant identity could not be determined.');
        }
      },
      error: () => {
        this.loading.set(false);
        this.errorMessage.set('Failed to verify session.');
      },
    });
  }

  loadData(): void {
    this.loading.set(true);

    this.tenantSettingsService.getTenant(this.appId(), this.tenantId()).subscribe({
      next: (t) => {
        this.tenant.set(t);
        this.form.patchValue({
          selfRegistrationEnabled: !!t.selfRegistrationEnabled,
          defaultRoleId: t.defaultRoleId || null,
        });

        this.tenantSettingsService.listAllRoles(this.appId(), this.tenantId()).subscribe({
          next: (roles) => {
            // Exclude TENANT_MANAGER role from default role choices
            this.assignableRoles.set(roles.filter((r) => r.name !== 'TENANT_MANAGER'));
            this.loading.set(false);
          },
          error: (err) => {
            this.loading.set(false);
            this.errorMessage.set(problemMessage(err, 'Failed to load roles.'));
          },
        });
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(problemMessage(err, 'Failed to load tenant details.'));
      },
    });
  }

  onSubmit(): void {
    this.saving.set(true);
    this.errorMessage.set(null);

    const formVal = this.form.value;
    const req = {
      selfRegistrationEnabled: formVal.selfRegistrationEnabled,
      defaultRoleId: formVal.defaultRoleId ? formVal.defaultRoleId : undefined,
    };

    this.tenantSettingsService.updateSettings(this.appId(), this.tenantId(), req).subscribe({
      next: (updated) => {
        this.tenant.set(updated);
        this.saving.set(false);
        this.toast.show({
          variant: 'success',
          description: 'Tenant settings updated successfully.',
        });
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMessage.set(problemMessage(err, 'Failed to update tenant settings.'));
      },
    });
  }
}
