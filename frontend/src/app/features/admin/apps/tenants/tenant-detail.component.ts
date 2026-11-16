import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TenantManagementService } from '../../../../core/api/api/tenant-management.service';
import { TenantManagerManagementService } from '../../../../core/api/api/tenant-manager-management.service';
import { RoleManagementService } from '../../../../core/api/api/role-management.service';
import { AppManagementService } from '../../../../core/api/api/app-management.service';
import { TenantResponse } from '../../../../core/api/model/tenant-response';
import { AppResponse } from '../../../../core/api/model/app-response';
import { RoleResponse } from '../../../../core/api/model/role-response';
import { TenantManagerResponse } from '../../../../core/api/model/tenant-manager-response';
import { UsersListComponent } from '../../../tenant/users/users-list.component';
import { RolesListComponent } from '../../../tenant/roles/roles-list.component';

@Component({
  selector: 'app-tenant-detail',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, FormsModule, RouterLink, UsersListComponent, RolesListComponent],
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
        <button
          (click)="onSelectTenantManagersTab()"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'tenant-managers' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Tenant Managers
        </button>
        <button
          (click)="activeTab.set('users')"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'users' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Users
        </button>
        <button
          (click)="activeTab.set('roles')"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'roles' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Roles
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

      <!-- Tenant Managers Tab Content -->
      <div *ngIf="activeTab() === 'tenant-managers'" class="space-y-4">
        <div class="flex items-center justify-between">
          <div>
            <h2 class="text-base font-semibold text-foreground">Tenant Managers</h2>
            <p class="text-xs text-muted-foreground mt-0.5">
              Administrators with full management access to this isolated tenant.
            </p>
          </div>
          <button
            (click)="openInviteModal()"
            class="px-3 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm"
          >
            + Invite Tenant Manager
          </button>
        </div>

        <div class="border rounded-lg bg-card overflow-hidden">
          <div *ngIf="isLoadingManagers()" class="p-6 text-center text-xs text-muted-foreground">
            Loading tenant managers...
          </div>

          <div *ngIf="!isLoadingManagers() && tenantManagers().length === 0" class="p-8 text-center text-xs text-muted-foreground">
            No tenant managers assigned yet. Use the button above to invite one.
          </div>

          <table *ngIf="!isLoadingManagers() && tenantManagers().length > 0" class="w-full text-left text-xs">
            <thead class="bg-muted/50 border-b text-muted-foreground">
              <tr>
                <th class="py-2.5 px-4 font-medium">User</th>
                <th class="py-2.5 px-4 font-medium">Status</th>
                <th class="py-2.5 px-4 font-medium">Assigned</th>
                <th class="py-2.5 px-4 font-medium text-right">Actions</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-border">
              <tr *ngFor="let tm of tenantManagers()" class="hover:bg-muted/30 transition-colors">
                <td class="py-2.5 px-4">
                  <div class="font-medium text-foreground">{{ tm.email }}</div>
                  <div *ngIf="tm.firstName || tm.lastName" class="text-[11px] text-muted-foreground">
                    {{ tm.firstName }} {{ tm.lastName }}
                  </div>
                </td>
                <td class="py-2.5 px-4">
                  <span
                    class="inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium"
                    [ngClass]="{
                      'bg-green-500/10 text-green-700 dark:text-green-300': tm.status === 'ACTIVE',
                      'bg-blue-500/10 text-blue-700 dark:text-blue-300': tm.status === 'INVITED',
                      'bg-amber-500/10 text-amber-700 dark:text-amber-300': tm.status === 'PENDING_VERIFICATION',
                      'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': tm.status === 'DISABLED'
                    }"
                  >
                    {{ tm.status }}
                  </span>
                </td>
                <td class="py-2.5 px-4 text-muted-foreground">
                  {{ tm.assignedAt | date:'mediumDate' }}
                </td>
                <td class="py-2.5 px-4 text-right">
                  <button
                    (click)="openRevokeModal(tm)"
                    class="text-destructive hover:underline font-medium text-xs"
                  >
                    Revoke Privileges
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- Users Tab Content -->
      <div *ngIf="activeTab() === 'users'" class="pt-2">
        <app-users-list [appIdInput]="appId()" [tenantIdInput]="tenantId()"></app-users-list>
      </div>

      <!-- Roles Tab Content -->
      <div *ngIf="activeTab() === 'roles'" class="pt-2">
        <app-roles-list [appIdInput]="appId()" [tenantIdInput]="tenantId()"></app-roles-list>
      </div>

      <!-- Invite Modal -->
      <div
        *ngIf="showInviteModal()"
        class="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4"
      >
        <div class="bg-card border rounded-lg shadow-lg max-w-md w-full p-6 space-y-4">
          <div>
            <h3 class="text-base font-semibold text-foreground">Invite Tenant Manager</h3>
            <p class="text-xs text-muted-foreground mt-1">
              Invite a new user or grant Tenant Manager privileges to an existing user in this tenant.
            </p>
          </div>

          <div *ngIf="inviteError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ inviteError() }}
          </div>

          <form [formGroup]="inviteForm" (ngSubmit)="onConfirmInvite()" class="space-y-4">
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="tmEmail">Email <span class="text-destructive">*</span></label>
              <input
                id="tmEmail"
                type="email"
                formControlName="email"
                placeholder="manager@tenant.com"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
            </div>

            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-xs font-medium text-foreground mb-1" for="tmFirstName">First Name</label>
                <input
                  id="tmFirstName"
                  type="text"
                  formControlName="firstName"
                  placeholder="Jane"
                  class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
                />
              </div>
              <div>
                <label class="block text-xs font-medium text-foreground mb-1" for="tmLastName">Last Name</label>
                <input
                  id="tmLastName"
                  type="text"
                  formControlName="lastName"
                  placeholder="Doe"
                  class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
                />
              </div>
            </div>

            <div class="pt-4 border-t flex items-center justify-end space-x-2">
              <button
                type="button"
                (click)="closeInviteModal()"
                class="px-3 py-1.5 border rounded-md text-xs font-semibold hover:bg-muted transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                [disabled]="inviteForm.invalid || isSubmittingInvite()"
                class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm disabled:opacity-50"
              >
                {{ isSubmittingInvite() ? 'Assigning...' : 'Assign Privileges' }}
              </button>
            </div>
          </form>
        </div>
      </div>

      <!-- Revoke Privileges Confirmation Modal -->
      <div
        *ngIf="showRevokeModal()"
        class="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4"
      >
        <div class="bg-card border rounded-lg shadow-lg max-w-md w-full p-6 space-y-4">
          <div>
            <h3 class="text-base font-semibold text-foreground">Revoke Tenant Manager Privileges</h3>
            <p class="text-xs text-muted-foreground mt-2 leading-relaxed">
              Are you sure you want to revoke Tenant Manager privileges from
              <strong class="text-foreground">{{ managerToRevoke()?.email }}</strong>?
            </p>
            <div class="mt-3 p-3 rounded-md bg-amber-500/10 border border-amber-500/20 text-xs text-amber-800 dark:text-amber-300">
              This action immediately terminates their console access. <strong>The user will NOT be deleted</strong> and will remain as a regular user in the tenant.
            </div>
          </div>

          <div *ngIf="revokeError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ revokeError() }}
          </div>

          <div class="pt-4 border-t flex items-center justify-end space-x-2">
            <button
              (click)="closeRevokeModal()"
              class="px-3 py-1.5 border rounded-md text-xs font-semibold hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              (click)="onConfirmRevoke()"
              [disabled]="isRevoking()"
              class="px-3.5 py-1.5 bg-destructive text-destructive-foreground text-xs font-semibold rounded-md hover:bg-destructive/90 transition-colors shadow-sm disabled:opacity-50"
            >
              {{ isRevoking() ? 'Revoking...' : 'Revoke Privileges' }}
            </button>
          </div>
        </div>
      </div>

      <!-- Delete Confirmation Modal -->
      <div
        *ngIf="showDeleteModal()"
        class="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4"
      >
        <div class="bg-card border rounded-lg shadow-lg max-w-md w-full p-6 space-y-4">
          <div>
            <h3 class="text-base font-semibold text-foreground">Delete Tenant</h3>
            <p class="text-xs text-muted-foreground mt-1">
              This action cannot be undone. To delete this tenant, you must first disable it, and then type the tenant slug
              <strong class="text-foreground">{{ tenant()?.slug }}</strong> below.
            </p>
          </div>

          <div *ngIf="deleteError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ deleteError() }}
          </div>

          <div *ngIf="tenant()?.status !== 'INACTIVE'" class="p-3 rounded-md bg-amber-500/10 border border-amber-500/20 text-xs text-amber-800 dark:text-amber-300">
            Tenant is currently ACTIVE. You must disable the tenant before it can be deleted.
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1">
              Confirm Tenant Slug
            </label>
            <input
              type="text"
              [(ngModel)]="confirmSlugInput"
              placeholder="Type slug to confirm"
              [disabled]="tenant()?.status !== 'INACTIVE'"
              class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary disabled:opacity-50"
            />
          </div>

          <div class="pt-4 border-t flex items-center justify-end space-x-2">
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
  private tenantManagerService = inject(TenantManagerManagementService);
  private roleManagementService = inject(RoleManagementService);
  private appService = inject(AppManagementService);
  private fb = inject(FormBuilder);

  appId = signal<string>('');
  tenantId = signal<string>('');

  tenant = signal<TenantResponse | null>(null);
  app = signal<AppResponse | null>(null);
  roles = signal<RoleResponse[]>([]);
  tenantManagers = signal<TenantManagerResponse[]>([]);

  activeTab = signal<'settings' | 'tenant-managers' | 'users' | 'roles'>('settings');

  message = signal<string | null>(null);
  error = signal<string | null>(null);
  deleteError = signal<string | null>(null);
  inviteError = signal<string | null>(null);
  revokeError = signal<string | null>(null);

  isSavingSettings = signal<boolean>(false);
  isActionLoading = signal<boolean>(false);
  isDeleting = signal<boolean>(false);
  isLoadingManagers = signal<boolean>(false);
  isSubmittingInvite = signal<boolean>(false);
  isRevoking = signal<boolean>(false);

  showDeleteModal = signal<boolean>(false);
  showInviteModal = signal<boolean>(false);
  showRevokeModal = signal<boolean>(false);
  managerToRevoke = signal<TenantManagerResponse | null>(null);
  confirmSlugInput = '';

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    selfRegistrationEnabled: [true],
    defaultRoleId: [null as string | null]
  });

  inviteForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    firstName: [''],
    lastName: ['']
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
    this.roleManagementService.listRoles(this.appId(), this.tenantId()).subscribe({
      next: (roles: RoleResponse[]) => this.roles.set(roles),
      error: (err: any) => console.error('Failed to load tenant roles', err)
    });
  }

  onSelectTenantManagersTab(): void {
    this.activeTab.set('tenant-managers');
    this.loadTenantManagers();
  }

  loadTenantManagers(): void {
    this.isLoadingManagers.set(true);
    this.tenantManagerService.listTenantManagers(this.appId(), this.tenantId()).subscribe({
      next: (managers) => {
        this.tenantManagers.set(managers);
        this.isLoadingManagers.set(false);
      },
      error: (err) => {
        this.isLoadingManagers.set(false);
        this.error.set(err?.error?.detail || err?.error?.message || 'Failed to load tenant managers.');
      }
    });
  }

  openInviteModal(): void {
    this.inviteForm.reset();
    this.inviteError.set(null);
    this.showInviteModal.set(true);
  }

  closeInviteModal(): void {
    this.showInviteModal.set(false);
    this.inviteError.set(null);
  }

  onConfirmInvite(): void {
    if (this.inviteForm.invalid || this.isSubmittingInvite()) {
      return;
    }

    this.isSubmittingInvite.set(true);
    this.inviteError.set(null);

    const val = this.inviteForm.value;
    const request = {
      email: val.email!.trim().toLowerCase(),
      firstName: val.firstName?.trim() || undefined,
      lastName: val.lastName?.trim() || undefined
    };

    this.tenantManagerService.assignOrInviteTenantManager(this.appId(), this.tenantId(), request).subscribe({
      next: () => {
        this.isSubmittingInvite.set(false);
        this.closeInviteModal();
        this.message.set(`Tenant Manager assigned successfully.`);
        this.loadTenantManagers();
      },
      error: (err) => {
        this.isSubmittingInvite.set(false);
        this.inviteError.set(err?.error?.detail || err?.error?.message || 'Failed to assign tenant manager.');
      }
    });
  }

  openRevokeModal(manager: TenantManagerResponse): void {
    this.managerToRevoke.set(manager);
    this.revokeError.set(null);
    this.showRevokeModal.set(true);
  }

  closeRevokeModal(): void {
    this.showRevokeModal.set(false);
    this.managerToRevoke.set(null);
    this.revokeError.set(null);
  }

  onConfirmRevoke(): void {
    const tm = this.managerToRevoke();
    if (!tm || this.isRevoking()) {
      return;
    }

    this.isRevoking.set(true);
    this.revokeError.set(null);

    this.tenantManagerService.revokeTenantManager(this.appId(), this.tenantId(), tm.userId!).subscribe({
      next: () => {
        this.isRevoking.set(false);
        this.closeRevokeModal();
        this.message.set(`Tenant Manager privileges revoked for ${tm.email}. User account is preserved.`);
        this.loadTenantManagers();
      },
      error: (err) => {
        this.isRevoking.set(false);
        this.revokeError.set(err?.error?.detail || err?.error?.message || 'Failed to revoke privileges.');
      }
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
