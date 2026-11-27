import { Component, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  LucideDynamicIcon,
  LucidePencil as Pencil,
  LucidePlus as Plus,
  LucideTrash as Trash,
} from '@lucide/angular';
import { PlatformRoleTemplateService } from '../../../../../services/platform';
import { PermissionResponse, RoleTemplateResponse } from '../../../../../core/api/model/models';
import { PermissionPickerComponent } from '../../../../../shared/components/permission-picker/permission-picker.component';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { problemMessage } from '../../../../../core/errors/problem-message';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../shared/components/state';
import {
  ButtonDirective,
  InputDirective,
  LabelDirective,
  BadgeDirective,
  DialogComponent,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  FormFieldComponent,
  FormErrorComponent,
  PaginationComponent,
  ToastService,
  RowAction,
  RowActionsComponent,
} from '../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../shared/layout';

@Component({
  selector: 'app-platform-role-templates',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    PermissionPickerComponent,
    ConfirmDialogComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    BadgeDirective,
    DialogComponent,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    FormFieldComponent,
    FormErrorComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    RowActionsComponent,
    SectionHeaderComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-role-templates.component.html',
})
export class PlatformRoleTemplatesComponent {
  readonly appId = input.required<string>();

  private platformRoleTemplateService = inject(PlatformRoleTemplateService);
  private toastService = inject(ToastService);
  private fb = inject(FormBuilder);

  protected readonly Plus = Plus;

  templates = signal<RoleTemplateResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  permissions = signal<PermissionResponse[]>([]);
  loading = signal<boolean>(false);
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

  constructor() {
    effect(() => {
      const id = this.appId();
      if (id) {
        this.loadTemplates();
        this.loadPermissions();
      }
    });
  }

  loadTemplates(): void {
    this.loading.set(true);
    this.platformRoleTemplateService
      .listRoleTemplates(this.appId(), { page: this.page(), size: this.pageSize })
      .subscribe({
        next: (data) => {
          this.templates.set(data.content || []);
          this.totalElements.set(data.totalElements || 0);
          this.totalPages.set(data.totalPages || 0);
          this.loading.set(false);
        },
        error: (err) => {
          this.error.set(problemMessage(err, "Couldn't load role templates."));
          this.loading.set(false);
        },
      });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadTemplates();
  }

  loadPermissions(): void {
    this.platformRoleTemplateService.listAllPermissions(this.appId()).subscribe({
      next: (data) => {
        this.permissions.set(data);
      },
      error: (err) => {
        console.error('Failed to load catalog permissions', err);
      },
    });
  }

  protected templateActions(t: RoleTemplateResponse): RowAction[] {
    return [
      {
        id: 'edit',
        label: 'Edit',
        icon: Pencil,
      },
      {
        id: 'delete',
        label: 'Delete',
        icon: Trash,
        danger: true,
        separatorBefore: true,
      },
    ];
  }

  protected onTemplateAction(t: RoleTemplateResponse, actionId: string): void {
    if (actionId === 'edit') {
      this.openEditModal(t);
    } else if (actionId === 'delete') {
      this.openDeleteModal(t);
    }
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

    this.platformRoleTemplateService.createRoleTemplate(this.appId(), request).subscribe({
      next: (created) => {
        this.isSubmitting.set(false);
        this.closeCreateModal();
        this.toastService.show({
          variant: 'success',
          description: `Role template "${created.name}" created successfully.`,
        });
        this.loadTemplates();
      },
      error: (err) => {
        this.isSubmitting.set(false);
        this.modalError.set(problemMessage(err, 'Failed to create role template.'));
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

    this.platformRoleTemplateService
      .updateRoleTemplate(this.appId(), template.id!, updateRequest)
      .subscribe({
        next: () => {
          this.platformRoleTemplateService
            .setPermissions(this.appId(), template.id!, {
              permissionIds: this.selectedPermissionIds(),
            })
            .subscribe({
              next: (updated) => {
                this.isSubmitting.set(false);
                this.closeEditModal();
                this.toastService.show({
                  variant: 'success',
                  description: `Role template "${updated.name}" updated successfully.`,
                });
                this.loadTemplates();
              },
              error: (err) => {
                this.isSubmitting.set(false);
                this.modalError.set(problemMessage(err, 'Failed to update template permissions.'));
              },
            });
        },
        error: (err) => {
          this.isSubmitting.set(false);
          this.modalError.set(problemMessage(err, 'Failed to update role template.'));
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

    this.platformRoleTemplateService.deleteRoleTemplate(this.appId(), template.id!).subscribe({
      next: () => {
        this.isDeleting.set(false);
        this.closeDeleteModal();
        this.toastService.show({
          variant: 'success',
          description: `Role template "${template.name}" deleted successfully.`,
        });
        this.loadTemplates();
      },
      error: (err) => {
        this.isDeleting.set(false);
        this.deleteError.set(problemMessage(err, 'Failed to delete role template.'));
      },
    });
  }
}
