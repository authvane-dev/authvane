import { Component, effect, inject, signal } from '@angular/core';
import {
  LucideDynamicIcon,
  LucideLock as Lock,
  LucidePencil as Pencil,
  LucidePlus as Plus,
  LucidePower as Power,
  LucideRotateCw as RotateCw,
  LucideTrash as Trash,
} from '@lucide/angular';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import {
  ToastService,
  BadgeDirective,
  ButtonDirective,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  PaginationComponent,
  StatusBadgeComponent,
  CopyButtonComponent,
  RowAction,
  RowActionsComponent,
} from '../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../shared/layout';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../shared/components/state';
import { problemFieldErrors, problemMessage } from '../../../../../core/errors/problem-message';
import { isHandledGlobally } from '../../../../../core/interceptors/error.interceptor';
import { ClientResponse } from '../../../../../core/api/model/models';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { ClientFormDialogComponent } from './client-form-dialog.component';
import { ClientSecretDialogComponent } from './client-secret-dialog.component';

@Component({
  selector: 'app-platform-app-clients',
  standalone: true,
  imports: [
    ButtonDirective,
    BadgeDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    ConfirmDialogComponent,
    ClientFormDialogComponent,
    ClientSecretDialogComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    StatusBadgeComponent,
    CopyButtonComponent,
    RowActionsComponent,
    SectionHeaderComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-app-clients.component.html',
})
export class PlatformAppClientsComponent {
  readonly store = inject(AppDetailStore);
  private appService = inject(PlatformAppService);
  private toast = inject(ToastService);

  protected readonly Plus = Plus;
  protected readonly Lock = Lock;

  clients = signal<ClientResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  loading = signal<boolean>(false);
  errorMessage = signal<string | null>(null);

  formOpen = signal<boolean>(false);
  formMode = signal<'create' | 'edit'>('create');
  selectedClient = signal<ClientResponse | null>(null);
  formBusy = signal<boolean>(false);
  formError = signal<string | null>(null);
  formFieldErrors = signal<Record<string, string>>({});

  secretDialogOpen = signal<boolean>(false);
  secretClientName = signal<string>('');
  secretClientId = signal<string>('');
  secretValue = signal<string>('');

  confirmOpen = signal<boolean>(false);
  confirmTitle = signal<string>('');
  confirmDescription = signal<string>('');
  confirmVariant = signal<'default' | 'destructive'>('destructive');
  confirmAction: (() => void) | null = null;

  constructor() {
    effect(() => {
      const app = this.store.app();
      if (app?.id) {
        this.loadClients(app.id);
      }
    });
  }

  loadClients(appId?: string): void {
    const aid = appId || this.store.app()?.id;
    if (!aid) return;

    this.loading.set(true);
    this.errorMessage.set(null);
    this.appService.listClients(aid, { page: this.page(), size: this.pageSize }).subscribe({
      next: (res) => {
        this.clients.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err, "Couldn't load clients."));
        this.loading.set(false);
      },
    });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadClients();
  }

  protected clientActions(c: ClientResponse): RowAction[] {
    const actions: RowAction[] = [
      {
        id: 'edit',
        label: 'Edit',
        icon: Pencil,
      },
    ];

    if (c.clientType === 'CONFIDENTIAL') {
      actions.push({
        id: 'rotate',
        label: 'Rotate secret',
        icon: RotateCw,
      });
    }

    actions.push({
      id: 'toggle',
      label: c.status === 'ACTIVE' ? 'Disable' : 'Enable',
      icon: Power,
    });

    actions.push({
      id: 'delete',
      label: 'Delete',
      icon: Trash,
      danger: true,
      separatorBefore: true,
    });

    return actions;
  }

  protected onClientAction(c: ClientResponse, actionId: string): void {
    switch (actionId) {
      case 'edit':
        this.openEditDialog(c);
        break;
      case 'rotate':
        this.confirmRotateSecret(c);
        break;
      case 'toggle':
        this.confirmToggleStatus(c);
        break;
      case 'delete':
        this.confirmDeleteClient(c);
        break;
    }
  }

  openCreateDialog(): void {
    this.formMode.set('create');
    this.selectedClient.set(null);
    this.formError.set(null);
    this.formFieldErrors.set({});
    this.formOpen.set(true);
  }

  openEditDialog(client: ClientResponse): void {
    this.formMode.set('edit');
    this.selectedClient.set(client);
    this.formError.set(null);
    this.formFieldErrors.set({});
    this.formOpen.set(true);
  }

  onFormSubmit(payload: {
    name: string;
    clientType: 'CONFIDENTIAL' | 'PUBLIC';
    allowedOrigins: string[];
    allowedRedirectUris: string[];
  }): void {
    const appId = this.store.app()?.id;
    if (!appId) return;

    this.formBusy.set(true);
    this.formError.set(null);
    this.formFieldErrors.set({});

    if (this.formMode() === 'create') {
      this.appService
        .createClient(appId, {
          name: payload.name,
          clientType: payload.clientType as any,
          allowedOrigins: payload.clientType === 'PUBLIC' ? payload.allowedOrigins : [],
          allowedRedirectUris: payload.allowedRedirectUris,
        })
        .subscribe({
          next: (res) => {
            this.formBusy.set(false);
            this.formOpen.set(false);
            this.toast.show({ variant: 'success', description: 'Client created.' });
            this.loadClients(appId);
            if (res.clientSecret) {
              this.secretClientName.set(res.name || payload.name);
              this.secretClientId.set(res.clientId || '');
              this.secretValue.set(res.clientSecret);
              this.secretDialogOpen.set(true);
            }
          },
          error: (err) => {
            this.formBusy.set(false);
            this.formError.set(problemMessage(err));
            this.formFieldErrors.set(this.normalizeFieldErrors(problemFieldErrors(err)));
          },
        });
    } else {
      const client = this.selectedClient();
      if (!client?.id) return;
      this.appService
        .updateClient(appId, client.id, {
          name: payload.name,
          allowedOrigins: client.clientType === 'PUBLIC' ? payload.allowedOrigins : [],
          allowedRedirectUris: payload.allowedRedirectUris,
        })
        .subscribe({
          next: () => {
            this.formBusy.set(false);
            this.formOpen.set(false);
            this.toast.show({ variant: 'success', description: 'Client updated.' });
            this.loadClients(appId);
          },
          error: (err) => {
            this.formBusy.set(false);
            this.formError.set(problemMessage(err));
            this.formFieldErrors.set(this.normalizeFieldErrors(problemFieldErrors(err)));
          },
        });
    }
  }

  private normalizeFieldErrors(raw: Record<string, string>): Record<string, string> {
    const normalized: Record<string, string> = { ...raw };
    for (const [key, value] of Object.entries(raw)) {
      if (key.startsWith('allowedRedirectUris') && !normalized['allowedRedirectUris']) {
        normalized['allowedRedirectUris'] = value;
      }
    }
    return normalized;
  }

  confirmRotateSecret(client: ClientResponse): void {
    this.confirmTitle.set('Rotate client secret');
    this.confirmDescription.set(
      'The current secret stops working immediately. Services using it must be updated.',
    );
    this.confirmVariant.set('destructive');
    this.confirmAction = () => this.rotateSecret(client);
    this.confirmOpen.set(true);
  }

  private rotateSecret(client: ClientResponse): void {
    const appId = this.store.app()?.id;
    if (!appId || !client.id) return;

    this.appService.rotateClientSecret(appId, client.id).subscribe({
      next: (res) => {
        this.toast.show({ variant: 'success', description: 'Client secret rotated.' });
        if (res.clientSecret) {
          this.secretClientName.set(client.name || '');
          this.secretClientId.set(client.clientId || '');
          this.secretValue.set(res.clientSecret);
          this.secretDialogOpen.set(true);
        }
      },
      error: (err) => {
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }

  confirmToggleStatus(client: ClientResponse): void {
    const nextState = client.status !== 'ACTIVE';
    this.confirmTitle.set(nextState ? 'Enable client' : 'Disable client');
    this.confirmDescription.set(
      nextState
        ? `Are you sure you want to enable "${client.name}"?`
        : 'All sessions issued to this client will be revoked.',
    );
    this.confirmVariant.set(nextState ? 'default' : 'destructive');
    this.confirmAction = () => this.toggleStatus(client, nextState);
    this.confirmOpen.set(true);
  }

  private toggleStatus(client: ClientResponse, enable: boolean): void {
    const appId = this.store.app()?.id;
    if (!appId || !client.id) return;

    const op = enable
      ? this.appService.enableClient(appId, client.id)
      : this.appService.disableClient(appId, client.id);

    op.subscribe({
      next: () => {
        this.toast.show({
          variant: 'success',
          description: enable ? 'Client enabled.' : 'Client disabled.',
        });
        this.loadClients(appId);
      },
      error: (err) => {
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }

  confirmDeleteClient(client: ClientResponse): void {
    this.confirmTitle.set('Delete client');
    this.confirmDescription.set('This action cannot be undone.');
    this.confirmVariant.set('destructive');
    this.confirmAction = () => this.deleteClient(client);
    this.confirmOpen.set(true);
  }

  private deleteClient(client: ClientResponse): void {
    const appId = this.store.app()?.id;
    if (!appId || !client.id) return;

    this.appService.deleteClient(appId, client.id).subscribe({
      next: () => {
        this.toast.show({ variant: 'success', description: 'Client deleted.' });
        this.loadClients(appId);
      },
      error: (err) => {
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }

  onConfirm(): void {
    this.confirmOpen.set(false);
    if (this.confirmAction) {
      this.confirmAction();
      this.confirmAction = null;
    }
  }
}
