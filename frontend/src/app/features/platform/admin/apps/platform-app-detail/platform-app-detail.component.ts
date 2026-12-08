import { Component, computed, effect, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import {
  LucideAppWindow as AppWindow,
  LucideBuilding2 as Building2,
  LucideGlobe as Globe,
  LucideKeyRound as KeyRound,
  LucideLayers as Layers,
  LucideScrollText as ScrollText,
  LucideSettings as Settings,
  LucideShieldCheck as ShieldCheck,
  LucideUsers as Users,
} from '@lucide/angular';
import { AppDetailStore } from '../app-detail.store';
import {
  AlertComponent,
  BadgeDirective,
  CopyButtonComponent,
  StatusBadgeComponent,
} from '../../../../../shared/ui';
import { BreadcrumbService, RouteTab, RouteTabsComponent } from '../../../../../shared/layout';

@Component({
  selector: 'app-platform-app-detail',
  standalone: true,
  imports: [
    RouterOutlet,
    BadgeDirective,
    StatusBadgeComponent,
    CopyButtonComponent,
    AlertComponent,
    RouteTabsComponent,
  ],
  templateUrl: './platform-app-detail.component.html',
})
export class PlatformAppDetailComponent {
  protected readonly store = inject(AppDetailStore);
  private readonly router = inject(Router);
  private readonly breadcrumbs = inject(BreadcrumbService);

  readonly appId = input.required<string>();

  private readonly currentUrl = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );

  protected readonly sections = computed<(RouteTab & { path: string })[]>(() => {
    const base = ['/admin/apps', this.appId()];
    return [
      { path: 'managers', label: 'Managers', icon: Users, link: [...base, 'managers'] },
      { path: 'clients', label: 'Clients', icon: AppWindow, link: [...base, 'clients'] },
      {
        path: 'identity-providers',
        label: 'Identity providers',
        icon: Globe,
        link: [...base, 'identity-providers'],
      },
      {
        path: 'permissions',
        label: 'Permissions',
        icon: ShieldCheck,
        link: [...base, 'permissions'],
      },
      {
        path: 'role-templates',
        label: 'Role templates',
        icon: Layers,
        link: [...base, 'role-templates'],
      },
      { path: 'tenants', label: 'Tenants', icon: Building2, link: [...base, 'tenants'] },
      {
        path: 'signing-keys',
        label: 'Signing keys',
        icon: KeyRound,
        link: [...base, 'signing-keys'],
      },
      {
        path: 'audit-events',
        label: 'Audit events',
        icon: ScrollText,
        link: [...base, 'audit-events'],
      },
      { path: 'settings', label: 'Settings', icon: Settings, link: [...base, 'settings'] },
    ];
  });

  protected readonly activeSection = computed(() => {
    const lastSegment = this.currentUrl().split('?')[0].split('/').pop();
    return this.sections().find((section) => section.path === lastSegment) ?? null;
  });

  constructor() {
    effect(() => this.store.load(this.appId()));
    effect(() => {
      const section = this.activeSection();
      this.breadcrumbs.set([
        { label: 'Applications', link: ['/admin/apps'] },
        { label: this.store.app()?.name ?? 'Application', link: ['/admin/apps', this.appId()] },
        ...(section ? [{ label: section.label }] : []),
      ]);
    });
  }
}
