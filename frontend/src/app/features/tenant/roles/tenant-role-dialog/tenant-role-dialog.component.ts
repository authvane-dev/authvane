import { Component, EventEmitter, Input, OnInit, Output, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RoleManagementService } from '../../../../core/api/api/role-management.service';
import { RoleResponse } from '../../../../core/api/model/role-response';

@Component({
  selector: 'app-tenant-role-dialog',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './tenant-role-dialog.component.html',
  styleUrl: './tenant-role-dialog.component.css',
})
export class TenantRoleDialogComponent implements OnInit {
  private fb = inject(FormBuilder);
  private roleManagementService = inject(RoleManagementService);

  @Input({ required: true }) appId!: string;
  @Input({ required: true }) tenantId!: string;
  @Input() role?: RoleResponse | null;

  @Output() saved = new EventEmitter<void>();
  @Output() cancelled = new EventEmitter<void>();

  loading = signal(false);
  errorMessage = signal<string | null>(null);

  form: FormGroup = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(255)]],
  });

  ngOnInit(): void {
    if (this.role) {
      this.form.patchValue({
        name: this.role.name,
        description: this.role.description || '',
      });
      if (this.role.builtIn) {
        this.form.get('name')?.disable();
      }
    }
  }

  onSubmit(): void {
    if (this.form.invalid) {
      return;
    }

    const rawName = this.form.get('name')?.value?.trim();
    if (!this.role && rawName?.toUpperCase() === 'TENANT_MANAGER') {
      this.errorMessage.set('TENANT_MANAGER is a reserved role name.');
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const description = this.form.get('description')?.value?.trim() || undefined;

    if (this.role) {
      const updateReq = {
        name: this.role.builtIn ? undefined : rawName,
        description: description,
      };
      this.roleManagementService
        .updateRole(this.appId, this.tenantId, this.role.id!, updateReq)
        .subscribe({
          next: () => {
            this.loading.set(false);
            this.saved.emit();
          },
          error: (err) => {
            this.loading.set(false);
            this.errorMessage.set(err?.error?.detail || 'Failed to update role.');
          },
        });
    } else {
      const createReq = {
        name: rawName,
        description: description,
      };
      this.roleManagementService.createRole(this.appId, this.tenantId, createReq).subscribe({
        next: () => {
          this.loading.set(false);
          this.saved.emit();
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to create role.');
        },
      });
    }
  }

  onCancel(): void {
    this.cancelled.emit();
  }
}
