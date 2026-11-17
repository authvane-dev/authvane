import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TenantManagementService } from '../../../../../../core/api/api/tenant-management.service';
import { TenantManagerManagementService } from '../../../../../../core/api/api/tenant-manager-management.service';
import { RoleManagementService } from '../../../../../../core/api/api/role-management.service';
import { AppManagementService } from '../../../../../../core/api/api/app-management.service';
import { TenantResponse } from '../../../../../../core/api/model/tenant-response';
import { AppResponse } from '../../../../../../core/api/model/app-response';
import { RoleResponse } from '../../../../../../core/api/model/role-response';
import { TenantManagerResponse } from '../../../../../../core/api/model/tenant-manager-response';
import { TenantUsersListComponent } from '../../../../../tenant/users/tenant-users-list/tenant-users-list.component';
import { TenantRolesListComponent } from '../../../../../tenant/roles/tenant-roles-list/tenant-roles-list.component';

@Component({
  selector: 'app-platform-tenant-detail',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    FormsModule,
    RouterLink,
    TenantUsersListComponent,
    TenantRolesListComponent,
  ],
  templateUrl: './platform-tenant-detail.component.html',
  styleUrl: './platform-tenant-detail.component.css',
})
export class PlatformTenantDetailComponent implements OnInit {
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
    defaultRoleId: [null as string | null],
  });

  inviteForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    firstName: [''],
    lastName: [''],
  });

  get selectableRoles(): () => RoleResponse[] {
    return () => this.roles().filter((r) => !r.builtIn && r.name !== 'TENANT_MANAGER');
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
      error: (err) => console.error('Failed to load app', err),
    });
  }

  loadTenant(): void {
    this.tenantService.getTenant(this.appId(), this.tenantId()).subscribe({
      next: (t) => {
        this.tenant.set(t);
        this.settingsForm.patchValue({
          name: t.name,
          selfRegistrationEnabled: t.selfRegistrationEnabled,
          defaultRoleId: t.defaultRoleId || null,
        });
      },
      error: (err) => {
        this.error.set(err?.error?.message || 'Failed to load tenant.');
      },
    });
  }

  loadRoles(): void {
    this.roleManagementService.listRoles(this.appId(), this.tenantId()).subscribe({
      next: (roles: RoleResponse[]) => this.roles.set(roles),
      error: (err: any) => console.error('Failed to load tenant roles', err),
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
        this.error.set(
          err?.error?.detail || err?.error?.message || 'Failed to load tenant managers.',
        );
      },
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
      lastName: val.lastName?.trim() || undefined,
    };

    this.tenantManagerService
      .assignOrInviteTenantManager(this.appId(), this.tenantId(), request)
      .subscribe({
        next: () => {
          this.isSubmittingInvite.set(false);
          this.closeInviteModal();
          this.message.set(`Tenant Manager assigned successfully.`);
          this.loadTenantManagers();
        },
        error: (err) => {
          this.isSubmittingInvite.set(false);
          this.inviteError.set(
            err?.error?.detail || err?.error?.message || 'Failed to assign tenant manager.',
          );
        },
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

    this.tenantManagerService
      .revokeTenantManager(this.appId(), this.tenantId(), tm.userId!)
      .subscribe({
        next: () => {
          this.isRevoking.set(false);
          this.closeRevokeModal();
          this.message.set(
            `Tenant Manager privileges revoked for ${tm.email}. User account is preserved.`,
          );
          this.loadTenantManagers();
        },
        error: (err) => {
          this.isRevoking.set(false);
          this.revokeError.set(
            err?.error?.detail || err?.error?.message || 'Failed to revoke privileges.',
          );
        },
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
      defaultRoleId: val.defaultRoleId || undefined,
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
      },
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
      },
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
      },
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
    if (
      this.tenant()?.status !== 'INACTIVE' ||
      this.confirmSlugInput.trim() !== this.tenant()?.slug
    ) {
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
      },
    });
  }
}
