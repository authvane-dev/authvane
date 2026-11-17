import { Injectable, computed, inject, signal } from '@angular/core';
import { AppResponse, MeResponse } from '../../../../core/api/model/models';
import { MeService } from '../../../../core/api/api/me.service';
import { PlatformAppService } from '../../../../services/platform';
import { problemMessage } from '../../../../core/errors/problem-message';

@Injectable()
export class AppDetailStore {
  private readonly appService = inject(PlatformAppService);
  private readonly meService = inject(MeService);

  readonly appId = signal<string>('');
  readonly app = signal<AppResponse | null>(null);
  readonly me = signal<MeResponse | null>(null);
  readonly loading = signal<boolean>(false);
  readonly error = signal<string | null>(null);

  readonly isPrimaryOwner = computed(() => this.app()?.primaryOwner === true);
  readonly isActive = computed(() => this.app()?.status === 'ACTIVE');

  load(appId: string): void {
    if (!appId || (appId === this.appId() && this.app())) {
      return;
    }
    this.appId.set(appId);
    this.reload();
    if (!this.me()) {
      this.meService.me().subscribe({ next: (me) => this.me.set(me) });
    }
  }

  reload(): void {
    this.loading.set(true);
    this.error.set(null);
    this.appService.getApp(this.appId()).subscribe({
      next: (app) => {
        this.app.set(app);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(problemMessage(err, 'Failed to load the application.'));
        this.loading.set(false);
      },
    });
  }

  setApp(app: AppResponse): void {
    this.app.set(app);
  }
}
