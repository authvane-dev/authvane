import { Component, effect, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  LucideDynamicIcon,
  LucideTrash as Trash,
  LucideUserPlus as UserPlus,
} from '@lucide/angular';
import { TenantDetailStore } from '../tenant-detail.store';
import { PlatformTenantService } from '../../../../../../services/platform';
import {
  ToastService,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  DialogComponent,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  FormFieldComponent,
  PaginationComponent,
  StatusBadgeComponent,
  AvatarComponent,
  RowActionsComponent,
  RowAction,
  AlertComponent,
} from '../../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../../shared/layout';
import { ConfirmDialogComponent } from '../../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { problemMessage } from '../../../../../../core/errors/problem-message';
import { isHandledGlobally } from '../../../../../../core/interceptors/error.interceptor';
import { TenantManagerResponse } from '../../../../../../core/api/model/models';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../../shared/components/state';

@Component({
  selector: 'app-platform-tenant-managers',
  standalone: true,
  imports: [
    DatePipe,
    ReactiveFormsModule,
    LucideDynamicIcon,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    DialogComponent,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    FormFieldComponent,
    ConfirmDialogComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    SectionHeaderComponent,
    StatusBadgeComponent,
    AvatarComponent,
    RowActionsComponent,
    AlertComponent,
  ],
  templateUrl: './platform-tenant-managers.component.html',
})
export class PlatformTenantManagersComponent {
  readonly store = inject(TenantDetailStore);
  protected readonly UserPlus = UserPlus;
  protected readonly Trash = Trash;
  private tenantService = inject(PlatformTenantService);
  private toast = inject(ToastService);
  private fb = inject(FormBuilder);

  managers = signal<TenantManagerResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  loading = signal<boolean>(false);
  errorMessage = signal<string | null>(null);

  inviteModalOpen = signal<boolean>(false);
  isSubmittingInvite = signal<boolean>(false);
  inviteError = signal<string | null>(null);

  confirmRevokeOpen = signal<boolean>(false);
  managerToRevoke = signal<TenantManagerResponse | null>(null);
  isRevoking = signal<boolean>(false);

  inviteForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    firstName: [''],
    lastName: [''],
  });

  constructor() {
    effect(() => {
      const appId = this.store.appId();
      const tenantId = this.store.tenantId();
      if (appId && tenantId) {
        this.loadManagers(appId, tenantId);
      }
    });
  }

  tenantManagerActions(manager: TenantManagerResponse): RowAction[] {
    return [
      {
        id: 'revoke',
        label: 'Revoke access',
        icon: this.Trash,
        danger: true,
      },
    ];
  }

  onTenantManagerAction(actionId: string, manager: TenantManagerResponse): void {
    if (actionId === 'revoke') {
      this.openRevokeModal(manager);
    }
  }

  getDisplayName(manager: TenantManagerResponse): string {
    const full = `${manager.firstName || ''} ${manager.lastName || ''}`.trim();
    return full || manager.email || '';
  }

  loadManagers(appId?: string, tenantId?: string): void {
    const aid = appId || this.store.appId();
    const tid = tenantId || this.store.tenantId();
    if (!aid || !tid) return;

    this.loading.set(true);
    this.errorMessage.set(null);

    this.tenantService
      .listTenantManagers(aid, tid, { page: this.page(), size: this.pageSize })
      .subscribe({
        next: (data) => {
          this.managers.set(data.content || []);
          this.totalElements.set(data.totalElements || 0);
          this.totalPages.set(data.totalPages || 0);
          this.loading.set(false);
        },
        error: (err) => {
          this.errorMessage.set(problemMessage(err, 'Failed to load tenant managers.'));
          this.loading.set(false);
        },
      });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadManagers();
  }

  openInviteModal(): void {
    this.inviteForm.reset();
    this.inviteError.set(null);
    this.inviteModalOpen.set(true);
  }

  onConfirmInvite(): void {
    if (this.inviteForm.invalid || this.isSubmittingInvite()) return;

    const appId = this.store.appId();
    const tenantId = this.store.tenantId();
    if (!appId || !tenantId) return;

    this.isSubmittingInvite.set(true);
    this.inviteError.set(null);

    const val = this.inviteForm.value;
    const request = {
      email: val.email!.trim().toLowerCase(),
      firstName: val.firstName?.trim() || undefined,
      lastName: val.lastName?.trim() || undefined,
    };

    this.tenantService.assignOrInviteTenantManager(appId, tenantId, request).subscribe({
      next: () => {
        this.isSubmittingInvite.set(false);
        this.inviteModalOpen.set(false);
        this.toast.show({ variant: 'success', description: 'Tenant Manager added.' });
        this.loadManagers(appId, tenantId);
      },
      error: (err) => {
        this.isSubmittingInvite.set(false);
        this.inviteError.set(problemMessage(err, 'Failed to assign tenant manager.'));
      },
    });
  }

  openRevokeModal(manager: TenantManagerResponse): void {
    this.managerToRevoke.set(manager);
    this.confirmRevokeOpen.set(true);
  }

  onConfirmRevoke(): void {
    const tm = this.managerToRevoke();
    const appId = this.store.appId();
    const tenantId = this.store.tenantId();
    if (!tm?.userId || !appId || !tenantId || this.isRevoking()) return;

    this.isRevoking.set(true);

    this.tenantService.revokeTenantManager(appId, tenantId, tm.userId).subscribe({
      next: () => {
        this.isRevoking.set(false);
        this.confirmRevokeOpen.set(false);
        this.managerToRevoke.set(null);
        this.toast.show({ variant: 'success', description: 'Tenant Manager role revoked.' });
        this.loadManagers(appId, tenantId);
      },
      error: (err) => {
        this.isRevoking.set(false);
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }
}
