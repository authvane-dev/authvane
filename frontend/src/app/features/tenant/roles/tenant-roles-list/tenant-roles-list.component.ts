import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { RoleManagementService } from '../../../../core/api/api/role-management.service';
import { PermissionCatalogManagementService } from '../../../../core/api/api/permission-catalog-management.service';
import { MeService } from '../../../../core/api/api/me.service';
import { RoleResponse } from '../../../../core/api/model/role-response';
import { PermissionResponse } from '../../../../core/api/model/permission-response';
import { TenantRoleDialogComponent } from '../tenant-role-dialog/tenant-role-dialog.component';
import { PermissionPickerComponent } from '../../../../shared/components/permission-picker/permission-picker.component';

@Component({
  selector: 'app-tenant-roles-list',
  standalone: true,
  imports: [CommonModule, TenantRoleDialogComponent, PermissionPickerComponent],
  templateUrl: './tenant-roles-list.component.html',
  styleUrl: './tenant-roles-list.component.css',
})
export class TenantRolesListComponent implements OnInit {
  private roleManagementService = inject(RoleManagementService);
  private permissionService = inject(PermissionCatalogManagementService);
  private meService = inject(MeService);
  private route = inject(ActivatedRoute);

  @Input() appIdInput?: string;
  @Input() tenantIdInput?: string;

  resolvedAppId = signal<string>('');
  resolvedTenantId = signal<string>('');

  roles = signal<RoleResponse[]>([]);
  catalogPermissions = signal<PermissionResponse[]>([]);

  loading = signal<boolean>(true);
  catalogLoading = signal<boolean>(false);
  successMessage = signal<string | null>(null);
  errorMessage = signal<string | null>(null);
  permissionActionError = signal<string | null>(null);

  showRoleModal = signal<boolean>(false);
  selectedRoleForEdit = signal<RoleResponse | null>(null);

  managingRole = signal<RoleResponse | null>(null);
  selectedPermissionIds = signal<string[]>([]);

  ngOnInit(): void {
    this.meService.me().subscribe({
      next: (meData) => {
        const appId =
          this.appIdInput || this.route.snapshot.paramMap.get('appId') || meData.appId || '';
        const tenantId =
          this.tenantIdInput ||
          this.route.snapshot.paramMap.get('tenantId') ||
          meData.tenantId ||
          '';
        this.resolvedAppId.set(appId);
        this.resolvedTenantId.set(tenantId);

        this.loadRoles();
      },
      error: () => {
        const appId = this.appIdInput || this.route.snapshot.paramMap.get('appId') || '';
        const tenantId = this.tenantIdInput || this.route.snapshot.paramMap.get('tenantId') || '';
        this.resolvedAppId.set(appId);
        this.resolvedTenantId.set(tenantId);

        this.loadRoles();
      },
    });
  }

  loadRoles(): void {
    if (!this.resolvedAppId() || !this.resolvedTenantId()) return;

    this.loading.set(true);
    this.roleManagementService.listRoles(this.resolvedAppId(), this.resolvedTenantId()).subscribe({
      next: (data) => {
        this.roles.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to load roles.');
      },
    });
  }

  openCreateModal(): void {
    this.selectedRoleForEdit.set(null);
    this.showRoleModal.set(true);
  }

  openEditModal(role: RoleResponse): void {
    this.selectedRoleForEdit.set(role);
    this.showRoleModal.set(true);
  }

  onRoleSaved(): void {
    this.showRoleModal.set(false);
    this.successMessage.set('Role saved successfully.');
    this.loadRoles();
  }

  openPermissionsModal(role: RoleResponse): void {
    this.managingRole.set(role);
    this.permissionActionError.set(null);
    this.catalogLoading.set(true);

    // Fetch full role details to get current permissions
    this.roleManagementService
      .getRole(this.resolvedAppId(), this.resolvedTenantId(), role.id!)
      .subscribe({
        next: (detailedRole) => {
          const currentIds = Array.from(detailedRole.permissions || []).map((p) => p.id!);
          this.selectedPermissionIds.set(currentIds);

          // Fetch application catalog permissions
          this.permissionService.listPermissions(this.resolvedAppId()).subscribe({
            next: (perms) => {
              // Only active permissions
              this.catalogPermissions.set(perms.filter((p) => p.status === 'ACTIVE'));
              this.catalogLoading.set(false);
            },
            error: (err) => {
              this.catalogLoading.set(false);
              this.permissionActionError.set(
                err?.error?.detail || 'Failed to load permissions catalog.',
              );
            },
          });
        },
        error: (err) => {
          this.catalogLoading.set(false);
          this.permissionActionError.set(err?.error?.detail || 'Failed to load role details.');
        },
      });
  }

  closePermissionsModal(): void {
    this.managingRole.set(null);
    this.loadRoles();
  }

  onPermissionSelectionChanged(newSelection: string[]): void {
    const role = this.managingRole();
    if (!role) return;

    const oldSelection = this.selectedPermissionIds();

    // Find added permission
    const added = newSelection.filter((id) => !oldSelection.includes(id));
    for (const permId of added) {
      this.roleManagementService
        .assignPermission(this.resolvedAppId(), this.resolvedTenantId(), role.id!, permId)
        .subscribe({
          next: () => {
            this.selectedPermissionIds.set(newSelection);
          },
          error: (err) => {
            this.permissionActionError.set(err?.error?.detail || 'Failed to assign permission.');
          },
        });
    }

    // Find removed permission
    const removed = oldSelection.filter((id) => !newSelection.includes(id));
    for (const permId of removed) {
      this.roleManagementService
        .revokePermission(this.resolvedAppId(), this.resolvedTenantId(), role.id!, permId)
        .subscribe({
          next: () => {
            this.selectedPermissionIds.set(newSelection);
          },
          error: (err) => {
            this.permissionActionError.set(err?.error?.detail || 'Failed to revoke permission.');
          },
        });
    }
  }

  onDeleteRole(role: RoleResponse): void {
    if (
      !confirm(
        `Are you sure you want to delete role ${role.name}? This will revoke it from all assigned users.`,
      )
    ) {
      return;
    }

    this.roleManagementService
      .deleteRole(this.resolvedAppId(), this.resolvedTenantId(), role.id!)
      .subscribe({
        next: () => {
          this.successMessage.set(`Role ${role.name} deleted successfully.`);
          this.loadRoles();
        },
        error: (err) => {
          this.errorMessage.set(err?.error?.detail || 'Failed to delete role.');
        },
      });
  }
}
