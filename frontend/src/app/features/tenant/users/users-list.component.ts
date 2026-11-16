import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { UserManagementService } from '../../../core/api/api/user-management.service';
import { RoleManagementService } from '../../../core/api/api/role-management.service';
import { MeService } from '../../../core/api/api/me.service';
import { UserListItem } from '../../../core/api/model/user-list-item';
import { UserDetailResponse } from '../../../core/api/model/user-detail-response';
import { RoleResponse } from '../../../core/api/model/role-response';
import { InviteUserDialogComponent } from './invite-user-dialog.component';

@Component({
  selector: 'app-users-list',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, InviteUserDialogComponent],
  template: `
    <div class="space-y-6">
      <!-- Header & Action bar -->
      <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div class="flex-1 max-w-sm">
          <input
            type="text"
            [value]="searchQuery()"
            (input)="onSearchInput($event)"
            placeholder="Search by name or email..."
            class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
          />
        </div>

        <div class="flex items-center space-x-2">
          <button
            (click)="showInviteModal.set(true)"
            class="px-3 py-2 bg-primary text-primary-foreground hover:bg-primary/90 text-xs font-semibold rounded-md shadow-sm transition-colors flex items-center space-x-1"
          >
            <span>+</span>
            <span>Invite User</span>
          </button>
        </div>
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
        Loading users...
      </div>

      <!-- Empty State -->
      <div *ngIf="!loading() && users().length === 0" class="py-12 text-center border rounded-lg bg-card">
        <div class="text-sm font-medium text-foreground">No users found</div>
        <p class="text-xs text-muted-foreground mt-1">Get started by inviting a new user to this tenant.</p>
      </div>

      <!-- Users Table -->
      <div *ngIf="!loading() && users().length > 0" class="border rounded-lg bg-card overflow-hidden">
        <table class="w-full text-left text-xs">
          <thead class="bg-muted/50 border-b text-muted-foreground uppercase text-[10px] tracking-wider">
            <tr>
              <th class="px-4 py-3 font-semibold">User</th>
              <th class="px-4 py-3 font-semibold">Status</th>
              <th class="px-4 py-3 font-semibold">Roles</th>
              <th class="px-4 py-3 font-semibold">Created</th>
              <th class="px-4 py-3 font-semibold text-right">Actions</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-border">
            <tr *ngFor="let user of users()" class="hover:bg-muted/20 transition-colors">
              <td class="px-4 py-3">
                <div class="font-medium text-foreground">{{ getDisplayName(user) }}</div>
                <div class="text-muted-foreground text-[11px] font-mono">{{ user.email }}</div>
              </td>
              <td class="px-4 py-3">
                <span
                  class="inline-flex items-center px-2 py-0.5 rounded-full text-[10px] font-medium"
                  [ngClass]="{
                    'bg-green-500/10 text-green-700 dark:text-green-300': user.status === 'ACTIVE',
                    'bg-blue-500/10 text-blue-700 dark:text-blue-300': user.status === 'INVITED',
                    'bg-amber-500/10 text-amber-700 dark:text-amber-300': user.status === 'PENDING_VERIFICATION',
                    'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': user.status === 'DISABLED'
                  }"
                >
                  {{ user.status }}
                </span>
              </td>
              <td class="px-4 py-3">
                <div class="flex flex-wrap gap-1">
                  <span
                    *ngFor="let role of user.roles"
                    class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-mono font-medium"
                    [ngClass]="role.name === 'TENANT_MANAGER' ? 'bg-primary/10 text-primary border border-primary/20' : 'bg-muted text-muted-foreground'"
                  >
                    {{ role.name }}
                  </span>
                  <span *ngIf="!user.roles || user.roles.length === 0" class="text-muted-foreground/60 text-[11px] italic">
                    None
                  </span>
                </div>
              </td>
              <td class="px-4 py-3 text-muted-foreground">
                {{ user.createdAt | date:'mediumDate' }}
              </td>
              <td class="px-4 py-3 text-right">
                <button
                  (click)="openDetailModal(user.id!)"
                  class="text-xs text-primary hover:underline font-medium"
                >
                  Manage
                </button>
              </td>
            </tr>
          </tbody>
        </table>

        <!-- Pagination -->
        <div class="px-4 py-3 border-t bg-muted/20 flex items-center justify-between text-xs text-muted-foreground">
          <div>
            Showing {{ users().length }} of {{ totalElements() }} users
          </div>
          <div class="flex items-center space-x-2">
            <button
              (click)="goToPage(currentPage() - 1)"
              [disabled]="currentPage() === 0"
              class="px-2.5 py-1 border rounded bg-background hover:bg-muted disabled:opacity-40"
            >
              Previous
            </button>
            <span>Page {{ currentPage() + 1 }} of {{ totalPages() || 1 }}</span>
            <button
              (click)="goToPage(currentPage() + 1)"
              [disabled]="currentPage() >= totalPages() - 1"
              class="px-2.5 py-1 border rounded bg-background hover:bg-muted disabled:opacity-40"
            >
              Next
            </button>
          </div>
        </div>
      </div>

      <!-- Invite User Dialog Modal -->
      <app-invite-user-dialog
        *ngIf="showInviteModal()"
        [appId]="resolvedAppId()"
        [tenantId]="resolvedTenantId()"
        [roles]="tenantRoles()"
        (userInvited)="onUserInvited()"
        (cancelled)="showInviteModal.set(false)"
      ></app-invite-user-dialog>

      <!-- User Detail & Edit Modal -->
      <div *ngIf="selectedUser()" class="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
        <div class="bg-card w-full max-w-lg rounded-lg border shadow-lg overflow-hidden animate-in fade-in-50 duration-200">
          <div class="px-6 py-4 border-b flex items-center justify-between">
            <div>
              <h2 class="text-base font-semibold text-foreground">User Management</h2>
              <p class="text-xs text-muted-foreground font-mono">{{ selectedUser()?.email }}</p>
            </div>
            <button (click)="closeDetailModal()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
          </div>

          <div class="p-6 space-y-6 max-h-[80vh] overflow-y-auto">
            <!-- Edit Profile Form -->
            <form [formGroup]="editForm" (ngSubmit)="onSaveProfile()" class="space-y-3">
              <h3 class="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Profile Information</h3>
              <div class="grid grid-cols-2 gap-3">
                <div>
                  <label class="block text-xs font-medium text-foreground mb-1" for="editFirstName">First Name</label>
                  <input
                    id="editFirstName"
                    type="text"
                    formControlName="firstName"
                    class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
                  />
                </div>
                <div>
                  <label class="block text-xs font-medium text-foreground mb-1" for="editLastName">Last Name</label>
                  <input
                    id="editLastName"
                    type="text"
                    formControlName="lastName"
                    class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
                  />
                </div>
              </div>
              <div class="flex justify-end">
                <button
                  type="submit"
                  [disabled]="editForm.invalid || actionLoading()"
                  class="px-3 py-1.5 bg-primary text-primary-foreground text-xs font-medium rounded-md hover:bg-primary/90 transition-colors disabled:opacity-50"
                >
                  Save Profile
                </button>
              </div>
            </form>

            <hr class="border-border" />

            <!-- Role Assignments Section -->
            <div class="space-y-3">
              <h3 class="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Role Assignments</h3>
              <div class="space-y-1.5 max-h-48 overflow-y-auto border rounded-md p-2 bg-muted/20">
                <div
                  *ngFor="let role of assignableRoles()"
                  class="flex items-center justify-between p-1.5 rounded hover:bg-muted/40 transition-colors text-xs"
                >
                  <div>
                    <span class="font-medium text-foreground">{{ role.name }}</span>
                    <span *ngIf="role.description" class="text-muted-foreground text-[11px] block">{{ role.description }}</span>
                  </div>
                  <button
                    type="button"
                    *ngIf="!isUserAssignedRole(role.id!)"
                    (click)="onAssignRole(role.id!)"
                    [disabled]="actionLoading()"
                    class="px-2.5 py-1 border text-[11px] font-medium rounded hover:bg-background"
                  >
                    Assign
                  </button>
                  <button
                    type="button"
                    *ngIf="isUserAssignedRole(role.id!)"
                    (click)="onRevokeRole(role.id!)"
                    [disabled]="actionLoading()"
                    class="px-2.5 py-1 border border-destructive/30 text-destructive text-[11px] font-medium rounded hover:bg-destructive/10"
                  >
                    Revoke
                  </button>
                </div>
              </div>
            </div>

            <hr class="border-border" />

            <!-- Account Actions -->
            <div class="space-y-3">
              <h3 class="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Account Actions</h3>
              <div class="flex flex-wrap gap-2">
                <!-- Resend Invitation (for INVITED) -->
                <button
                  *ngIf="selectedUser()?.status === 'INVITED'"
                  (click)="onResendInvitation()"
                  [disabled]="actionLoading()"
                  class="px-3 py-1.5 border text-xs font-medium rounded-md hover:bg-muted"
                >
                  Resend Invitation Email
                </button>

                <!-- Disable User -->
                <button
                  *ngIf="canModifyStatus() && selectedUser()?.status !== 'DISABLED'"
                  (click)="onDisableUser()"
                  [disabled]="actionLoading()"
                  class="px-3 py-1.5 border border-destructive/30 text-destructive hover:bg-destructive/10 text-xs font-medium rounded-md"
                >
                  Disable Account
                </button>

                <!-- Enable User -->
                <button
                  *ngIf="selectedUser()?.status === 'DISABLED'"
                  (click)="onEnableUser()"
                  [disabled]="actionLoading()"
                  class="px-3 py-1.5 border border-green-600/30 text-green-600 hover:bg-green-500/10 text-xs font-medium rounded-md"
                >
                  Enable Account
                </button>

                <!-- Delete User -->
                <button
                  *ngIf="canModifyStatus()"
                  (click)="onDeleteUser()"
                  [disabled]="actionLoading()"
                  class="px-3 py-1.5 bg-destructive text-destructive-foreground hover:bg-destructive/90 text-xs font-medium rounded-md shadow-sm"
                >
                  Delete Account
                </button>
              </div>

              <p *ngIf="!canModifyStatus()" class="text-[11px] text-muted-foreground italic">
                Tenant Manager accounts can only be disabled or deleted by the Application Owner.
              </p>
            </div>
          </div>
        </div>
      </div>
    </div>
  `
})
export class UsersListComponent implements OnInit {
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
    lastName: ['']
  });

  ngOnInit(): void {
    this.meService.me().subscribe({
      next: (meData) => {
        const appId = this.appIdInput || this.route.snapshot.paramMap.get('appId') || meData.appId || '';
        const tenantId = this.tenantIdInput || this.route.snapshot.paramMap.get('tenantId') || meData.tenantId || '';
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
      }
    });
  }

  loadRoles(): void {
    if (!this.resolvedAppId() || !this.resolvedTenantId()) return;

    this.roleManagementService.listRoles(this.resolvedAppId(), this.resolvedTenantId()).subscribe({
      next: (roles) => {
        this.tenantRoles.set(roles);
        this.assignableRoles.set(roles.filter(r => r.name !== 'TENANT_MANAGER'));
      }
    });
  }

  loadUsers(): void {
    if (!this.resolvedAppId() || !this.resolvedTenantId()) return;

    this.loading.set(true);
    const pageable = {
      page: this.currentPage(),
      size: 20,
      sort: ['createdAt,desc']
    };

    this.userManagementService.listUsers(
      this.resolvedAppId(),
      this.resolvedTenantId(),
      pageable as any,
      this.searchQuery() || undefined
    ).subscribe({
      next: (page) => {
        this.users.set(page.content || []);
        this.totalPages.set(page.totalPages || 0);
        this.totalElements.set(page.totalElements || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to load users.');
      }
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
    this.userManagementService.getUser(this.resolvedAppId(), this.resolvedTenantId(), userId).subscribe({
      next: (u) => {
        this.selectedUser.set(u);
        this.editForm.patchValue({
          firstName: u.firstName || '',
          lastName: u.lastName || ''
        });
        this.actionLoading.set(false);
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to load user details.');
      }
    });
  }

  closeDetailModal(): void {
    this.selectedUser.set(null);
  }

  isUserAssignedRole(roleId: string): boolean {
    const u = this.selectedUser();
    if (!u || !u.roles) return false;
    return u.roles.some(r => r.id === roleId);
  }

  canModifyStatus(): boolean {
    const u = this.selectedUser();
    if (!u) return false;
    const isTM = u.roles?.some(r => r.name === 'TENANT_MANAGER');
    if (isTM && !this.isAppManager()) {
      return false;
    }
    return true;
  }

  onSaveProfile(): void {
    const u = this.selectedUser();
    if (!u || this.editForm.invalid) return;

    this.actionLoading.set(true);
    this.userManagementService.updateUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!, {
      firstName: this.editForm.value.firstName?.trim() || undefined,
      lastName: this.editForm.value.lastName?.trim() || undefined
    }).subscribe({
      next: (updated) => {
        this.selectedUser.set(updated);
        this.actionLoading.set(false);
        this.successMessage.set('Profile updated successfully.');
        this.loadUsers();
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to update user profile.');
      }
    });
  }

  onAssignRole(roleId: string): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService.assignRole(this.resolvedAppId(), this.resolvedTenantId(), u.id!, roleId).subscribe({
      next: () => {
        this.openDetailModal(u.id!);
        this.loadUsers();
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to assign role.');
      }
    });
  }

  onRevokeRole(roleId: string): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService.revokeRole(this.resolvedAppId(), this.resolvedTenantId(), u.id!, roleId).subscribe({
      next: () => {
        this.openDetailModal(u.id!);
        this.loadUsers();
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to revoke role.');
      }
    });
  }

  onResendInvitation(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService.resendInvitation(this.resolvedAppId(), this.resolvedTenantId(), u.id!).subscribe({
      next: () => {
        this.actionLoading.set(false);
        this.successMessage.set('Invitation resent successfully.');
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to resend invitation.');
      }
    });
  }

  onDisableUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService.disableUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!).subscribe({
      next: () => {
        this.openDetailModal(u.id!);
        this.loadUsers();
        this.successMessage.set('User disabled successfully.');
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to disable user.');
      }
    });
  }

  onEnableUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    this.actionLoading.set(true);
    this.userManagementService.enableUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!).subscribe({
      next: () => {
        this.openDetailModal(u.id!);
        this.loadUsers();
        this.successMessage.set('User enabled successfully.');
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to enable user.');
      }
    });
  }

  onDeleteUser(): void {
    const u = this.selectedUser();
    if (!u) return;

    if (!confirm(`Are you sure you want to permanently delete user ${u.email}?`)) {
      return;
    }

    this.actionLoading.set(true);
    this.userManagementService.deleteUser(this.resolvedAppId(), this.resolvedTenantId(), u.id!).subscribe({
      next: () => {
        this.closeDetailModal();
        this.loadUsers();
        this.successMessage.set('User deleted successfully.');
      },
      error: (err) => {
        this.actionLoading.set(false);
        this.errorMessage.set(err?.error?.detail || 'Failed to delete user.');
      }
    });
  }
}
