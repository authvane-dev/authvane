import { Component, EventEmitter, Input, OnInit, Output, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TenantRoleService } from '../../../../services/tenant';
import { RoleResponse } from '../../../../core/api/model/models';
import { problemMessage } from '../../../../core/errors/problem-message';
import {
  ButtonDirective,
  FormFieldComponent,
  FormErrorComponent,
  InputDirective,
  LabelDirective,
  DialogComponent,
} from '../../../../shared/ui';

@Component({
  selector: 'app-tenant-role-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    DialogComponent,
    ButtonDirective,
    FormFieldComponent,
    FormErrorComponent,
    InputDirective,
    LabelDirective,
  ],
  templateUrl: './tenant-role-dialog.component.html',
})
export class TenantRoleDialogComponent implements OnInit {
  private fb = inject(FormBuilder);
  private tenantRoleService = inject(TenantRoleService);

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
      this.tenantRoleService
        .updateRole(this.appId, this.tenantId, this.role.id!, updateReq)
        .subscribe({
          next: () => {
            this.loading.set(false);
            this.saved.emit();
          },
          error: (err) => {
            this.loading.set(false);
            this.errorMessage.set(problemMessage(err, 'Failed to update role.'));
          },
        });
    } else {
      const createReq = {
        name: rawName,
        description: description,
      };
      this.tenantRoleService.createRole(this.appId, this.tenantId, createReq).subscribe({
        next: () => {
          this.loading.set(false);
          this.saved.emit();
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(problemMessage(err, 'Failed to create role.'));
        },
      });
    }
  }

  onCancel(): void {
    this.cancelled.emit();
  }
}
