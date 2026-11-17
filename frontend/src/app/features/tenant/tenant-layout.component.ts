import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MeService } from '../../core/api/api/me.service';
import { AuthService } from '../../core/auth/auth.service';
import { MeResponse } from '../../core/api/model/me-response';

@Component({
  selector: 'app-tenant-layout',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="min-h-screen flex bg-background">
      <!-- Tenant Console Sidebar -->
      <aside class="w-64 border-r bg-card flex flex-col shrink-0">
        <div class="h-16 flex flex-col justify-center px-6 border-b">
          <div class="text-xs uppercase tracking-wider text-muted-foreground font-semibold">Tenant Console</div>
          <div class="font-bold text-base tracking-tight text-foreground truncate">
            {{ me()?.tenantName || 'Tenant' }}
          </div>
        </div>

        <nav class="flex-1 p-4 space-y-1">
          <a
            [routerLink]="['/' + appSlug(), 'tenant', 'overview']"
            routerLinkActive="bg-accent text-accent-foreground font-medium"
            class="flex items-center px-3 py-2 rounded-md text-sm text-muted-foreground hover:bg-accent hover:text-accent-foreground transition-colors"
          >
            Overview
          </a>

          <div class="pt-4 pb-1 px-3 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground/60">
            Tenant Management
          </div>

          <a
            [routerLink]="['/' + appSlug(), 'tenant', 'users']"
            routerLinkActive="bg-accent text-accent-foreground font-medium"
            class="flex items-center px-3 py-2 rounded-md text-sm text-muted-foreground hover:bg-accent hover:text-accent-foreground transition-colors"
          >
            Users & Members
          </a>

          <a
            [routerLink]="['/' + appSlug(), 'tenant', 'roles']"
            routerLinkActive="bg-accent text-accent-foreground font-medium"
            class="flex items-center px-3 py-2 rounded-md text-sm text-muted-foreground hover:bg-accent hover:text-accent-foreground transition-colors"
          >
            Roles & Permissions
          </a>

          <a
            [routerLink]="['/' + appSlug(), 'tenant', 'settings']"
            routerLinkActive="bg-accent text-accent-foreground font-medium"
            class="flex items-center px-3 py-2 rounded-md text-sm text-muted-foreground hover:bg-accent hover:text-accent-foreground transition-colors"
          >
            Settings
          </a>
        </nav>

        <!-- User profile and sign out -->
        <div class="p-4 border-t bg-card/50">
          <div class="text-xs font-medium text-foreground truncate">
            {{ me()?.firstName ? me()?.firstName + ' ' + me()?.lastName : me()?.email }}
          </div>
          <div class="text-[11px] text-muted-foreground truncate mb-2">
            {{ me()?.email }}
          </div>
          <button
            (click)="onSignOut()"
            class="w-full text-left px-2 py-1 text-xs text-destructive hover:bg-destructive/10 rounded transition-colors"
          >
            Sign Out
          </button>
        </div>
      </aside>

      <!-- Main content area -->
      <div class="flex-1 flex flex-col min-w-0">
        <header class="h-16 border-b bg-card flex items-center justify-between px-6">
          <div class="flex items-center space-x-2 text-xs text-muted-foreground">
            <span class="font-medium text-foreground">{{ appSlug() }}</span>
            <span>/</span>
            <span>{{ me()?.tenantName || 'Tenant' }}</span>
          </div>
          <span class="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium bg-primary/10 text-primary">
            Tenant Manager
          </span>
        </header>

        <main class="flex-1 p-6 overflow-auto">
          <router-outlet></router-outlet>
        </main>
      </div>
    </div>
  `
})
export class TenantLayoutComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private meService = inject(MeService);
  private authService = inject(AuthService);

  appSlug = signal<string>('app');
  me = signal<MeResponse | null>(null);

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

    this.meService.me().subscribe({
      next: (data) => this.me.set(data),
      error: () => this.onSignOut()
    });
  }

  onSignOut(): void {
    this.authService.logoutApp(this.appSlug()).subscribe({
      next: () => this.router.navigate([`/${this.appSlug()}/login`]),
      error: () => this.router.navigate([`/${this.appSlug()}/login`])
    });
  }
}
