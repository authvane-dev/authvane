import { Component, EventEmitter, Input, OnInit, Output, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RoleManagementService } from '../../../core/api/api/role-management.service';
import { RoleResponse } from '../../../core/api/model/role-response';

@Component({
  selector: 'app-role-dialog',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  template: `
    <div class="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <div class="bg-card w-full max-w-md rounded-lg border shadow-lg overflow-hidden animate-in fade-in-50 duration-200">
        <div class="px-6 py-4 border-b flex items-center justify-between">
          <h2 class="text-base font-semibold text-foreground">
            {{ role ? 'Edit Role' : 'Create Role' }}
          </h2>
          <button (click)="onCancel()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
        </div>

        <form [formGroup]="form" (ngSubmit)="onSubmit()" class="p-6 space-y-4">
          <div *ngIf="errorMessage()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ errorMessage() }}
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="roleName">
              Role Name <span class="text-destructive">*</span>
            </label>
            <input
              id="roleName"
              type="text"
              formControlName="name"
              placeholder="e.g. EDITOR"
              class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary uppercase font-mono disabled:bg-muted disabled:text-muted-foreground disabled:cursor-not-allowed"
            />
            <p *ngIf="role?.builtIn" class="text-[11px] text-muted-foreground mt-1">
              Built-in role names cannot be renamed.
            </p>
            <div *ngIf="form.get('name')?.touched && form.get('name')?.invalid" class="text-[11px] text-destructive mt-1">
              Valid role name is required (max 100 characters).
            </div>
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="roleDesc">
              Description
            </label>
            <textarea
              id="roleDesc"
              formControlName="description"
              rows="3"
              placeholder="Brief description of the responsibilities and access level..."
              class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            ></textarea>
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
              {{ loading() ? 'Saving...' : (role ? 'Update Role' : 'Create Role') }}
            </button>
          </div>
        </form>
      </div>
    </div>
  `
})
export class RoleDialogComponent implements OnInit {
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
    description: ['', [Validators.maxLength(255)]]
  });

  ngOnInit(): void {
    if (this.role) {
      this.form.patchValue({
        name: this.role.name,
        description: this.role.description || ''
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
        description: description
      };
      this.roleManagementService.updateRole(this.appId, this.tenantId, this.role.id!, updateReq).subscribe({
        next: () => {
          this.loading.set(false);
          this.saved.emit();
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to update role.');
        }
      });
    } else {
      const createReq = {
        name: rawName,
        description: description
      };
      this.roleManagementService.createRole(this.appId, this.tenantId, createReq).subscribe({
        next: () => {
          this.loading.set(false);
          this.saved.emit();
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(err?.error?.detail || 'Failed to create role.');
        }
      });
    }
  }

  onCancel(): void {
    this.cancelled.emit();
  }
}
