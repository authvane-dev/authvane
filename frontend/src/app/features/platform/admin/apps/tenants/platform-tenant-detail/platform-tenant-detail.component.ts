import { Component, computed, effect, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import {
  LucideLayers as Layers,
  LucideSettings as Settings,
  LucideShieldCheck as ShieldCheck,
  LucideUsers as Users,
} from '@lucide/angular';
import { TenantDetailStore } from '../tenant-detail.store';
import {
  AlertComponent,
  CopyButtonComponent,
  StatusBadgeComponent,
} from '../../../../../../shared/ui';
import { BreadcrumbService, RouteTab, RouteTabsComponent } from '../../../../../../shared/layout';

@Component({
  selector: 'app-platform-tenant-detail',
  standalone: true,
  imports: [
    RouterOutlet,
    StatusBadgeComponent,
    CopyButtonComponent,
    AlertComponent,
    RouteTabsComponent,
  ],
  templateUrl: './platform-tenant-detail.component.html',
})
export class PlatformTenantDetailComponent {
  protected readonly store = inject(TenantDetailStore);
  private readonly router = inject(Router);
  private readonly breadcrumbs = inject(BreadcrumbService);

  readonly appId = input.required<string>();
  readonly tenantId = input.required<string>();

  private readonly currentUrl = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );

  protected readonly sections = computed<(RouteTab & { path: string })[]>(() => {
    const base = ['/admin/apps', this.appId(), 'tenants', this.tenantId()];
    return [
      { path: 'settings', label: 'Settings', icon: Settings, link: [...base, 'settings'] },
      {
        path: 'tenant-managers',
        label: 'Tenant managers',
        icon: ShieldCheck,
        link: [...base, 'tenant-managers'],
      },
      { path: 'users', label: 'Users', icon: Users, link: [...base, 'users'] },
      { path: 'roles', label: 'Roles', icon: Layers, link: [...base, 'roles'] },
    ];
  });

  protected readonly activeSection = computed(() => {
    const lastSegment = this.currentUrl().split('?')[0].split('/').pop();
    return this.sections().find((section) => section.path === lastSegment) ?? null;
  });

  constructor() {
    effect(() => {
      const aid = this.appId();
      const tid = this.tenantId();
      if (aid && tid) {
        this.store.load(aid, tid);
      }
    });

    effect(() => {
      const section = this.activeSection();
      this.breadcrumbs.set([
        { label: 'Applications', link: ['/admin/apps'] },
        {
          label: this.store.app()?.name ?? 'Application',
          link: ['/admin/apps', this.appId(), 'tenants'],
        },
        {
          label: this.store.tenant()?.name ?? 'Tenant',
          link: ['/admin/apps', this.appId(), 'tenants', this.tenantId()],
        },
        ...(section ? [{ label: section.label }] : []),
      ]);
    });
  }
}
