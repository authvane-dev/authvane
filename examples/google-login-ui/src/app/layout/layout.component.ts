import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { ButtonDirective, BadgeDirective } from '../shared/ui';
import { environment } from '../../environments/environment';

@Component({
  selector: 'app-layout',
  standalone: true,
  imports: [CommonModule, RouterOutlet, ButtonDirective, BadgeDirective],
  template: `
    <div class="min-h-screen flex flex-col bg-background text-foreground">
      <header class="border-b bg-card">
        <div class="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between">
          <div class="flex items-center gap-3">
            <span
              class="inline-flex items-center justify-center w-8 h-8 rounded bg-primary text-primary-foreground font-mono font-bold text-sm"
            >
              AV
            </span>
            <span class="font-bold tracking-tight text-base font-mono">Authvane Google Demo</span>
            <span hlmBadge variant="outline" class="text-[10px] uppercase font-mono">
              App: {{ appSlug }}
            </span>
          </div>

          <div class="flex items-center gap-3">
            @if (subject) {
              <div class="text-right hidden sm:block">
                <div class="text-xs font-medium font-mono">{{ subject }}</div>
                <div class="text-[10px] text-muted-foreground font-mono">
                  Tenant: {{ tenantId || tenantSlug }}
                </div>
              </div>
            }

            <button hlmBtn variant="outline" size="sm" (click)="onLogout()">
              Sign Out
            </button>
          </div>
        </div>
      </header>

      <main class="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 lg:px-8 py-8">
        <router-outlet></router-outlet>
      </main>

      <footer class="border-t py-4 text-center text-xs text-muted-foreground font-mono bg-card">
        Authvane IAM &bull; Server: {{ authvaneBaseUrl }} &bull; Client: {{ clientId }}
      </footer>
    </div>
  `,
})
export class LayoutComponent {
  private readonly authService = inject(AuthService);

  readonly appSlug = environment.appSlug;
  readonly tenantSlug = environment.tenantSlug;
  readonly authvaneBaseUrl = environment.authvaneBaseUrl;
  readonly clientId = environment.clientId;

  get subject(): string | null {
    const sub = this.authService.decodedJwt()?.payload?.['sub'];
    return typeof sub === 'string' ? sub : null;
  }

  get tenantId(): string | null {
    const tid = this.authService.decodedJwt()?.payload?.['tenant_id'];
    return typeof tid === 'string' ? tid : null;
  }

  onLogout(): void {
    this.authService.logout().subscribe();
  }
}
