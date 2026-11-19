import { Injectable, computed, inject, signal } from '@angular/core';
import { AppResponse, RoleResponse, TenantResponse } from '../../../../../core/api/model/models';
import { PlatformAppService, PlatformTenantService } from '../../../../../services/platform';
import { problemMessage } from '../../../../../core/errors/problem-message';

@Injectable()
export class TenantDetailStore {
  private readonly appService = inject(PlatformAppService);
  private readonly tenantService = inject(PlatformTenantService);

  readonly appId = signal<string>('');
  readonly tenantId = signal<string>('');
  readonly app = signal<AppResponse | null>(null);
  readonly tenant = signal<TenantResponse | null>(null);
  readonly roles = signal<RoleResponse[]>([]);
  readonly loading = signal<boolean>(false);
  readonly error = signal<string | null>(null);

  readonly isActive = computed(() => this.tenant()?.status === 'ACTIVE');

  load(appId: string, tenantId: string): void {
    if (
      !appId ||
      !tenantId ||
      (appId === this.appId() && tenantId === this.tenantId() && this.tenant())
    ) {
      return;
    }

    this.appId.set(appId);
    this.tenantId.set(tenantId);

    this.loading.set(true);
    this.error.set(null);

    this.appService.getApp(appId).subscribe({
      next: (app) => this.app.set(app),
      error: (err) => console.error('Failed to load app', err),
    });

    this.reloadTenant();
    this.reloadRoles();
  }

  reloadTenant(): void {
    const aid = this.appId();
    const tid = this.tenantId();
    if (!aid || !tid) return;

    this.loading.set(true);
    this.error.set(null);

    this.tenantService.getTenant(aid, tid).subscribe({
      next: (t) => {
        this.tenant.set(t);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(problemMessage(err, 'Failed to load the tenant.'));
        this.loading.set(false);
      },
    });
  }

  reloadRoles(): void {
    const aid = this.appId();
    const tid = this.tenantId();
    if (!aid || !tid) return;

    this.tenantService.listAllRoles(aid, tid).subscribe({
      next: (roles) => this.roles.set(roles || []),
      error: (err) => console.error('Failed to load tenant roles', err),
    });
  }

  setTenant(tenant: TenantResponse): void {
    this.tenant.set(tenant);
  }
}
