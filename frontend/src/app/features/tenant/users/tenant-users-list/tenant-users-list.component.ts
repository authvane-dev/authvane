import { Component, OnInit, inject, input, signal, computed } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule } from '@angular/forms';
import {
  LucideDynamicIcon,
  LucideSend as Send,
  LucideUserPlus as UserPlus,
  LucideX as X,
} from '@lucide/angular';
import { TenantUserService, TenantRoleService } from '../../../../services/tenant';
import { RoleResponse, UserDetailResponse, UserListItem } from '../../../../core/api/model/models';
import { TenantInviteUserDialogComponent } from '../tenant-invite-user-dialog/tenant-invite-user-dialog.component';
import { ConfirmDialogComponent } from '../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { problemMessage } from '../../../../core/errors/problem-message';
import {
  ButtonDirective,
  FormFieldComponent,
  InputDirective,
  LabelDirective,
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
  StatusBadgeComponent,
  AvatarComponent,
  AlertComponent,
  CheckboxDirective,
} from '../../../../shared/ui';
import {
  PageHeaderComponent,
  SectionHeaderComponent,
  DangerZoneComponent,
  DangerZoneItemComponent,
} from '../../../../shared/layout';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../shared/components/state';

@Component({
  selector: 'app-tenant-users-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    LucideDynamicIcon,
    TenantInviteUserDialogComponent,
    ConfirmDialogComponent,
    DialogComponent,
    ButtonDirective,
    FormFieldComponent,
    InputDirective,
    LabelDirective,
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
    StatusBadgeComponent,
    AvatarComponent,
    AlertComponent,
    DangerZoneComponent,
    DangerZoneItemComponent,
    CheckboxDirective,
  ],
  templateUrl: './tenant-users-list.component.html',
})
export class TenantUsersListComponent implements OnInit {
  private tenantUserService = inject(TenantUserService);
  private tenantRoleService = inject(TenantRoleService);
  private fb = inject(FormBuilder);
  private toast = inject(ToastService);
  protected readonly UserPlus = UserPlus;
  protected readonly Send = Send;
  protected readonly X = X;

  readonly appId = input<string | undefined>(undefined);
  readonly tenantId = input<string | undefined>(undefined);

  protected readonly isAppManagerContext = computed(() => !!this.appId() && !!this.tenantId());

  resolvedAppId = signal<string>('');
  resolvedTenantId = signal<string>('');
  isAppManager = signal<boolean>(false);

  users = signal<UserListItem[]>([]);
  tenantRoles = signal<RoleResponse[]>([]);
  assignableRoles = signal<RoleResponse[]>([]);

  loading = signal<boolean>(true);
  actionLoading = signal<boolean>(false);
  unlocking = signal<boolean>(false);
  resettingMfa = signal<boolean>(false);
  errorMessage = signal<string | null>(null);

  searchQuery = signal<string>('');
  currentPage = signal<number>(0);
  totalPages = signal<number>(0);
  totalElements = signal<number>(0);

  showInviteModal = signal<boolean>(false);
  selectedUser = signal<UserDetailResponse | null>(null);
  confirmDeleteOpen = signal<boolean>(false);

  editForm: FormGroup = this.fb.group({
    firstName: [''],
    lastName: [''],
  });

  ngOnInit(): void {
    this.resolveContext();
  }

  private resolveContext(): void {
    const routeAppId = this.appId();
    const routeTenantId = this.tenantId();
    if (routeAppId && routeTenantId) {
      this.resolvedAppId.set(routeAppId);
      this.resolvedTenantId.set(routeTenantId);
      this.isAppManager.set(true);
      this.loadRoles();
      this.loadUsers();
      return;
    }
    this.tenantUserService.getMe().subscribe({
      next: (me) => {
        this.resolvedAppId.set(me.appId ?? '');
        this.resolvedTenantId.set(me.tenantId ?? '');
        this.isAppManager.set(false);
        this.loadRoles();
        this.loadUsers();
      },
      error: (err) => this.errorMessage.set(problemMessage(err, 'Failed to load your profile.')),
    });
  }

  loadRoles(): void {
    if (!this.resolvedAppId() || !this.resolvedTenantId()) return;

    this.tenantRoleService.listAllRoles(this.resolvedAppId(), this.resolvedTenantId()).subscribe({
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

    this.tenantUserService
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
          this.errorMessage.set(problemMessage(err, 'Failed to load users.'));
        },
      });
  }

  onSearchInput(event: Event): void {
    const val = (event.target as HTMLInputElement).value;
    this.searchQuery.set(val);
    this.currentPage.set(0);
    this.loadUsers();
  }

  protected clearSearch(): void {
    this.searchQuery.set('');
    this.currentPage.set(0);
    this.loadUsers();
  }

  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadUsers();
    }
  }

  getDisplayName(user: {
    firstName?: string | null;
    lastName?: string | null;
    email?: string | null;
  }): string {
    if (user.firstName || user.lastName) {
      return `${user.firstName || ''} ${user.lastName || ''}`.trim();
    }
    return user.email || 'Unnamed User';
  }

  onUserInvited(): void {
    this.showInviteModal.set(false);
    this.toast.show({
      variant: 'success',
      description: 'User invitation sent successfully.',
    });
    this.loadUsers();
  }

  openDetailModal(userId: string): void {
    this.actionLoading.set(true);
    this.tenantUserService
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
          this.errorMessage.set(problemMessage(err, 'Failed to load user details.'));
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
    this.tenantUserService
      .updateUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!, {
        firstName: this.editForm.value.firstName?.trim() || undefined,
        lastName: this.editForm.value.lastName?.trim() || undefined,
      })
      .subscribe({
        next: (updated) => {
          this.selectedUser.set(updated);
          this.actionLoading.set(false);
          this.toast.show({
            variant: 'success',
            description: 'Profile updated successfully.',
          });
          this.loadUsers();
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to update user profile.'));
        },
      });
  }

  onAssignRole(roleId: string): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.tenantUserService
      .assignRole(this.resolvedAppId(), this.resolvedTenantId(), u.id!, roleId)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to assign role.'));
        },
      });
  }

  onRevokeRole(roleId: string): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.tenantUserService
      .revokeRole(this.resolvedAppId(), this.resolvedTenantId(), u.id!, roleId)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to revoke role.'));
        },
      });
  }

  onResendInvitation(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.tenantUserService
      .resendInvitation(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.actionLoading.set(false);
          this.toast.show({
            variant: 'success',
            description: 'Invitation resent successfully.',
          });
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to resend invitation.'));
        },
      });
  }

  onDisableUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.tenantUserService
      .disableUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
          this.toast.show({
            variant: 'success',
            description: 'User disabled successfully.',
          });
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to disable user.'));
        },
      });
  }

  getLockedTooltip(lockedUntil?: string | null): string {
    if (!lockedUntil) return '';
    return `Password sign-in is locked until ${new Date(lockedUntil).toLocaleString()}.`;
  }

  onUnlockUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.unlocking.set(true);
    this.actionLoading.set(true);
    this.tenantUserService
      .unlockUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.unlocking.set(false);
          this.openDetailModal(u.id!);
          this.loadUsers();
          this.toast.show({
            variant: 'success',
            description: 'Account unlocked.',
          });
        },
        error: (err) => {
          this.unlocking.set(false);
          this.actionLoading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to unlock account.'));
        },
      });
  }

  onResetUserMfa(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.resettingMfa.set(true);
    this.actionLoading.set(true);
    this.tenantUserService
      .resetUserMfa(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.resettingMfa.set(false);
          this.openDetailModal(u.id!);
          this.loadUsers();
          this.toast.show({
            variant: 'success',
            description: 'Two-step verification reset.',
          });
        },
        error: (err) => {
          this.resettingMfa.set(false);
          this.actionLoading.set(false);
          this.errorMessage.set(
            problemMessage(err, 'Failed to reset two-step verification.'),
          );
        },
      });
  }

  onEnableUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.tenantUserService
      .enableUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.openDetailModal(u.id!);
          this.loadUsers();
          this.toast.show({
            variant: 'success',
            description: 'User enabled successfully.',
          });
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to enable user.'));
        },
      });
  }

  onDeleteUser(): void {
    const u = this.selectedUser();
    if (!u) return;
    this.confirmDeleteOpen.set(true);
  }

  onConfirmDelete(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.tenantUserService
      .deleteUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!)
      .subscribe({
        next: () => {
          this.confirmDeleteOpen.set(false);
          this.closeDetailModal();
          this.loadUsers();
          this.toast.show({
            variant: 'success',
            description: 'User deleted successfully.',
          });
        },
        error: (err) => {
          this.actionLoading.set(false);
          this.confirmDeleteOpen.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to delete user.'));
        },
      });
  }
}
