import { Component, OnInit, inject, signal, computed, effect } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, NavigationEnd, Router } from '@angular/router';
import { filter, map } from 'rxjs';
import {
  LucideLayoutGrid as LayoutGrid,
  LucideSettings as Settings,
  LucideShieldCheck as ShieldCheck,
  LucideUsers as Users,
} from '@lucide/angular';
import { TenantSettingsService, TenantAuthService } from '../../../services/tenant';
import { MeResponse } from '../../../core/api/model/models';
import { BreadcrumbService } from '../../../shared/layout/breadcrumb.service';
import {
  AppShellComponent,
  ShellNavItem,
} from '../../../shared/layout/app-shell/app-shell.component';

@Component({
  selector: 'app-tenant-layout',
  standalone: true,
  imports: [AppShellComponent],
  templateUrl: './tenant-layout.component.html',
})
export class TenantLayoutComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private tenantSettingsService = inject(TenantSettingsService);
  private tenantAuthService = inject(TenantAuthService);
  private readonly breadcrumbs = inject(BreadcrumbService);

  appSlug = signal<string>('app');
  me = signal<MeResponse | null>(null);

  private readonly currentUrl = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );

  protected readonly navItems = computed<ShellNavItem[]>(() => {
    const base = ['/', this.appSlug(), 'tenant'];
    return [
      { label: 'Overview', icon: LayoutGrid, link: [...base, 'overview'] },
      { label: 'Users & members', icon: Users, link: [...base, 'users'] },
      { label: 'Roles & permissions', icon: ShieldCheck, link: [...base, 'roles'] },
      { label: 'Settings', icon: Settings, link: [...base, 'settings'] },
    ];
  });

  protected readonly activeSection = computed(() => {
    const lastSegment = this.currentUrl().split('?')[0].split('/').pop();
    return this.navItems().find((item) => item.link[item.link.length - 1] === lastSegment) ?? null;
  });

  constructor() {
    effect(() => {
      const section = this.activeSection();
      this.breadcrumbs.set([
        {
          label: this.me()?.tenantName || 'Tenant',
          link: ['/', this.appSlug(), 'tenant', 'overview'],
        },
        ...(section ? [{ label: section.label }] : []),
      ]);
    });
  }

  ngOnInit(): void {
    let currentRoute: ActivatedRoute | null = this.route;
    let slug = currentRoute.snapshot.paramMap.get('appSlug');
    while (!slug && currentRoute.parent) {
      currentRoute = currentRoute.parent;
      slug = currentRoute.snapshot.paramMap.get('appSlug');
    }
    if (slug) {
      this.appSlug.set(slug);
    }

    this.tenantSettingsService.getMe().subscribe({
      next: (data) => this.me.set(data),
      error: () => this.onSignOut(),
    });
  }

  onSignOut(): void {
    this.tenantAuthService.logout(this.appSlug()).subscribe({
      next: () => {
        this.router.navigate(['/', this.appSlug(), 'login']);
      },
      error: () => {
        this.router.navigate(['/', this.appSlug(), 'login']);
      },
    });
  }
}
