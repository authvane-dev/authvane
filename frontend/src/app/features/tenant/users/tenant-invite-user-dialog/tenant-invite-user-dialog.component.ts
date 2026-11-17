import { Component, EventEmitter, Input, OnInit, Output, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { UserManagementService } from '../../../../core/api/api/user-management.service';
import { RoleResponse } from '../../../../core/api/model/role-response';

@Component({
  selector: 'app-tenant-invite-user-dialog',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './tenant-invite-user-dialog.component.html',
  styleUrl: './tenant-invite-user-dialog.component.css',
})
export class TenantInviteUserDialogComponent implements OnInit {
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
    lastName: [''],
  });

  selectableRoles = signal<RoleResponse[]>([]);

  ngOnInit(): void {
    // Exclude TENANT_MANAGER role from user invitations
    const filtered = (this.roles || []).filter((r) => r.name !== 'TENANT_MANAGER');
    this.selectableRoles.set(filtered);
  }

  isRoleSelected(roleId: string): boolean {
    return this.selectedRoleIds().includes(roleId);
  }

  toggleRole(roleId: string): void {
    const current = this.selectedRoleIds();
    if (current.includes(roleId)) {
      this.selectedRoleIds.set(current.filter((id) => id !== roleId));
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
      roleIds: this.selectedRoleIds().length > 0 ? new Set(this.selectedRoleIds()) : undefined,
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
      },
    });
  }

  onCancel(): void {
    this.cancelled.emit();
  }
}
