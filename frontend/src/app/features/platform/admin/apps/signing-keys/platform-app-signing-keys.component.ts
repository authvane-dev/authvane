import { Component, effect, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { LucideDynamicIcon, LucideRotateCw as RotateCw } from '@lucide/angular';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import {
  ToastService,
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
} from '../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../shared/layout';
import { problemMessage } from '../../../../../core/errors/problem-message';
import { isHandledGlobally } from '../../../../../core/interceptors/error.interceptor';
import { SigningKeyResponse } from '../../../../../core/api/model/models';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../shared/components/state';

@Component({
  selector: 'app-platform-app-signing-keys',
  standalone: true,
  imports: [
    DatePipe,
    ButtonDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    ConfirmDialogComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    StatusBadgeComponent,
    SectionHeaderComponent,
    LucideDynamicIcon,
    CopyButtonComponent,
  ],
  templateUrl: './platform-app-signing-keys.component.html',
})
export class PlatformAppSigningKeysComponent {
  readonly store = inject(AppDetailStore);
  private appService = inject(PlatformAppService);
  private toast = inject(ToastService);

  protected readonly RotateCw = RotateCw;

  keys = signal<SigningKeyResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  loading = signal<boolean>(false);
  errorMessage = signal<string | null>(null);
  rotating = signal<boolean>(false);

  confirmOpen = signal<boolean>(false);

  constructor() {
    effect(() => {
      const app = this.store.app();
      if (app?.id) {
        this.loadKeys(app.id);
      }
    });
  }

  loadKeys(appId?: string): void {
    const aid = appId || this.store.app()?.id;
    if (!aid) return;

    this.loading.set(true);
    this.errorMessage.set(null);
    this.appService.listSigningKeys(aid, { page: this.page(), size: this.pageSize }).subscribe({
      next: (res) => {
        this.keys.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err, "Couldn't load signing keys."));
        this.loading.set(false);
      },
    });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadKeys();
  }

  confirmRotate(): void {
    this.confirmOpen.set(true);
  }

  onRotateConfirmed(): void {
    const appId = this.store.app()?.id;
    if (!appId) return;

    this.confirmOpen.set(false);
    this.rotating.set(true);

    this.appService.rotateSigningKey(appId).subscribe({
      next: () => {
        this.rotating.set(false);
        this.toast.show({ variant: 'success', description: 'Signing key rotated.' });
        this.loadKeys(appId);
      },
      error: (err) => {
        this.rotating.set(false);
        if (!isHandledGlobally(err)) {
          this.toast.show({ variant: 'destructive', description: problemMessage(err) });
        }
      },
    });
  }
}
