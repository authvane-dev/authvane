import { Component, effect, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import {
  ToastService,
  BadgeDirective,
  ButtonDirective,
  CardComponent,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  statusBadgeVariant,
} from '../../../../../shared/ui';
import { problemMessage } from '../../../../../core/errors/problem-message';
import { SigningKeyResponse } from '../../../../../core/api/model/models';
import { ConfirmDialogComponent } from '../../../../../shared/components/confirm-dialog/confirm-dialog.component';

@Component({
  selector: 'app-platform-app-signing-keys',
  standalone: true,
  imports: [
    DatePipe,
    CardComponent,
    ButtonDirective,
    BadgeDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    ConfirmDialogComponent,
  ],
  templateUrl: './platform-app-signing-keys.component.html',
})
export class PlatformAppSigningKeysComponent {
  readonly store = inject(AppDetailStore);
  protected readonly statusBadgeVariant = statusBadgeVariant;
  private appService = inject(PlatformAppService);
  private toast = inject(ToastService);

  keys = signal<SigningKeyResponse[]>([]);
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

  loadKeys(appId: string): void {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.appService.listSigningKeys(appId).subscribe({
      next: (data) => {
        this.keys.set(data || []);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMessage.set(problemMessage(err));
        this.loading.set(false);
      },
    });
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
        this.toast.show({ variant: 'destructive', description: problemMessage(err) });
      },
    });
  }
}
