import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RoleTemplatesManagementService } from '../../../../core/api/api/role-templates-management.service';
import { PermissionCatalogManagementService } from '../../../../core/api/api/permission-catalog-management.service';
import { RoleTemplateResponse } from '../../../../core/api/model/role-template-response';
import { PermissionResponse } from '../../../../core/api/model/permission-response';
import { PermissionPickerComponent } from '../../../../shared/components/permission-picker/permission-picker.component';

@Component({
  selector: 'app-role-templates',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, PermissionPickerComponent],
  template: `
    <div class="space-y-6">
      <div class="flex items-center justify-between">
        <div>
          <h2 class="text-base font-semibold text-foreground">Role Templates</h2>
          <p class="text-xs text-muted-foreground mt-0.5">
            Role templates define default roles and permissions that are automatically provisioned when new tenants are created.
          </p>
        </div>

        <button
          (click)="openCreateModal()"
          class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm"
        >
          + Create Role Template
        </button>
      </div>

      <!-- Feedback Messages -->
      <div *ngIf="message()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
        {{ message() }}
      </div>
      <div *ngIf="error()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
        {{ error() }}
      </div>

      <!-- Templates Table -->
      <div class="border rounded-lg bg-card overflow-hidden">
        <table class="w-full text-left border-collapse text-xs">
          <thead>
            <tr class="border-b bg-muted/50 font-semibold text-muted-foreground uppercase tracking-wider">
              <th class="py-3 px-4">Template Name</th>
              <th class="py-3 px-4">Description</th>
              <th class="py-3 px-4 text-center">Permissions</th>
              <th class="py-3 px-4 text-right">Actions</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-border">
            <tr *ngIf="templates().length === 0 && !loading()">
              <td colspan="4" class="py-8 text-center text-muted-foreground">
                No role templates defined yet. Click "Create Role Template" to add one.
              </td>
            </tr>
            <tr *ngFor="let t of templates()" class="hover:bg-muted/20">
              <td class="py-3.5 px-4 font-semibold text-foreground">
                {{ t.name }}
              </td>
              <td class="py-3.5 px-4 text-muted-foreground max-w-xs truncate">
                {{ t.description || '—' }}
              </td>
              <td class="py-3.5 px-4 text-center">
                <span class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium bg-primary/10 text-primary">
                  {{ t.permissionCount || 0 }} permissions
                </span>
              </td>
              <td class="py-3.5 px-4 text-right space-x-2">
                <button
                  (click)="openEditModal(t)"
                  class="text-xs text-primary hover:underline font-medium"
                >
                  Edit
                </button>
                <button
                  (click)="openDeleteModal(t)"
                  class="text-xs text-destructive hover:underline font-medium"
                >
                  Delete
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- Create Role Template Modal -->
      <div
        *ngIf="showCreateModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4 overflow-y-auto"
      >
        <div class="w-full max-w-2xl bg-card border rounded-lg shadow-lg p-6 space-y-4 max-h-[90vh] flex flex-col">
          <div class="flex items-center justify-between pb-2 border-b">
            <div>
              <h2 class="text-base font-bold text-foreground">Create Role Template</h2>
              <p class="text-xs text-muted-foreground">Specify the template name and initial permissions to assign.</p>
            </div>
            <button (click)="closeCreateModal()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
          </div>

          <div *ngIf="modalError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ modalError() }}
          </div>

          <form [formGroup]="templateForm" (ngSubmit)="onCreateSubmit()" class="space-y-4 overflow-y-auto pr-1 flex-1">
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="createRoleTemplateName">
                Template Name <span class="text-destructive">*</span>
              </label>
              <input
                id="createRoleTemplateName"
                type="text"
                formControlName="name"
                placeholder="e.g. Sales Agent, Viewer"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
              <p *ngIf="templateForm.get('name')?.hasError('reservedName')" class="text-[11px] text-destructive mt-1">
                "TENANT_MANAGER" is a reserved system role name and cannot be used.
              </p>
            </div>

            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="createRoleTemplateDesc">Description</label>
              <textarea
                id="createRoleTemplateDesc"
                rows="2"
                formControlName="description"
                placeholder="Brief description of the roles provisioned from this template..."
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              ></textarea>
            </div>

            <div>
              <div class="flex items-center justify-between mb-2">
                <label class="block text-xs font-medium text-foreground">
                  Select Permissions ({{ selectedPermissionIds().length }} selected)
                </label>
              </div>
              <app-permission-picker
                [permissions]="permissions()"
                [(selectedPermissionIds)]="selectedPermissionIds"
              />
            </div>

            <div class="flex justify-end space-x-2 pt-4 border-t">
              <button
                type="button"
                (click)="closeCreateModal()"
                class="px-3 py-1.5 border rounded-md text-xs font-semibold hover:bg-muted transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                [disabled]="templateForm.invalid || isSubmitting()"
                class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm disabled:opacity-50"
              >
                {{ isSubmitting() ? 'Creating...' : 'Create Template' }}
              </button>
            </div>
          </form>
        </div>
      </div>

      <!-- Edit Role Template Modal -->
      <div
        *ngIf="showEditModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4 overflow-y-auto"
      >
        <div class="w-full max-w-2xl bg-card border rounded-lg shadow-lg p-6 space-y-4 max-h-[90vh] flex flex-col">
          <div class="flex items-center justify-between pb-2 border-b">
            <div>
              <h2 class="text-base font-bold text-foreground">Edit Role Template</h2>
              <p class="text-xs text-muted-foreground">Modify template name, description, and assigned permissions.</p>
            </div>
            <button (click)="closeEditModal()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
          </div>

          <div *ngIf="modalError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ modalError() }}
          </div>

          <form [formGroup]="templateForm" (ngSubmit)="onEditSubmit()" class="space-y-4 overflow-y-auto pr-1 flex-1">
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="editRoleTemplateName">
                Template Name <span class="text-destructive">*</span>
              </label>
              <input
                id="editRoleTemplateName"
                type="text"
                formControlName="name"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
              <p *ngIf="templateForm.get('name')?.hasError('reservedName')" class="text-[11px] text-destructive mt-1">
                "TENANT_MANAGER" is a reserved system role name and cannot be used.
              </p>
            </div>

            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="editRoleTemplateDesc">Description</label>
              <textarea
                id="editRoleTemplateDesc"
                rows="2"
                formControlName="description"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              ></textarea>
            </div>

            <div>
              <div class="flex items-center justify-between mb-2">
                <label class="block text-xs font-medium text-foreground">
                  Assigned Permissions ({{ selectedPermissionIds().length }} selected)
                </label>
              </div>
              <app-permission-picker
                [permissions]="permissions()"
                [(selectedPermissionIds)]="selectedPermissionIds"
              />
            </div>

            <div class="flex justify-end space-x-2 pt-4 border-t">
              <button
                type="button"
                (click)="closeEditModal()"
                class="px-3 py-1.5 border rounded-md text-xs font-semibold hover:bg-muted transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                [disabled]="templateForm.invalid || isSubmitting()"
                class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm disabled:opacity-50"
              >
                {{ isSubmitting() ? 'Saving...' : 'Save Changes' }}
              </button>
            </div>
          </form>
        </div>
      </div>

      <!-- Delete Confirmation Modal -->
      <div
        *ngIf="showDeleteModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <div>
            <h2 class="text-base font-bold text-foreground">Delete Role Template</h2>
            <p class="text-xs text-muted-foreground mt-2">
              Are you sure you want to delete role template
              <span class="font-semibold text-foreground">"{{ templateToDelete()?.name }}"</span>?
            </p>
            <div class="mt-3 p-3 rounded-md bg-amber-500/10 border border-amber-500/20 text-xs text-amber-700 dark:text-amber-300">
              <strong>Notice:</strong> Existing tenants and their assigned roles will not be affected. Only future tenants will not receive this template.
            </div>
          </div>

          <div *ngIf="deleteError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ deleteError() }}
          </div>

          <div class="flex justify-end space-x-2 pt-2">
            <button
              (click)="closeDeleteModal()"
              class="px-3 py-1.5 border rounded-md text-xs font-semibold hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              (click)="onConfirmDelete()"
              [disabled]="isDeleting()"
              class="px-3.5 py-1.5 bg-destructive text-destructive-foreground text-xs font-semibold rounded-md hover:bg-destructive/90 transition-colors shadow-sm disabled:opacity-50"
            >
              {{ isDeleting() ? 'Deleting...' : 'Delete Template' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  `
})
export class RoleTemplatesComponent implements OnInit {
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
    name: ['', [Validators.required, (control: any) => {
      const val = control.value;
      if (val && typeof val === 'string' && val.trim().toUpperCase() === 'TENANT_MANAGER') {
        return { reservedName: true };
      }
      return null;
    }]],
    description: ['']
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
      }
    });
  }

  loadPermissions(): void {
    this.permissionService.listPermissions(this.appId()).subscribe({
      next: (data) => {
        this.permissions.set(data);
      },
      error: (err) => {
        console.error('Failed to load catalog permissions', err);
      }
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
      permissionIds: this.selectedPermissionIds()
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
      }
    });
  }

  openEditModal(template: RoleTemplateResponse): void {
    this.editingTemplate.set(template);
    this.templateForm.reset({
      name: template.name,
      description: template.description || ''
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
      description: formValue.description?.trim() || undefined
    };

    // First update role template name/description
    this.roleTemplateService.updateRoleTemplate(this.appId(), template.id!, updateRequest).subscribe({
      next: () => {
        // Then update permissions via PUT
        this.roleTemplateService.setPermissions(this.appId(), template.id!, {
          permissionIds: this.selectedPermissionIds()
        }).subscribe({
          next: (updated) => {
            this.isSubmitting.set(false);
            this.closeEditModal();
            this.message.set(`Role template "${updated.name}" updated successfully.`);
            this.loadTemplates();
          },
          error: (err) => {
            this.isSubmitting.set(false);
            this.modalError.set(err?.error?.message || 'Failed to update template permissions.');
          }
        });
      },
      error: (err) => {
        this.isSubmitting.set(false);
        this.modalError.set(err?.error?.message || 'Failed to update role template.');
      }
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
      }
    });
  }
}
