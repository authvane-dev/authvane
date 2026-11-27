import { Component, effect, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import {
  LucideDynamicIcon,
  LucideTrash as Trash,
  LucideUserPlus as UserPlus,
  LucideUsers as Users,
} from '@lucide/angular';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui/toast/toast.service';
import { problemMessage } from '../../../../../core/errors/problem-message';
import {
  AlertComponent,
  AvatarComponent,
  BadgeDirective,
  ButtonDirective,
  DialogComponent,
  FormFieldComponent,
  InputDirective,
  LabelDirective,
  PaginationComponent,
  RowAction,
  RowActionsComponent,
  StatusBadgeComponent,
  TableBodyComponent,
  TableCellComponent,
  TableComponent,
  TableHeadComponent,
  TableHeaderComponent,
  TableRowComponent,
} from '../../../../../shared/ui';
import {
  EmptyStateComponent,
  ErrorStateComponent,
  LoadingStateComponent,
} from '../../../../../shared/components/state';
import {
  DangerZoneComponent,
  DangerZoneItemComponent,
  SectionHeaderComponent,
} from '../../../../../shared/layout';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { ManagerResponse } from '../../../../../core/api/model/models';

@Component({
  selector: 'app-platform-app-managers',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    ButtonDirective,
    BadgeDirective,
    DialogComponent,
    InputDirective,
    LabelDirective,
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
    AvatarComponent,
    StatusBadgeComponent,
    RowActionsComponent,
    SectionHeaderComponent,
    DangerZoneComponent,
    DangerZoneItemComponent,
    AlertComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-app-managers.component.html',
})
export class PlatformAppManagersComponent {
  protected readonly store = inject(AppDetailStore);
  private readonly appService = inject(PlatformAppService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  protected readonly UserPlus = UserPlus;

  managers = signal<ManagerResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  loading = signal(false);
  error = signal<string | null>(null);

  // Invite modal
  showInviteModal = signal(false);
  inviting = signal(false);
  inviteError = signal<string | null>(null);

  // Remove modal
  showRemoveModal = signal(false);
  removing = signal(false);
  removeError = signal<string | null>(null);
  targetManager = signal<ManagerResponse | null>(null);

  // Transfer ownership modal
  showTransferModal = signal(false);
  transferring = signal(false);
  transferError = signal<string | null>(null);

  // Leave app modal
  showLeaveModal = signal(false);
  leaving = signal(false);
  leaveError = signal<string | null>(null);

  inviteForm = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
  });

  constructor() {
    effect(() => {
      const id = this.store.appId();
      if (id) {
        this.loadManagers();
      }
    });
  }

  loadManagers(): void {
    const id = this.store.appId();
    if (!id) return;

    this.loading.set(true);
    this.error.set(null);
    this.appService.listManagers(id, { page: this.page(), size: this.pageSize }).subscribe({
      next: (res) => {
        this.managers.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(problemMessage(err, "Couldn't load managers."));
        this.loading.set(false);
      },
    });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadManagers();
  }

  protected managerActions(m: ManagerResponse): RowAction[] {
    const actions: RowAction[] = [];
    if (m.status === 'ACTIVE') {
      actions.push({
        id: 'transfer',
        label: 'Transfer ownership',
        icon: Users,
      });
    }
    actions.push({
      id: 'remove',
      label: 'Remove manager',
      icon: Trash,
      danger: true,
      separatorBefore: true,
    });
    return actions;
  }

  protected onManagerAction(m: ManagerResponse, actionId: string): void {
    if (actionId === 'transfer') {
      this.openTransferModal(m);
    } else if (actionId === 'remove') {
      this.openRemoveModal(m);
    }
  }

  openInviteModal(): void {
    this.inviteForm.reset();
    this.inviteError.set(null);
    this.showInviteModal.set(true);
  }

  onInviteSubmit(): void {
    if (this.inviteForm.invalid || !this.store.appId()) return;

    this.inviting.set(true);
    this.inviteError.set(null);

    const val = this.inviteForm.value;
    const req = {
      email: val.email!.trim().toLowerCase(),
      firstName: val.firstName!.trim(),
      lastName: val.lastName!.trim(),
    };

    this.appService.inviteManager(this.store.appId(), req).subscribe({
      next: () => {
        this.inviting.set(false);
        this.showInviteModal.set(false);
        this.toast.show({ variant: 'success', description: 'Invitation sent.' });
        this.loadManagers();
      },
      error: (err) => {
        this.inviting.set(false);
        this.inviteError.set(problemMessage(err, 'Failed to send invitation.'));
      },
    });
  }

  openRemoveModal(m: ManagerResponse): void {
    this.targetManager.set(m);
    this.removeError.set(null);
    this.showRemoveModal.set(true);
  }

  onConfirmRemove(): void {
    const target = this.targetManager();
    const appId = this.store.appId();
    if (!target?.appManagerId || !appId) return;

    this.removing.set(true);
    this.removeError.set(null);

    this.appService.removeManager(appId, target.appManagerId).subscribe({
      next: () => {
        this.removing.set(false);
        this.showRemoveModal.set(false);
        this.toast.show({ variant: 'success', description: 'Manager removed.' });
        this.loadManagers();
      },
      error: (err) => {
        this.removing.set(false);
        this.removeError.set(problemMessage(err, 'Failed to remove manager.'));
      },
    });
  }

  openTransferModal(m: ManagerResponse): void {
    this.targetManager.set(m);
    this.transferError.set(null);
    this.showTransferModal.set(true);
  }

  onConfirmTransfer(): void {
    const target = this.targetManager();
    const appId = this.store.appId();
    if (!target?.appManagerId || !appId) return;

    this.transferring.set(true);
    this.transferError.set(null);

    this.appService.transferOwnership(appId, target.appManagerId).subscribe({
      next: () => {
        this.transferring.set(false);
        this.showTransferModal.set(false);
        this.toast.show({ variant: 'success', description: 'Ownership transferred.' });
        this.store.reload();
        this.loadManagers();
      },
      error: (err) => {
        this.transferring.set(false);
        this.transferError.set(problemMessage(err, 'Failed to transfer ownership.'));
      },
    });
  }

  onConfirmLeave(): void {
    const appId = this.store.appId();
    const meId = this.store.me()?.id;
    if (!appId || !meId) return;

    this.leaving.set(true);
    this.leaveError.set(null);

    this.appService.removeManager(appId, meId).subscribe({
      next: () => {
        this.leaving.set(false);
        this.showLeaveModal.set(false);
        this.toast.show({ variant: 'success', description: 'You left the application.' });
        this.router.navigate(['/admin/apps']);
      },
      error: (err) => {
        this.leaving.set(false);
        this.leaveError.set(problemMessage(err, 'Failed to leave the application.'));
      },
    });
  }
}
