import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { ButtonDirective, BadgeDirective } from '../shared/ui';
import { environment } from '../../environments/environment';

@Component({
  selector: 'app-layout',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive, ButtonDirective, BadgeDirective],
  template: `
    <div class="min-h-screen flex flex-col bg-background text-foreground">
      <!-- Spartan UI Top Header -->
      <header class="border-b bg-card">
        <div class="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between">
          <div class="flex items-center gap-6">
            <div class="flex items-center gap-2">
              <span class="inline-flex items-center justify-center w-8 h-8 rounded bg-primary text-primary-foreground font-mono font-bold text-sm">
                BH
              </span>
              <span class="font-bold tracking-tight text-base font-mono">Authvane Sample UI</span>
              <span hlmBadge variant="outline" class="text-[10px] uppercase font-mono">
                App: {{ appSlug }}
              </span>
            </div>

            <nav class="flex items-center gap-1">
              <a
                routerLink="/dashboard"
                routerLinkActive="bg-accent text-accent-foreground font-semibold"
                [routerLinkActiveOptions]="{ exact: true }"
                class="px-3 py-1.5 rounded-md text-sm text-muted-foreground hover:text-foreground hover:bg-muted transition-colors"
              >
                Dashboard
              </a>
              <a
                routerLink="/invoices"
                routerLinkActive="bg-accent text-accent-foreground font-semibold"
                class="px-3 py-1.5 rounded-md text-sm text-muted-foreground hover:text-foreground hover:bg-muted transition-colors"
              >
                Invoices
              </a>
            </nav>
          </div>

          <div class="flex items-center gap-3">
            @if (user) {
              <div class="text-right hidden sm:block">
                <div class="text-xs font-medium">{{ user.sub || user['email'] || 'Authenticated User' }}</div>
                <div class="text-[10px] text-muted-foreground font-mono">Tenant: {{ user['tenant_id'] || tenantSlug }}</div>
              </div>
            }

            <button hlmBtn variant="outline" size="sm" (click)="onLogout()">
              Sign Out
            </button>
          </div>
        </div>
      </header>

      <!-- Main Content Area -->
      <main class="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 lg:px-8 py-8">
        <router-outlet></router-outlet>
      </main>

      <!-- Spartan UI Footer -->
      <footer class="border-t py-4 text-center text-xs text-muted-foreground font-mono bg-card">
        Authvane IAM &bull; UAA: {{ uaaUrl }} &bull; Sample Service: {{ sampleServiceUrl }}
      </footer>
    </div>
  `,
})
export class LayoutComponent {
  private authService = inject(AuthService);

  appSlug = environment.appSlug;
  tenantSlug = environment.tenantSlug;
  uaaUrl = environment.uaaBaseUrl;
  sampleServiceUrl = environment.sampleServiceBaseUrl;

  get user() {
    return this.authService.currentUser;
  }

  onLogout(): void {
    this.authService.logout().subscribe();
  }
}
