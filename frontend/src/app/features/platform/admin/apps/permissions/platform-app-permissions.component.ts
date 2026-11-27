import { Component, computed, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  LucideDynamicIcon,
  LucideLock as Lock,
  LucidePencil as Pencil,
  LucidePlus as Plus,
  LucideSearch as Search,
  LucideTrash as Trash,
} from '@lucide/angular';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import {
  ToastService,
  BadgeDirective,
  ButtonDirective,
  InputDirective,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  PaginationComponent,
  StatusBadgeComponent,
  RowAction,
  RowActionsComponent,
  SelectComponent,
  SwitchComponent,
} from '../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../shared/layout';
import { problemMessage } from '../../../../../core/errors/problem-message';
import { isHandledGlobally } from '../../../../../core/interceptors/error.interceptor';
import { PermissionResponse } from '../../../../../core/api/model/models';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { PermissionFormDialogComponent } from './permission-form-dialog.component';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../shared/components/state';

export interface GroupedPermissionList {
  groupName: string;
  items: PermissionResponse[];
}

@Component({
  selector: 'app-platform-app-permissions',
  standalone: true,
  imports: [
    FormsModule,
    ButtonDirective,
    BadgeDirective,
    InputDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    ConfirmDialogComponent,
    PermissionFormDialogComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    StatusBadgeComponent,
    RowActionsComponent,
    SelectComponent,
    SwitchComponent,
    SectionHeaderComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-app-permissions.component.html',
})
export class PlatformAppPermissionsComponent {
  readonly store = inject(AppDetailStore);
  private appService = inject(PlatformAppService);
  private toast = inject(ToastService);

  protected readonly Plus = Plus;
  protected readonly Lock = Lock;
  protected readonly Search = Search;

  permissions = signal<PermissionResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  loading = signal<boolean>(false);
  errorMessage = signal<string | null>(null);

  searchQuery = signal<string>('');
  sourceFilter = signal<string>('ALL');
  hideDeprecated = signal<boolean>(false);

  filteredGroups = computed<GroupedPermissionList[]>(() => {
    let list = this.permissions();

    if (this.hideDeprecated()) {
      list = list.filter((p) => p.status !== 'DEPRECATED');
    }

    if (this.sourceFilter() !== 'ALL') {
      list = list.filter((p) => p.source === this.sourceFilter());
    }

    const q = this.searchQuery().trim().toLowerCase();
    if (q) {
      list = list.filter(
        (p) =>
          (p.name && p.name.toLowerCase().includes(q)) ||
          (p.groupName && p.groupName.toLowerCase().includes(q)) ||
          (p.description && p.description.toLowerCase().includes(q)),
      );
    }

    const map = new Map<string, PermissionResponse[]>();
    for (const p of list) {
      const g = p.groupName || 'Default';
      if (!map.has(g)) {
        map.set(g, []);
      }
      map.get(g)!.push(p);
    }

    return Array.from(map.entries())
      .map(([groupName, items]) => ({ groupName, items }))
      .sort((a, b) => a.groupName.localeCompare(b.groupName));
  });

  formOpen = signal<boolean>(false);
  formMode = signal<'create' | 'edit'>('create');
  selectedPermission = signal<PermissionResponse | null>(null);
  formBusy = signal<boolean>(false);
  formError = signal<string | null>(null);

  confirmOpen = signal<boolean>(false);
  targetPermission = signal<PermissionResponse | null>(null);

  constructor() {
    effect(() => {
      const app = this.store.app();
      if (app?.id) {
        this.loadPermissions(app.id);
      }
    });
  }

  loadPermissions(appId?: string): void {
    const aid = appId || this.store.app()?.id;
    if (!aid) return;

    this.loading.set(true);
    this.errorMessage.set(null);
    this.appService.listPermissions(aid, { page: this.page(), size: this.pageSize }).subscribe({
      next: (res) => {
        this.permissions.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err, "Couldn't load permissions."));
        this.loading.set(false);
      },
    });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadPermissions();
  }

  protected permissionActions(p: PermissionResponse): RowAction[] {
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

  protected onPermissionAction(p: PermissionResponse, actionId: string): void {
    if (actionId === 'edit') {
      this.openEditDialog(p);
    } else if (actionId === 'delete') {
      this.confirmDelete(p);
    }
  }

  openCreateDialog(): void {
    this.formMode.set('create');
    this.selectedPermission.set(null);
    this.formError.set(null);
    this.formOpen.set(true);
  }

  openEditDialog(permission: PermissionResponse): void {
    this.formMode.set('edit');
    this.selectedPermission.set(permission);
    this.formError.set(null);
    this.formOpen.set(true);
  }

  onFormSubmit(payload: { name: string; groupName: string; description?: string }): void {
    const appId = this.store.app()?.id;
    if (!appId) return;

    this.formBusy.set(true);
    this.formError.set(null);

    if (this.formMode() === 'create') {
      this.appService
        .createPermission(appId, {
          name: payload.name,
          groupName: payload.groupName,
          description: payload.description,
        })
        .subscribe({
          next: () => {
            this.formBusy.set(false);
            this.formOpen.set(false);
            this.toast.show({
              variant: 'success',
              description: 'Permission created successfully.',
            });
            this.loadPermissions(appId);
          },
          error: (err) => {
            this.formBusy.set(false);
            this.formError.set(problemMessage(err));
          },
        });
    } else {
      const p = this.selectedPermission();
      if (!p?.id) return;

      this.appService
        .updatePermission(appId, p.id, {
          groupName: payload.groupName,
          description: payload.description,
        })
        .subscribe({
          next: () => {
            this.formBusy.set(false);
            this.formOpen.set(false);
            this.toast.show({
              variant: 'success',
              description: 'Permission updated successfully.',
            });
            this.loadPermissions(appId);
          },
          error: (err) => {
            this.formBusy.set(false);
            this.formError.set(problemMessage(err));
          },
        });
    }
  }

  confirmDelete(permission: PermissionResponse): void {
    this.targetPermission.set(permission);
    this.confirmOpen.set(true);
  }

  onDeleteConfirmed(): void {
    const appId = this.store.app()?.id;
    const p = this.targetPermission();
    if (!appId || !p?.id) return;

    this.appService.deletePermission(appId, p.id).subscribe({
      next: () => {
        this.confirmOpen.set(false);
        this.toast.show({ variant: 'success', description: 'Permission deleted successfully.' });
        this.loadPermissions(appId);
      },
      error: (err) => {
        this.confirmOpen.set(false);
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }
}
