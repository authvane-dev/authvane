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
  template: `
    <div class="max-w-4xl space-y-6">
      <div>
        <h2 class="text-sm font-semibold text-foreground">Tenant Settings</h2>
        <p class="text-xs text-muted-foreground mt-0.5">
          Manage self-registration options and default roles for end users joining this tenant.
        </p>
      </div>

      <!-- Feedback Alerts -->
      <div *ngIf="successMessage()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
        {{ successMessage() }}
      </div>
      <div *ngIf="errorMessage()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
        {{ errorMessage() }}
      </div>

      <!-- Loading State -->
      <div *ngIf="loading()" class="py-12 text-center text-xs text-muted-foreground">
        Loading tenant settings...
      </div>

      <div *ngIf="!loading()" class="space-y-6">
        <!-- Client Integration Info Card -->
        <div class="p-5 border rounded-lg bg-card space-y-3">
          <h3 class="text-xs font-semibold text-foreground uppercase tracking-wider">Client Integration</h3>
          <p class="text-xs text-muted-foreground">
            Client applications use this Tenant Slug in the <code class="font-mono text-primary bg-muted px-1 py-0.5 rounded text-[11px]">POST /{{ appSlug() }}/auth/register</code> request payload.
          </p>
          <div>
            <label class="block text-xs font-medium text-muted-foreground mb-1">Tenant Slug</label>
            <div class="flex items-center space-x-2">
              <input
                type="text"
                readonly
                [value]="tenant()?.slug || ''"
                class="px-3 py-2 border rounded-md text-xs font-mono bg-muted text-foreground w-full max-w-sm cursor-text select-all"
              />
            </div>
          </div>
        </div>

        <!-- Registration & Role Settings Form -->
        <form [formGroup]="form" (ngSubmit)="onSubmit()" class="p-5 border rounded-lg bg-card space-y-5">
          <h3 class="text-xs font-semibold text-foreground uppercase tracking-wider">Access & Registration</h3>

          <!-- Self Registration Toggle -->
          <div class="flex items-start space-x-3 pt-1">
            <input
              id="selfRegToggle"
              type="checkbox"
              formControlName="selfRegistrationEnabled"
              class="mt-1 h-4 w-4 rounded border-input text-primary focus:ring-primary"
            />
            <div>
              <label for="selfRegToggle" class="text-xs font-medium text-foreground cursor-pointer">
                Enable Self-Registration
              </label>
              <p class="text-[11px] text-muted-foreground mt-0.5">
                When enabled, end users can register themselves directly into this tenant via client applications.
              </p>
            </div>
          </div>

          <!-- Default Role Selection -->
          <div class="pt-2">
            <label class="block text-xs font-medium text-foreground mb-1" for="defaultRole">
              Default End User Role
            </label>
            <p class="text-[11px] text-muted-foreground mb-2">
              Automatically assigned to users who register through self-registration.
            </p>
            <select
              id="defaultRole"
              formControlName="defaultRoleId"
              class="w-full max-w-sm px-3 py-2 border rounded-md text-xs bg-background text-foreground focus:outline-none focus:ring-2 focus:ring-primary"
            >
              <option value="">No Default Role (None)</option>
              <option *ngFor="let role of assignableRoles()" [value]="role.id">
                {{ role.name }} {{ role.description ? '- ' + role.description : '' }}
              </option>
            </select>
          </div>

          <!-- Submit Button -->
          <div class="pt-4 border-t flex justify-end">
            <button
              type="submit"
              [disabled]="saving()"
              class="px-4 py-2 bg-primary text-primary-foreground hover:bg-primary/90 text-xs font-semibold rounded-md shadow-sm transition-colors disabled:opacity-50"
            >
              {{ saving() ? 'Saving...' : 'Save Settings' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  `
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
    defaultRoleId: ['']
  });

  ngOnInit(): void {
    const slug = this.route.snapshot.paramMap.get('appSlug') ||
      this.route.parent?.snapshot.paramMap.get('appSlug') || '';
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
      }
    });
  }

  loadData(): void {
    this.loading.set(true);

    this.tenantService.getTenant(this.appId(), this.tenantId()).subscribe({
      next: (t) => {
        this.tenant.set(t);
        this.form.patchValue({
          selfRegistrationEnabled: !!t.selfRegistrationEnabled,
          defaultRoleId: t.defaultRoleId || ''
        });

        this.roleService.listRoles(this.appId(), this.tenantId()).subscribe({
          next: (roles) => {
            // Exclude TENANT_MANAGER role from default role choices
            this.assignableRoles.set(roles.filter(r => r.name !== 'TENANT_MANAGER'));
            this.loading.set(false);
          },
          error: (err) => {
            this.loading.set(false);
            this.errorMessage.set(err?.error?.detail || 'Failed to load roles.');
          }
        });
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to load tenant details.');
      }
    });
  }

  onSubmit(): void {
    this.saving.set(true);
    this.successMessage.set(null);
    this.errorMessage.set(null);

    const formVal = this.form.value;
    const req = {
      selfRegistrationEnabled: formVal.selfRegistrationEnabled,
      defaultRoleId: formVal.defaultRoleId ? formVal.defaultRoleId : undefined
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
      }
    });
  }
}
