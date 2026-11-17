import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TenantManagementService } from '../../../core/api/api/tenant-management.service';
import { RoleManagementService } from '../../../core/api/api/role-management.service';
import { MeService } from '../../../core/api/api/me.service';
import { TenantResponse } from '../../../core/api/model/tenant-response';
import { RoleResponse } from '../../../core/api/model/role-response';

@Component({
  selector: 'app-tenant-settings',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './tenant-settings.component.html',
  styleUrl: './tenant-settings.component.css',
})
export class TenantSettingsComponent implements OnInit {
  private tenantService = inject(TenantManagementService);
  private roleService = inject(RoleManagementService);
  private meService = inject(MeService);
  private route = inject(ActivatedRoute);
  private fb = inject(FormBuilder);

  appSlug = signal<string>('');
  appId = signal<string>('');
  tenantId = signal<string>('');

  tenant = signal<TenantResponse | null>(null);
  assignableRoles = signal<RoleResponse[]>([]);

  loading = signal<boolean>(true);
  saving = signal<boolean>(false);
  successMessage = signal<string | null>(null);
  errorMessage = signal<string | null>(null);

  form: FormGroup = this.fb.group({
    selfRegistrationEnabled: [false],
    defaultRoleId: [''],
  });

  ngOnInit(): void {
    const slug =
      this.route.snapshot.paramMap.get('appSlug') ||
      this.route.parent?.snapshot.paramMap.get('appSlug') ||
      '';
    this.appSlug.set(slug);

    this.meService.me().subscribe({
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

    this.tenantService.getTenant(this.appId(), this.tenantId()).subscribe({
      next: (t) => {
        this.tenant.set(t);
        this.form.patchValue({
          selfRegistrationEnabled: !!t.selfRegistrationEnabled,
          defaultRoleId: t.defaultRoleId || '',
        });

        this.roleService.listRoles(this.appId(), this.tenantId()).subscribe({
          next: (roles) => {
            // Exclude TENANT_MANAGER role from default role choices
            this.assignableRoles.set(roles.filter((r) => r.name !== 'TENANT_MANAGER'));
            this.loading.set(false);
          },
          error: (err) => {
            this.loading.set(false);
            this.errorMessage.set(err?.error?.detail || 'Failed to load roles.');
          },
        });
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to load tenant details.');
      },
    });
  }

  onSubmit(): void {
    this.saving.set(true);
    this.successMessage.set(null);
    this.errorMessage.set(null);

    const formVal = this.form.value;
    const req = {
      selfRegistrationEnabled: formVal.selfRegistrationEnabled,
      defaultRoleId: formVal.defaultRoleId ? formVal.defaultRoleId : undefined,
    };

    this.tenantService.updateTenantSettings(this.appId(), this.tenantId(), req).subscribe({
      next: (updated) => {
        this.tenant.set(updated);
        this.saving.set(false);
        this.successMessage.set('Tenant settings updated successfully.');
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to update tenant settings.');
      },
    });
  }
}
