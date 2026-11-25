import { Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TenantUserService } from '../../../../services/tenant';
import { RoleResponse } from '../../../../core/api/model/models';
import { problemMessage } from '../../../../core/errors/problem-message';
import {
  ButtonDirective,
  FormFieldComponent,
  InputDirective,
  LabelDirective,
  DialogComponent,
  CheckboxDirective,
  AlertComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-tenant-invite-user-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    ButtonDirective,
    FormFieldComponent,
    InputDirective,
    LabelDirective,
    DialogComponent,
    CheckboxDirective,
    AlertComponent,
  ],
  templateUrl: './tenant-invite-user-dialog.component.html',
})
export class TenantInviteUserDialogComponent implements OnInit, OnChanges {
  private fb = inject(FormBuilder);
  private tenantUserService = inject(TenantUserService);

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
    this.updateSelectableRoles();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['roles']) {
      this.updateSelectableRoles();
    }
  }

  private updateSelectableRoles(): void {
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

  onCancel(): void {
    this.cancelled.emit();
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
      roleIds:
        this.selectedRoleIds().length > 0
          ? (this.selectedRoleIds() as unknown as Set<string>)
          : undefined,
    };

    this.tenantUserService.inviteUser(this.appId, this.tenantId, req).subscribe({
      next: () => {
        this.loading.set(false);
        this.userInvited.emit();
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(problemMessage(err, 'Failed to invite user.'));
      },
    });
  }
}
