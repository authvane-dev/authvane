import { Component, effect, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TenantDetailStore } from '../tenant-detail.store';
import { PlatformTenantService } from '../../../../../../services/platform';
import {
  ToastService,
  ButtonDirective,
  CardComponent,
  InputDirective,
  LabelDirective,
  DialogComponent,
  BadgeDirective,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  FormFieldComponent,
  statusBadgeVariant,
} from '../../../../../../shared/ui';
import { ConfirmDialogComponent } from '../../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { problemMessage } from '../../../../../../core/errors/problem-message';
import { TenantManagerResponse } from '../../../../../../core/api/model/models';

@Component({
  selector: 'app-platform-tenant-managers',
  standalone: true,
  imports: [
    DatePipe,
    ReactiveFormsModule,
    CardComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    DialogComponent,
    BadgeDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    FormFieldComponent,
    ConfirmDialogComponent,
  ],
  templateUrl: './platform-tenant-managers.component.html',
})
export class PlatformTenantManagersComponent {
  readonly store = inject(TenantDetailStore);
  protected readonly statusBadgeVariant = statusBadgeVariant;
  private tenantService = inject(PlatformTenantService);
  private toast = inject(ToastService);
  private fb = inject(FormBuilder);

  managers = signal<TenantManagerResponse[]>([]);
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

  loadManagers(appId: string, tenantId: string): void {
    this.loading.set(true);
    this.errorMessage.set(null);

    this.tenantService.listTenantManagers(appId, tenantId).subscribe({
      next: (data) => {
        this.managers.set(data || []);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err, 'Failed to load tenant managers.'));
        this.loading.set(false);
      },
    });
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
        this.toast.show({ variant: 'destructive', description: problemMessage(err) });
      },
    });
  }
}
