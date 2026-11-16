import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TenantManagementService } from '../../../../core/api/api/tenant-management.service';
import { AppManagementService } from '../../../../core/api/api/app-management.service';
import { TenantResponse } from '../../../../core/api/model/tenant-response';
import { AppResponse } from '../../../../core/api/model/app-response';
import { RoleResponse } from '../../../../core/api/model/role-response';

@Component({
  selector: 'app-tenant-detail',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, FormsModule, RouterLink],
  template: `
    <div class="space-y-6">
      <!-- Breadcrumbs and Header -->
      <div>
        <div class="flex items-center space-x-2 text-xs text-muted-foreground mb-2">
          <a routerLink="/admin/apps" class="hover:underline">Applications</a>
          <span>/</span>
          <a [routerLink]="['/admin/apps', appId()]" class="hover:underline">{{ app()?.name || 'Application' }}</a>
          <span>/</span>
          <span class="text-foreground font-medium">{{ tenant()?.name || 'Tenant' }}</span>
        </div>

        <div class="flex items-center justify-between">
          <div class="flex items-center space-x-3">
            <h1 class="text-2xl font-bold tracking-tight text-foreground">{{ tenant()?.name }}</h1>
            <span
              *ngIf="tenant()"
              class="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium"
              [ngClass]="{
                'bg-green-500/10 text-green-700 dark:text-green-300': tenant()?.status === 'ACTIVE',
                'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': tenant()?.status === 'INACTIVE'
              }"
            >
              {{ tenant()?.status }}
            </span>
            <span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-mono bg-muted text-muted-foreground">
              slug: {{ tenant()?.slug }}
            </span>
            <span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-primary/10 text-primary">
              {{ tenant()?.userCount || 0 }} users
            </span>
          </div>

          <div class="flex items-center space-x-2">
            <button
              *ngIf="tenant()?.status === 'ACTIVE'"
              (click)="onDisable()"
              [disabled]="isActionLoading()"
              class="px-3 py-1.5 border border-destructive/30 text-destructive hover:bg-destructive/10 text-xs font-semibold rounded-md transition-colors"
            >
              Disable Tenant
            </button>
            <button
              *ngIf="tenant()?.status === 'INACTIVE'"
              (click)="onEnable()"
              [disabled]="isActionLoading()"
              class="px-3 py-1.5 border border-green-600/30 text-green-600 hover:bg-green-500/10 text-xs font-semibold rounded-md transition-colors"
            >
              Enable Tenant
            </button>
            <button
              (click)="openDeleteModal()"
              class="px-3 py-1.5 bg-destructive text-destructive-foreground hover:bg-destructive/90 text-xs font-semibold rounded-md transition-colors shadow-sm"
            >
              Delete Tenant
            </button>
          </div>
        </div>
      </div>

      <!-- Feedback Alerts -->
      <div *ngIf="message()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
        {{ message() }}
      </div>
      <div *ngIf="error()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
        {{ error() }}
      </div>

      <!-- Tabs Navigation -->
      <div class="border-b flex space-x-6 text-sm">
        <button
          (click)="activeTab.set('settings')"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'settings' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Settings
        </button>
      </div>

      <!-- Settings Tab Content -->
      <div *ngIf="activeTab() === 'settings'" class="space-y-6 max-w-xl">
        <form [formGroup]="settingsForm" (ngSubmit)="onSaveSettings()" class="p-6 bg-card border rounded-lg space-y-4">
          <h2 class="text-base font-semibold text-foreground">General Settings</h2>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="tenantSettingsName">
              Tenant Name <span class="text-destructive">*</span>
            </label>
            <input
              id="tenantSettingsName"
              type="text"
              formControlName="name"
              class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            />
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1">Slug</label>
            <input
              type="text"
              [value]="tenant()?.slug"
              disabled
              class="w-full px-3 py-2 border rounded-md text-xs bg-muted text-muted-foreground font-mono cursor-not-allowed"
            />
            <p class="text-[11px] text-muted-foreground mt-1">Tenant slugs are immutable once provisioned.</p>
          </div>

          <div class="flex items-center space-x-2 pt-1">
            <input
              id="tenantSettingsSelfReg"
              type="checkbox"
              formControlName="selfRegistrationEnabled"
              class="h-4 w-4 rounded border-gray-300 text-primary focus:ring-primary"
            />
            <label for="tenantSettingsSelfReg" class="text-xs font-medium text-foreground cursor-pointer">
              Allow user self-registration
            </label>
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="tenantDefaultRole">
              Default Assigned Role
            </label>
            <select
              id="tenantDefaultRole"
              formControlName="defaultRoleId"
              class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            >
              <option [ngValue]="null">-- None (no role auto-assigned) --</option>
              <option *ngFor="let r of selectableRoles()" [value]="r.id">
                {{ r.name }} {{ r.description ? '— ' + r.description : '' }}
              </option>
            </select>
            <p class="text-[11px] text-muted-foreground mt-1">
              Newly registered users will be assigned this role automatically. TENANT_MANAGER cannot be default.
            </p>
          </div>

          <div class="pt-4 border-t flex justify-end">
            <button
              type="submit"
              [disabled]="settingsForm.invalid || isSavingSettings()"
              class="px-4 py-2 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm disabled:opacity-50"
            >
              {{ isSavingSettings() ? 'Saving...' : 'Save Changes' }}
            </button>
          </div>
        </form>
      </div>

      <!-- Delete Confirmation Modal with Slug Requirement -->
      <div
        *ngIf="showDeleteModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <div>
            <h2 class="text-base font-bold text-destructive">Delete Tenant</h2>
            <p class="text-xs text-muted-foreground mt-2">
              This action <strong class="text-foreground">cannot be undone</strong>. This will permanently delete the tenant
              <span class="font-semibold text-foreground">"{{ tenant()?.name }}"</span>, all its assigned roles, and all associated users and tokens.
            </p>

            <div *ngIf="tenant()?.status === 'ACTIVE'" class="mt-3 p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
              <strong>Cannot Delete:</strong> Active tenants cannot be deleted. Please disable the tenant first.
            </div>

            <div *ngIf="tenant()?.status === 'INACTIVE'" class="mt-3">
              <label class="block text-xs font-medium text-foreground mb-1">
                Type the tenant slug <span class="font-mono font-bold text-destructive">{{ tenant()?.slug }}</span> to confirm:
              </label>
              <input
                type="text"
                [(ngModel)]="confirmSlugInput"
                placeholder="Enter slug to confirm..."
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-destructive font-mono"
              />
            </div>
          </div>

          <div *ngIf="deleteError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ deleteError() }}
          </div>

          <div class="flex justify-end space-x-2 pt-2 border-t">
            <button
              (click)="closeDeleteModal()"
              class="px-3 py-1.5 border rounded-md text-xs font-semibold hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              (click)="onConfirmDelete()"
              [disabled]="tenant()?.status !== 'INACTIVE' || confirmSlugInput.trim() !== tenant()?.slug || isDeleting()"
              class="px-3.5 py-1.5 bg-destructive text-destructive-foreground text-xs font-semibold rounded-md hover:bg-destructive/90 transition-colors shadow-sm disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {{ isDeleting() ? 'Deleting...' : 'Permanently Delete' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  `
})
export class TenantDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private tenantService = inject(TenantManagementService);
  private appService = inject(AppManagementService);
  private fb = inject(FormBuilder);

  appId = signal<string>('');
  tenantId = signal<string>('');

  tenant = signal<TenantResponse | null>(null);
  app = signal<AppResponse | null>(null);
  roles = signal<RoleResponse[]>([]);

  activeTab = signal<'settings'>('settings');

  message = signal<string | null>(null);
  error = signal<string | null>(null);
  deleteError = signal<string | null>(null);

  isSavingSettings = signal<boolean>(false);
  isActionLoading = signal<boolean>(false);
  isDeleting = signal<boolean>(false);
  showDeleteModal = signal<boolean>(false);
  confirmSlugInput = '';

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    selfRegistrationEnabled: [true],
    defaultRoleId: [null as string | null]
  });

  get selectableRoles(): () => RoleResponse[] {
    return () => this.roles().filter(r => !r.builtIn && r.name !== 'TENANT_MANAGER');
  }

  ngOnInit(): void {
    const aid = this.route.snapshot.paramMap.get('appId') || '';
    const tid = this.route.snapshot.paramMap.get('tenantId') || '';
    this.appId.set(aid);
    this.tenantId.set(tid);

    if (aid && tid) {
      this.loadApp();
      this.loadTenant();
      this.loadRoles();
    }
  }

  loadApp(): void {
    this.appService.getApp(this.appId()).subscribe({
      next: (app) => this.app.set(app),
      error: (err) => console.error('Failed to load app', err)
    });
  }

  loadTenant(): void {
    this.tenantService.getTenant(this.appId(), this.tenantId()).subscribe({
      next: (t) => {
        this.tenant.set(t);
        this.settingsForm.patchValue({
          name: t.name,
          selfRegistrationEnabled: t.selfRegistrationEnabled,
          defaultRoleId: t.defaultRoleId || null
        });
      },
      error: (err) => {
        this.error.set(err?.error?.message || 'Failed to load tenant.');
      }
    });
  }

  loadRoles(): void {
    this.tenantService.listRoles(this.appId(), this.tenantId()).subscribe({
      next: (roles) => this.roles.set(roles),
      error: (err) => console.error('Failed to load tenant roles', err)
    });
  }

  onSaveSettings(): void {
    if (this.settingsForm.invalid) return;

    this.isSavingSettings.set(true);
    this.error.set(null);
    this.message.set(null);

    const val = this.settingsForm.value;
    const request = {
      name: val.name!.trim(),
      selfRegistrationEnabled: val.selfRegistrationEnabled ?? true,
      defaultRoleId: val.defaultRoleId || undefined
    };

    this.tenantService.updateTenant(this.appId(), this.tenantId(), request).subscribe({
      next: (updated) => {
        this.tenant.set(updated);
        this.isSavingSettings.set(false);
        this.message.set('Tenant settings updated successfully.');
      },
      error: (err) => {
        this.isSavingSettings.set(false);
        this.error.set(err?.error?.message || 'Failed to update tenant settings.');
      }
    });
  }

  onDisable(): void {
    this.isActionLoading.set(true);
    this.tenantService.disableTenant(this.appId(), this.tenantId()).subscribe({
      next: () => {
        this.isActionLoading.set(false);
        this.message.set('Tenant has been disabled.');
        this.loadTenant();
      },
      error: (err) => {
        this.isActionLoading.set(false);
        this.error.set(err?.error?.message || 'Failed to disable tenant.');
      }
    });
  }

  onEnable(): void {
    this.isActionLoading.set(true);
    this.tenantService.enableTenant(this.appId(), this.tenantId()).subscribe({
      next: () => {
        this.isActionLoading.set(false);
        this.message.set('Tenant has been enabled.');
        this.loadTenant();
      },
      error: (err) => {
        this.isActionLoading.set(false);
        this.error.set(err?.error?.message || 'Failed to enable tenant.');
      }
    });
  }

  openDeleteModal(): void {
    this.confirmSlugInput = '';
    this.deleteError.set(null);
    this.showDeleteModal.set(true);
  }

  closeDeleteModal(): void {
    this.showDeleteModal.set(false);
    this.deleteError.set(null);
    this.confirmSlugInput = '';
  }

  onConfirmDelete(): void {
    if (this.tenant()?.status !== 'INACTIVE' || this.confirmSlugInput.trim() !== this.tenant()?.slug) {
      return;
    }

    this.isDeleting.set(true);
    this.deleteError.set(null);

    this.tenantService.deleteTenant(this.appId(), this.tenantId()).subscribe({
      next: () => {
        this.isDeleting.set(false);
        this.closeDeleteModal();
        this.router.navigate(['/admin/apps', this.appId()]);
      },
      error: (err) => {
        this.isDeleting.set(false);
        this.deleteError.set(err?.error?.message || 'Failed to delete tenant.');
      }
    });
  }
}
