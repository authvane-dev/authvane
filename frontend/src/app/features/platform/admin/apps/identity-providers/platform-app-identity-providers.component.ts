import { Component, effect, inject, signal } from '@angular/core';
import {
  LucideDynamicIcon,
  LucidePencil as Pencil,
  LucidePlus as Plus,
  LucidePower as Power,
  LucideTrash as Trash,
} from '@lucide/angular';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import {
  BadgeDirective,
  ButtonDirective,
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
  ToastService,
} from '../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../shared/layout';
import {
  EmptyStateComponent,
  ErrorStateComponent,
  LoadingStateComponent,
} from '../../../../../shared/components/state';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import { problemMessage } from '../../../../../core/errors/problem-message';
import { isHandledGlobally } from '../../../../../core/interceptors/error.interceptor';
import { IdentityProviderResponse } from '../../../../../core/api/model/models';
import {
  IdentityProviderFormDialogComponent,
  IdentityProviderFormSubmission,
} from './identity-provider-form-dialog.component';

@Component({
  selector: 'app-platform-app-identity-providers',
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
    IdentityProviderFormDialogComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    StatusBadgeComponent,
    RowActionsComponent,
    SectionHeaderComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-app-identity-providers.component.html',
})
export class PlatformAppIdentityProvidersComponent {
  readonly store = inject(AppDetailStore);
  private readonly appService = inject(PlatformAppService);
  private readonly toast = inject(ToastService);

  protected readonly Plus = Plus;

  readonly providers = signal<IdentityProviderResponse[]>([]);
  readonly totalElements = signal<number>(0);
  readonly totalPages = signal<number>(0);
  readonly page = signal<number>(0);
  readonly pageSize = 20;

  readonly loading = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);

  readonly formOpen = signal<boolean>(false);
  readonly formMode = signal<'create' | 'edit'>('create');
  readonly selectedProvider = signal<IdentityProviderResponse | null>(null);
  readonly formBusy = signal<boolean>(false);
  readonly formError = signal<string | null>(null);

  readonly confirmOpen = signal<boolean>(false);
  readonly confirmTitle = signal<string>('');
  readonly confirmDescription = signal<string>('');
  readonly confirmVariant = signal<'default' | 'destructive'>('destructive');
  confirmAction: (() => void) | null = null;

  constructor() {
    effect(() => {
      const app = this.store.app();
      if (app?.id) {
        this.loadProviders(app.id);
      }
    });
  }

  loadProviders(appId?: string): void {
    const aid = appId || this.store.app()?.id;
    if (!aid) return;

    this.loading.set(true);
    this.errorMessage.set(null);
    this.appService.listIdentityProviders(aid, { page: this.page(), size: this.pageSize }).subscribe({
      next: (res) => {
        this.providers.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err, "Couldn't load identity providers."));
        this.loading.set(false);
      },
    });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadProviders();
  }

  protected providerTypeLabel(p: IdentityProviderResponse): string {
    return p.providerType === 'GOOGLE' ? 'Google' : 'Custom OIDC';
  }

  protected providerActions(p: IdentityProviderResponse): RowAction[] {
    const hasLinkedUsers = (p.linkedUserCount ?? 0) > 0;
    return [
      {
        id: 'edit',
        label: 'Edit',
        icon: Pencil,
      },
      {
        id: 'toggle',
        label: p.enabled ? 'Disable' : 'Enable',
        icon: Power,
      },
      {
        id: 'delete',
        label: 'Delete',
        icon: Trash,
        danger: true,
        disabled: hasLinkedUsers,
        tooltip: hasLinkedUsers
          ? 'Cannot delete an identity provider while users are linked to it.'
          : undefined,
        separatorBefore: true,
      },
    ];
  }

  protected onProviderAction(p: IdentityProviderResponse, actionId: string): void {
    switch (actionId) {
      case 'edit':
        this.openEditDialog(p);
        break;
      case 'toggle':
        this.confirmToggleStatus(p);
        break;
      case 'delete':
        this.confirmDeleteProvider(p);
        break;
    }
  }

  openCreateDialog(): void {
    this.formMode.set('create');
    this.selectedProvider.set(null);
    this.formError.set(null);
    this.formOpen.set(true);
  }

  openEditDialog(provider: IdentityProviderResponse): void {
    this.formMode.set('edit');
    this.selectedProvider.set(provider);
    this.formError.set(null);
    this.formOpen.set(true);
  }

  onFormSubmit(submission: IdentityProviderFormSubmission): void {
    const appId = this.store.app()?.id;
    if (!appId) return;

    this.formBusy.set(true);
    this.formError.set(null);

    if (submission.mode === 'create') {
      this.appService.createIdentityProvider(appId, submission.request).subscribe({
        next: () => {
          this.formBusy.set(false);
          this.formOpen.set(false);
          this.toast.show({ variant: 'success', description: 'Identity provider added.' });
          this.loadProviders(appId);
        },
        error: (err) => {
          this.formBusy.set(false);
          this.formError.set(problemMessage(err));
        },
      });
    } else {
      const provider = this.selectedProvider();
      if (!provider?.id) return;
      this.appService.updateIdentityProvider(appId, provider.id, submission.request).subscribe({
        next: () => {
          this.formBusy.set(false);
          this.formOpen.set(false);
          this.toast.show({ variant: 'success', description: 'Identity provider updated.' });
          this.loadProviders(appId);
        },
        error: (err) => {
          this.formBusy.set(false);
          this.formError.set(problemMessage(err));
        },
      });
    }
  }

  confirmToggleStatus(provider: IdentityProviderResponse): void {
    const enable = !provider.enabled;
    this.confirmTitle.set(enable ? 'Enable identity provider' : 'Disable identity provider');
    this.confirmDescription.set(
      enable
        ? `Users will be able to sign in with "${provider.displayName}".`
        : `Users will no longer be able to start new sign-ins with "${provider.displayName}".`,
    );
    this.confirmVariant.set(enable ? 'default' : 'destructive');
    this.confirmAction = () => this.toggleStatus(provider, enable);
    this.confirmOpen.set(true);
  }

  private toggleStatus(provider: IdentityProviderResponse, enabled: boolean): void {
    const appId = this.store.app()?.id;
    if (!appId || !provider.id) return;

    this.appService.updateIdentityProvider(appId, provider.id, { enabled }).subscribe({
      next: () => {
        this.toast.show({
          variant: 'success',
          description: enabled ? 'Identity provider enabled.' : 'Identity provider disabled.',
        });
        this.loadProviders(appId);
      },
      error: (err) => {
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }

  confirmDeleteProvider(provider: IdentityProviderResponse): void {
    this.confirmTitle.set('Delete identity provider');
    this.confirmDescription.set(
      `Delete "${provider.displayName}" (${provider.alias})? This action cannot be undone.`,
    );
    this.confirmVariant.set('destructive');
    this.confirmAction = () => this.deleteProvider(provider);
    this.confirmOpen.set(true);
  }

  private deleteProvider(provider: IdentityProviderResponse): void {
    const appId = this.store.app()?.id;
    if (!appId || !provider.id) return;

    this.appService.deleteIdentityProvider(appId, provider.id).subscribe({
      next: () => {
        this.toast.show({ variant: 'success', description: 'Identity provider deleted.' });
        this.loadProviders(appId);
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
