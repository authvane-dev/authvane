import { Component, OnInit, inject, input, signal, computed } from '@angular/core';
import {
  LucideDynamicIcon,
  LucidePencil as Pencil,
  LucidePlus as Plus,
  LucideShieldCheck as ShieldCheck,
  LucideTrash as Trash,
} from '@lucide/angular';
import { TenantRoleService } from '../../../../services/tenant';
import { PermissionResponse, RoleResponse } from '../../../../core/api/model/models';
import { TenantRoleDialogComponent } from '../tenant-role-dialog/tenant-role-dialog.component';
import { PermissionPickerComponent } from '../../../../shared/components/permission-picker/permission-picker.component';
import { ConfirmDialogComponent } from '../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { problemMessage } from '../../../../core/errors/problem-message';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../shared/components/state';
import {
  ButtonDirective,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  BadgeDirective,
  DialogComponent,
  PaginationComponent,
  ToastService,
  RowActionsComponent,
  RowAction,
  AlertComponent,
} from '../../../../shared/ui';
import { PageHeaderComponent, SectionHeaderComponent } from '../../../../shared/layout';

@Component({
  selector: 'app-tenant-roles-list',
  standalone: true,
  imports: [
    LucideDynamicIcon,
    TenantRoleDialogComponent,
    PermissionPickerComponent,
    ConfirmDialogComponent,
    DialogComponent,
    ButtonDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    BadgeDirective,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    PageHeaderComponent,
    SectionHeaderComponent,
    RowActionsComponent,
    AlertComponent,
  ],
  templateUrl: './tenant-roles-list.component.html',
})
export class TenantRolesListComponent implements OnInit {
  private tenantRoleService = inject(TenantRoleService);
  private toast = inject(ToastService);
  protected readonly Plus = Plus;
  protected readonly ShieldCheck = ShieldCheck;
  protected readonly Pencil = Pencil;
  protected readonly Trash = Trash;

  readonly appId = input<string | undefined>(undefined);
  readonly tenantId = input<string | undefined>(undefined);

  protected readonly isAppManagerContext = computed(() => !!this.appId() && !!this.tenantId());

  resolvedAppId = signal<string>('');
  resolvedTenantId = signal<string>('');

  roles = signal<RoleResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  catalogPermissions = signal<PermissionResponse[]>([]);

  loading = signal<boolean>(true);
  catalogLoading = signal<boolean>(false);
  errorMessage = signal<string | null>(null);
  permissionActionError = signal<string | null>(null);

  showRoleModal = signal<boolean>(false);
  selectedRoleForEdit = signal<RoleResponse | null>(null);

  managingRole = signal<RoleResponse | null>(null);
  selectedPermissionIds = signal<string[]>([]);

  confirmDeleteOpen = signal<boolean>(false);
  roleToDelete = signal<RoleResponse | null>(null);

  roleActions(role: RoleResponse): RowAction[] {
    const actions: RowAction[] = [
      {
        id: 'permissions',
        label: 'Edit permissions',
        icon: this.ShieldCheck,
      },
      {
        id: 'edit',
        label: 'Edit',
        icon: this.Pencil,
      },
    ];

    if (!role.builtIn) {
      actions.push({
        id: 'delete',
        label: 'Delete',
        icon: this.Trash,
        danger: true,
        separatorBefore: true,
      });
    }

    return actions;
  }

  onRoleAction(actionId: string, role: RoleResponse): void {
    switch (actionId) {
      case 'permissions':
        this.openPermissionsModal(role);
        break;
      case 'edit':
        this.openEditModal(role);
        break;
      case 'delete':
        this.onDeleteRole(role);
        break;
    }
  }

  ngOnInit(): void {
    this.resolveContext();
  }

  private resolveContext(): void {
    const routeAppId = this.appId();
    const routeTenantId = this.tenantId();
    if (routeAppId && routeTenantId) {
      this.resolvedAppId.set(routeAppId);
      this.resolvedTenantId.set(routeTenantId);
      this.loadRoles();
      return;
    }
    this.tenantRoleService.getMe().subscribe({
      next: (me) => {
        this.resolvedAppId.set(me.appId ?? '');
        this.resolvedTenantId.set(me.tenantId ?? '');
        this.loadRoles();
      },
      error: (err) => this.errorMessage.set(problemMessage(err, 'Failed to load your profile.')),
    });
  }

  loadRoles(): void {
    if (!this.resolvedAppId() || !this.resolvedTenantId()) return;

    this.loading.set(true);
    this.tenantRoleService
      .listRoles(this.resolvedAppId(), this.resolvedTenantId(), {
        page: this.page(),
        size: this.pageSize,
      })
      .subscribe({
        next: (res) => {
          this.roles.set(res.content || []);
          this.totalElements.set(res.totalElements || 0);
          this.totalPages.set(res.totalPages || 0);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to load roles.'));
        },
      });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadRoles();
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
    this.toast.show({
      variant: 'success',
      description: 'Role saved successfully.',
    });
    this.loadRoles();
  }

  openPermissionsModal(role: RoleResponse): void {
    this.managingRole.set(role);
    this.permissionActionError.set(null);
    this.catalogLoading.set(true);

    // Fetch full role details to get current permissions
    this.tenantRoleService
      .getRole(this.resolvedAppId(), this.resolvedTenantId(), role.id!)
      .subscribe({
        next: (detailedRole) => {
          const currentIds = Array.from(detailedRole.permissions || []).map((p) => p.id!);
          this.selectedPermissionIds.set(currentIds);

          // Fetch application catalog permissions
          this.tenantRoleService.listAllAppPermissions(this.resolvedAppId()).subscribe({
            next: (perms) => {
              // Only active permissions
              this.catalogPermissions.set(perms.filter((p) => p.status === 'ACTIVE'));
              this.catalogLoading.set(false);
            },
            error: (err) => {
              this.catalogLoading.set(false);
              this.permissionActionError.set(
                problemMessage(err, 'Failed to load permissions catalog.'),
              );
            },
          });
        },
        error: (err) => {
          this.catalogLoading.set(false);
          this.permissionActionError.set(problemMessage(err, 'Failed to load role details.'));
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
      this.tenantRoleService
        .assignPermission(this.resolvedAppId(), this.resolvedTenantId(), role.id!, permId)
        .subscribe({
          next: () => {
            this.selectedPermissionIds.set(newSelection);
          },
          error: (err) => {
            this.permissionActionError.set(problemMessage(err, 'Failed to assign permission.'));
          },
        });
    }

    // Find removed permission
    const removed = oldSelection.filter((id) => !newSelection.includes(id));
    for (const permId of removed) {
      this.tenantRoleService
        .revokePermission(this.resolvedAppId(), this.resolvedTenantId(), role.id!, permId)
        .subscribe({
          next: () => {
            this.selectedPermissionIds.set(newSelection);
          },
          error: (err) => {
            this.permissionActionError.set(problemMessage(err, 'Failed to revoke permission.'));
          },
        });
    }
  }

  onDeleteRole(role: RoleResponse): void {
    this.roleToDelete.set(role);
    this.confirmDeleteOpen.set(true);
  }

  onConfirmDelete(): void {
    const role = this.roleToDelete();
    if (!role?.id) return;

    this.tenantRoleService
      .deleteRole(this.resolvedAppId(), this.resolvedTenantId(), role.id)
      .subscribe({
        next: () => {
          this.confirmDeleteOpen.set(false);
          this.roleToDelete.set(null);
          this.toast.show({
            variant: 'success',
            description: `Role ${role.name} deleted successfully.`,
          });
          this.loadRoles();
        },
        error: (err) => {
          this.confirmDeleteOpen.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to delete role.'));
        },
      });
  }
}
