import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RoleTemplatesManagementService } from '../../../../../core/api/api/role-templates-management.service';
import { PermissionCatalogManagementService } from '../../../../../core/api/api/permission-catalog-management.service';
import { RoleTemplateResponse } from '../../../../../core/api/model/role-template-response';
import { PermissionResponse } from '../../../../../core/api/model/permission-response';
import { PermissionPickerComponent } from '../../../../../shared/components/permission-picker/permission-picker.component';

@Component({
  selector: 'app-platform-role-templates',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, PermissionPickerComponent],
  templateUrl: './platform-role-templates.component.html',
  styleUrl: './platform-role-templates.component.css',
})
export class PlatformRoleTemplatesComponent implements OnInit {
  appId = input<string>('');

  private roleTemplateService = inject(RoleTemplatesManagementService);
  private permissionService = inject(PermissionCatalogManagementService);
  private fb = inject(FormBuilder);

  templates = signal<RoleTemplateResponse[]>([]);
  permissions = signal<PermissionResponse[]>([]);
  loading = signal<boolean>(false);
  message = signal<string | null>(null);
  error = signal<string | null>(null);
  modalError = signal<string | null>(null);
  deleteError = signal<string | null>(null);

  showCreateModal = signal<boolean>(false);
  showEditModal = signal<boolean>(false);
  showDeleteModal = signal<boolean>(false);

  isSubmitting = signal<boolean>(false);
  isDeleting = signal<boolean>(false);

  selectedPermissionIds = signal<string[]>([]);
  editingTemplate = signal<RoleTemplateResponse | null>(null);
  templateToDelete = signal<RoleTemplateResponse | null>(null);

  templateForm = this.fb.group({
    name: [
      '',
      [
        Validators.required,
        (control: any) => {
          const val = control.value;
          if (val && typeof val === 'string' && val.trim().toUpperCase() === 'TENANT_MANAGER') {
            return { reservedName: true };
          }
          return null;
        },
      ],
    ],
    description: [''],
  });

  ngOnInit(): void {
    if (this.appId()) {
      this.loadTemplates();
      this.loadPermissions();
    }
  }

  loadTemplates(): void {
    this.loading.set(true);
    this.roleTemplateService.listRoleTemplates(this.appId()).subscribe({
      next: (data) => {
        this.templates.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message || 'Failed to load role templates.');
        this.loading.set(false);
      },
    });
  }

  loadPermissions(): void {
    this.permissionService.listPermissions(this.appId()).subscribe({
      next: (data) => {
        this.permissions.set(data);
      },
      error: (err) => {
        console.error('Failed to load catalog permissions', err);
      },
    });
  }

  openCreateModal(): void {
    this.templateForm.reset({ name: '', description: '' });
    this.selectedPermissionIds.set([]);
    this.modalError.set(null);
    this.showCreateModal.set(true);
  }

  closeCreateModal(): void {
    this.showCreateModal.set(false);
    this.modalError.set(null);
  }

  onCreateSubmit(): void {
    if (this.templateForm.invalid) return;

    this.isSubmitting.set(true);
    this.modalError.set(null);

    const formValue = this.templateForm.value;
    const request = {
      name: formValue.name!.trim(),
      description: formValue.description?.trim() || undefined,
      permissionIds: this.selectedPermissionIds(),
    };

    this.roleTemplateService.createRoleTemplate(this.appId(), request).subscribe({
      next: (created) => {
        this.isSubmitting.set(false);
        this.closeCreateModal();
        this.message.set(`Role template "${created.name}" created successfully.`);
        this.loadTemplates();
      },
      error: (err) => {
        this.isSubmitting.set(false);
        this.modalError.set(err?.error?.message || 'Failed to create role template.');
      },
    });
  }

  openEditModal(template: RoleTemplateResponse): void {
    this.editingTemplate.set(template);
    this.templateForm.reset({
      name: template.name,
      description: template.description || '',
    });
    this.selectedPermissionIds.set([...(template.permissionIds || [])]);
    this.modalError.set(null);
    this.showEditModal.set(true);
  }

  closeEditModal(): void {
    this.showEditModal.set(false);
    this.editingTemplate.set(null);
    this.modalError.set(null);
  }

  onEditSubmit(): void {
    const template = this.editingTemplate();
    if (!template || this.templateForm.invalid) return;

    this.isSubmitting.set(true);
    this.modalError.set(null);

    const formValue = this.templateForm.value;
    const updateRequest = {
      name: formValue.name!.trim(),
      description: formValue.description?.trim() || undefined,
    };

    // First update role template name/description
    this.roleTemplateService
      .updateRoleTemplate(this.appId(), template.id!, updateRequest)
      .subscribe({
        next: () => {
          // Then update permissions via PUT
          this.roleTemplateService
            .setPermissions(this.appId(), template.id!, {
              permissionIds: this.selectedPermissionIds(),
            })
            .subscribe({
              next: (updated) => {
                this.isSubmitting.set(false);
                this.closeEditModal();
                this.message.set(`Role template "${updated.name}" updated successfully.`);
                this.loadTemplates();
              },
              error: (err) => {
                this.isSubmitting.set(false);
                this.modalError.set(
                  err?.error?.message || 'Failed to update template permissions.',
                );
              },
            });
        },
        error: (err) => {
          this.isSubmitting.set(false);
          this.modalError.set(err?.error?.message || 'Failed to update role template.');
        },
      });
  }

  openDeleteModal(template: RoleTemplateResponse): void {
    this.templateToDelete.set(template);
    this.deleteError.set(null);
    this.showDeleteModal.set(true);
  }

  closeDeleteModal(): void {
    this.showDeleteModal.set(false);
    this.templateToDelete.set(null);
    this.deleteError.set(null);
  }

  onConfirmDelete(): void {
    const template = this.templateToDelete();
    if (!template) return;

    this.isDeleting.set(true);
    this.deleteError.set(null);

    this.roleTemplateService.deleteRoleTemplate(this.appId(), template.id!).subscribe({
      next: () => {
        this.isDeleting.set(false);
        this.closeDeleteModal();
        this.message.set(`Role template "${template.name}" deleted successfully.`);
        this.loadTemplates();
      },
      error: (err) => {
        this.isDeleting.set(false);
        this.deleteError.set(err?.error?.message || 'Failed to delete role template.');
      },
    });
  }
}
