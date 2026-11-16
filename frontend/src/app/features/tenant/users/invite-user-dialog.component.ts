import { Component, EventEmitter, Input, OnInit, Output, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { UserManagementService } from '../../../core/api/api/user-management.service';
import { RoleResponse } from '../../../core/api/model/role-response';

@Component({
  selector: 'app-invite-user-dialog',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  template: `
    <div class="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <div class="bg-card w-full max-w-md rounded-lg border shadow-lg overflow-hidden animate-in fade-in-50 duration-200">
        <div class="px-6 py-4 border-b flex items-center justify-between">
          <h2 class="text-base font-semibold text-foreground">Invite User</h2>
          <button (click)="onCancel()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
        </div>

        <form [formGroup]="form" (ngSubmit)="onSubmit()" class="p-6 space-y-4">
          <div *ngIf="errorMessage()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ errorMessage() }}
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="inviteEmail">
              Email Address <span class="text-destructive">*</span>
            </label>
            <input
              id="inviteEmail"
              type="email"
              formControlName="email"
              placeholder="user@example.com"
              class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            />
            <div *ngIf="form.get('email')?.touched && form.get('email')?.invalid" class="text-[11px] text-destructive mt-1">
              Valid email is required.
            </div>
          </div>

          <div class="grid grid-cols-2 gap-3">
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="inviteFirstName">First Name</label>
              <input
                id="inviteFirstName"
                type="text"
                formControlName="firstName"
                placeholder="Jane"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
            </div>
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="inviteLastName">Last Name</label>
              <input
                id="inviteLastName"
                type="text"
                formControlName="lastName"
                placeholder="Doe"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
            </div>
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1">Assign Roles</label>
            <div *ngIf="selectableRoles().length === 0" class="text-xs text-muted-foreground italic">
              No roles available for assignment.
            </div>
            <div *ngIf="selectableRoles().length > 0" class="space-y-1.5 max-h-40 overflow-y-auto border rounded-md p-2 bg-muted/20">
              <label
                *ngFor="let role of selectableRoles()"
                class="flex items-center space-x-2 text-xs text-foreground cursor-pointer hover:bg-muted/40 p-1 rounded"
              >
                <input
                  type="checkbox"
                  [checked]="isRoleSelected(role.id!)"
                  (change)="toggleRole(role.id!)"
                  class="h-4 w-4 rounded border-gray-300 text-primary focus:ring-primary"
                />
                <span class="font-medium">{{ role.name }}</span>
                <span *ngIf="role.description" class="text-muted-foreground truncate text-[11px]">({{ role.description }})</span>
              </label>
            </div>
          </div>

          <div class="pt-2 flex justify-end space-x-2">
            <button
              type="button"
              (click)="onCancel()"
              [disabled]="loading()"
              class="px-4 py-2 border text-xs font-medium rounded-md hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="submit"
              [disabled]="form.invalid || loading()"
              class="px-4 py-2 bg-primary text-primary-foreground text-xs font-medium rounded-md hover:bg-primary/90 transition-colors disabled:opacity-50"
            >
              {{ loading() ? 'Sending Invitation...' : 'Send Invitation' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  `
})
export class InviteUserDialogComponent implements OnInit {
  private fb = inject(FormBuilder);
  private userManagementService = inject(UserManagementService);

  @Input({ required: true }) appId!: string;
  @Input({ required: true }) tenantId!: string;
  @Input() roles: RoleResponse[] = [];

  @Output() userInvited = new EventEmitter<void>();
  @Output() cancelled = new EventEmitter<void>();

  loading = signal(false);
  errorMessage = signal<string | null>(null);
  selectedRoleIds = signal<string[]>([]);

  form: FormGroup = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    firstName: [''],
    lastName: ['']
  });

  selectableRoles = signal<RoleResponse[]>([]);

  ngOnInit(): void {
    // Exclude TENANT_MANAGER role from user invitations
    const filtered = (this.roles || []).filter(r => r.name !== 'TENANT_MANAGER');
    this.selectableRoles.set(filtered);
  }

  isRoleSelected(roleId: string): boolean {
    return this.selectedRoleIds().includes(roleId);
  }

  toggleRole(roleId: string): void {
    const current = this.selectedRoleIds();
    if (current.includes(roleId)) {
      this.selectedRoleIds.set(current.filter(id => id !== roleId));
    } else {
      this.selectedRoleIds.set([...current, roleId]);
    }
  }

  onSubmit(): void {
    if (this.form.invalid) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const req = {
      email: this.form.value.email.trim(),
      firstName: this.form.value.firstName?.trim() || undefined,
      lastName: this.form.value.lastName?.trim() || undefined,
      roleIds: this.selectedRoleIds().length > 0 ? new Set(this.selectedRoleIds()) : undefined
    };

    this.userManagementService.inviteUser(this.appId, this.tenantId, req).subscribe({
      next: () => {
        this.loading.set(false);
        this.userInvited.emit();
      },
      error: (err) => {
        this.loading.set(false);
        if (err?.error?.code === 'email_already_registered') {
          this.errorMessage.set('This email address is already registered in the application.');
        } else {
          this.errorMessage.set(err?.error?.detail || 'Failed to invite user.');
        }
      }
    });
  }

  onCancel(): void {
    this.cancelled.emit();
  }
}
