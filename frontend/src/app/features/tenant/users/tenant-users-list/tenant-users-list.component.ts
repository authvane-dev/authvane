import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { UserManagementService } from '../../../../core/api/api/user-management.service';
import { RoleManagementService } from '../../../../core/api/api/role-management.service';
import { MeService } from '../../../../core/api/api/me.service';
import { UserListItem } from '../../../../core/api/model/user-list-item';
import { UserDetailResponse } from '../../../../core/api/model/user-detail-response';
import { RoleResponse } from '../../../../core/api/model/role-response';
import { TenantInviteUserDialogComponent } from '../tenant-invite-user-dialog/tenant-invite-user-dialog.component';

@Component({
  selector: 'app-tenant-users-list',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, TenantInviteUserDialogComponent],
  templateUrl: './tenant-users-list.component.html',
  styleUrl: './tenant-users-list.component.css',
})
export class TenantUsersListComponent implements OnInit {
  private userManagementService = inject(UserManagementService);
  private roleManagementService = inject(RoleManagementService);
  private meService = inject(MeService);
  private route = inject(ActivatedRoute);
  private fb = inject(FormBuilder);

  @Input() appIdInput?: string;
  @Input() tenantIdInput?: string;

  resolvedAppId = signal<string>('');
  resolvedTenantId = signal<string>('');
  isAppManager = signal<boolean>(false);

  users = signal<UserListItem[]>([]);
  tenantRoles = signal<RoleResponse[]>([]);
  assignableRoles = signal<RoleResponse[]>([]);

  loading = signal<boolean>(true);
  actionLoading = signal<boolean>(false);
  successMessage = signal<string | null>(null);
  errorMessage = signal<string | null>(null);

  searchQuery = signal<string>('');
  currentPage = signal<number>(0);
  totalPages = signal<number>(0);
  totalElements = signal<number>(0);

  showInviteModal = signal<boolean>(false);
  selectedUser = signal<UserDetailResponse | null>(null);

  editForm: FormGroup = this.fb.group({
    firstName: [''],
    lastName: [''],
  });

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
        this.isAppManager.set(!meData.isTenantManager);

        this.loadRoles();
        this.loadUsers();
      },
      error: () => {
        const appId = this.appIdInput || this.route.snapshot.paramMap.get('appId') || '';
        const tenantId = this.tenantIdInput || this.route.snapshot.paramMap.get('tenantId') || '';
        this.resolvedAppId.set(appId);
        this.resolvedTenantId.set(tenantId);
        this.loadRoles();
        this.loadUsers();
      },
    });
  }

  loadRoles(): void {
    if (!this.resolvedAppId() || !this.resolvedTenantId()) return;

    this.roleManagementService.listRoles(this.resolvedAppId(), this.resolvedTenantId()).subscribe({
      next: (roles) => {
        this.tenantRoles.set(roles);
        this.assignableRoles.set(roles.filter((r) => r.name !== 'TENANT_MANAGER'));
      },
    });
  }

  loadUsers(): void {
    if (!this.resolvedAppId() || !this.resolvedTenantId()) return;

    this.loading.set(true);
    const pageable = {
      page: this.currentPage(),
      size: 20,
      sort: ['createdAt,desc'],
    };

    this.userManagementService
      .listUsers(
        this.resolvedAppId(),
        this.resolvedTenantId(),
        pageable as any,
        this.searchQuery() || undefined,
      )
      .subscribe({
        next: (page) => {
          this.users.set(page.content || []);
          this.totalPages.set(page.totalPages || 0);
          this.totalElements.set(page.totalElements || 0);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to load users.');
        },
      });
  }

  onSearchInput(event: Event): void {
    const val = (event.target as HTMLInputElement).value;
    this.searchQuery.set(val);
    this.currentPage.set(0);
    this.loadUsers();
  }

  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadUsers();
    }
  }

  getDisplayName(user: UserListItem): string {
    if (user.firstName || user.lastName) {
      return `${user.firstName || ''} ${user.lastName || ''}`.trim();
    }
    return 'Unnamed User';
  }

  onUserInvited(): void {
    this.showInviteModal.set(false);
    this.successMessage.set('User invitation sent successfully.');
    this.loadUsers();
  }

  openDetailModal(userId: string): void {
    this.actionLoading.set(true);
    this.userManagementService
      .getUser(this.resolvedAppId(), this.resolvedTenantId(), userId)
      .subscribe({
        next: (u) => {
          this.selectedUser.set(u);
          this.editForm.patchValue({
            firstName: u.firstName || '',
            lastName: u.lastName || '',
          });
          this.actionLoading.set(false);
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to load user details.');
        },
      });
  }

  closeDetailModal(): void {
    this.selectedUser.set(null);
  }

  isUserAssignedRole(roleId: string): boolean {
    const u = this.selectedUser();
    if (!u || !u.roles) return false;
    return u.roles.some((r) => r.id === roleId);
  }

  canModifyStatus(): boolean {
    const u = this.selectedUser();
    if (!u) return false;
    const isTM = u.roles?.some((r) => r.name === 'TENANT_MANAGER');
    if (isTM && !this.isAppManager()) {
      return false;
    }
    return true;
  }

  onSaveProfile(): void {
    const u = this.selectedUser();
    if (!u || this.editForm.invalid) return;

    this.actionLoading.set(true);
    this.userManagementService
      .updateUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!, {
        firstName: this.editForm.value.firstName?.trim() || undefined,
        lastName: this.editForm.value.lastName?.trim() || undefined,
      })
      .subscribe({
        next: (updated) => {
          this.selectedUser.set(updated);
          this.actionLoading.set(false);
          this.successMessage.set('Profile updated successfully.');
          this.loadUsers();
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to update user profile.');
        },
      });
  }

  onAssignRole(roleId: string): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService
      .assignRole(this.resolvedAppId(), this.resolvedTenantId(), u.id!, roleId)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to assign role.');
        },
      });
  }

  onRevokeRole(roleId: string): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService
      .revokeRole(this.resolvedAppId(), this.resolvedTenantId(), u.id!, roleId)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to revoke role.');
        },
      });
  }

  onResendInvitation(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService
      .resendInvitation(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.actionLoading.set(false);
          this.successMessage.set('Invitation resent successfully.');
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to resend invitation.');
        },
      });
  }

  onDisableUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService
      .disableUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
          this.successMessage.set('User disabled successfully.');
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to disable user.');
        },
      });
  }

  onEnableUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService
      .enableUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
          this.successMessage.set('User enabled successfully.');
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to enable user.');
        },
      });
  }

  onDeleteUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    if (!confirm(`Are you sure you want to permanently delete user ${u.email}?`)) {
      return;
    }

    this.actionLoading.set(true);
    this.userManagementService
      .deleteUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.closeDetailModal();
          this.loadUsers();
          this.successMessage.set('User deleted successfully.');
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to delete user.');
        },
      });
  }
}
