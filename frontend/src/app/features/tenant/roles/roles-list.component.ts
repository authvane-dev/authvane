import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { RoleManagementService } from '../../../core/api/api/role-management.service';
import { PermissionCatalogManagementService } from '../../../core/api/api/permission-catalog-management.service';
import { MeService } from '../../../core/api/api/me.service';
import { RoleResponse } from '../../../core/api/model/role-response';
import { PermissionResponse } from '../../../core/api/model/permission-response';
import { RoleDialogComponent } from './role-dialog.component';
import { PermissionPickerComponent } from '../../../shared/components/permission-picker/permission-picker.component';

@Component({
  selector: 'app-roles-list',
  standalone: true,
  imports: [CommonModule, RoleDialogComponent, PermissionPickerComponent],
  template: `
    <div class="space-y-6">
      <!-- Header & Action bar -->
      <div class="flex items-center justify-between">
        <div>
          <h2 class="text-sm font-semibold text-foreground">Tenant Roles</h2>
          <p class="text-xs text-muted-foreground mt-0.5">Define access roles and assign permissions from the application catalog.</p>
        </div>

        <button
          (click)="openCreateModal()"
          class="px-3 py-2 bg-primary text-primary-foreground hover:bg-primary/90 text-xs font-semibold rounded-md shadow-sm transition-colors flex items-center space-x-1"
        >
          <span>+</span>
          <span>Create Role</span>
        </button>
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
        Loading roles...
      </div>

      <!-- Empty State -->
      <div *ngIf="!loading() && roles().length === 0" class="py-12 text-center border rounded-lg bg-card">
        <div class="text-sm font-medium text-foreground">No roles configured</div>
        <p class="text-xs text-muted-foreground mt-1">Create your first role to start defining access privileges.</p>
      </div>

      <!-- Roles Table -->
      <div *ngIf="!loading() && roles().length > 0" class="border rounded-lg bg-card overflow-hidden">
        <table class="w-full text-left text-xs">
          <thead class="bg-muted/50 border-b text-muted-foreground uppercase text-[10px] tracking-wider">
            <tr>
              <th class="px-4 py-3 font-semibold">Role Name</th>
              <th class="px-4 py-3 font-semibold">Description</th>
              <th class="px-4 py-3 font-semibold text-center">Permissions</th>
              <th class="px-4 py-3 font-semibold text-center">Users</th>
              <th class="px-4 py-3 font-semibold text-right">Actions</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-border">
            <tr *ngFor="let role of roles()" class="hover:bg-muted/20 transition-colors">
              <td class="px-4 py-3">
                <div class="flex items-center space-x-2">
                  <span class="font-mono font-semibold text-foreground">{{ role.name }}</span>
                  <span
                    *ngIf="role.builtIn"
                    class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-medium bg-primary/10 text-primary border border-primary/20"
                  >
                    Built-in
                  </span>
                </div>
              </td>
              <td class="px-4 py-3 text-muted-foreground max-w-xs truncate">
                {{ role.description || '—' }}
              </td>
              <td class="px-4 py-3 text-center">
                <span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-muted text-foreground">
                  {{ role.permissionCount || 0 }}
                </span>
              </td>
              <td class="px-4 py-3 text-center">
                <span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-muted text-foreground">
                  {{ role.userCount || 0 }}
                </span>
              </td>
              <td class="px-4 py-3 text-right">
                <div class="flex items-center justify-end space-x-2">
                  <button
                    (click)="openPermissionsModal(role)"
                    class="text-xs text-primary hover:underline font-medium"
                  >
                    Permissions
                  </button>
                  <button
                    (click)="openEditModal(role)"
                    class="text-xs text-muted-foreground hover:text-foreground font-medium"
                  >
                    Edit
                  </button>
                  <button
                    *ngIf="!role.builtIn"
                    (click)="onDeleteRole(role)"
                    class="text-xs text-destructive hover:underline font-medium"
                  >
                    Delete
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- Create / Edit Dialog Modal -->
      <app-role-dialog
        *ngIf="showRoleModal()"
        [appId]="resolvedAppId()"
        [tenantId]="resolvedTenantId()"
        [role]="selectedRoleForEdit()"
        (saved)="onRoleSaved()"
        (cancelled)="showRoleModal.set(false)"
      ></app-role-dialog>

      <!-- Role Permissions Detail Modal -->
      <div *ngIf="managingRole()" class="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
        <div class="bg-card w-full max-w-2xl rounded-lg border shadow-lg overflow-hidden animate-in fade-in-50 duration-200">
          <div class="px-6 py-4 border-b flex items-center justify-between">
            <div>
              <div class="flex items-center space-x-2">
                <h2 class="text-base font-semibold text-foreground">Manage Permissions</h2>
                <span class="font-mono text-xs px-2 py-0.5 rounded bg-muted text-foreground font-medium">
                  {{ managingRole()?.name }}
                </span>
              </div>
              <p class="text-xs text-muted-foreground mt-0.5">Toggle catalog permissions to grant or revoke them from this role.</p>
            </div>
            <button (click)="closePermissionsModal()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
          </div>

          <div class="p-6 max-h-[75vh] overflow-y-auto space-y-4">
            <div *ngIf="permissionActionError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
              {{ permissionActionError() }}
            </div>

            <div *ngIf="catalogLoading()" class="py-8 text-center text-xs text-muted-foreground">
              Loading permissions catalog...
            </div>

            <app-permission-picker
              *ngIf="!catalogLoading()"
              [permissions]="catalogPermissions()"
              [selectedPermissionIds]="selectedPermissionIds()"
              (selectedPermissionIdsChange)="onPermissionSelectionChanged($event)"
            ></app-permission-picker>
          </div>

          <div class="px-6 py-3 border-t bg-muted/20 flex justify-end">
            <button
              (click)="closePermissionsModal()"
              class="px-4 py-2 bg-primary text-primary-foreground text-xs font-medium rounded-md hover:bg-primary/90 transition-colors"
            >
              Done
            </button>
          </div>
        </div>
      </div>
    </div>
  `
})
export class RolesListComponent implements OnInit {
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
        const appId = this.appIdInput || this.route.snapshot.paramMap.get('appId') || meData.appId || '';
        const tenantId = this.tenantIdInput || this.route.snapshot.paramMap.get('tenantId') || meData.tenantId || '';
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
      }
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
      }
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
    this.roleManagementService.getRole(this.resolvedAppId(), this.resolvedTenantId(), role.id!).subscribe({
      next: (detailedRole) => {
        const currentIds = Array.from(detailedRole.permissions || []).map(p => p.id!);
        this.selectedPermissionIds.set(currentIds);

        // Fetch application catalog permissions
        this.permissionService.listPermissions(this.resolvedAppId()).subscribe({
          next: (perms) => {
            // Only active permissions
            this.catalogPermissions.set(perms.filter(p => p.status === 'ACTIVE'));
            this.catalogLoading.set(false);
          },
          error: (err) => {
            this.catalogLoading.set(false);
            this.permissionActionError.set(err?.error?.detail || 'Failed to load permissions catalog.');
          }
        });
      },
      error: (err) => {
        this.catalogLoading.set(false);
        this.permissionActionError.set(err?.error?.detail || 'Failed to load role details.');
      }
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
    const added = newSelection.filter(id => !oldSelection.includes(id));
    for (const permId of added) {
      this.roleManagementService.assignPermission(this.resolvedAppId(), this.resolvedTenantId(), role.id!, permId).subscribe({
        next: () => {
          this.selectedPermissionIds.set(newSelection);
        },
        error: (err) => {
          this.permissionActionError.set(err?.error?.detail || 'Failed to assign permission.');
        }
      });
    }

    // Find removed permission
    const removed = oldSelection.filter(id => !newSelection.includes(id));
    for (const permId of removed) {
      this.roleManagementService.revokePermission(this.resolvedAppId(), this.resolvedTenantId(), role.id!, permId).subscribe({
        next: () => {
          this.selectedPermissionIds.set(newSelection);
        },
        error: (err) => {
          this.permissionActionError.set(err?.error?.detail || 'Failed to revoke permission.');
        }
      });
    }
  }

  onDeleteRole(role: RoleResponse): void {
    if (!confirm(`Are you sure you want to delete role ${role.name}? This will revoke it from all assigned users.`)) {
      return;
    }

    this.roleManagementService.deleteRole(this.resolvedAppId(), this.resolvedTenantId(), role.id!).subscribe({
      next: () => {
        this.successMessage.set(`Role ${role.name} deleted successfully.`);
        this.loadRoles();
      },
      error: (err) => {
        this.errorMessage.set(err?.error?.detail || 'Failed to delete role.');
      }
    });
  }
}
