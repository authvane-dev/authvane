import { Component, OnInit, inject, signal } from '@angular/core';
import {
  ActivatedRoute,
  Router,
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';
import { TenantSettingsService, TenantAuthService } from '../../../services/tenant';
import { MeResponse } from '../../../core/api/model/models';
import { ThemeToggleComponent } from '../../../shared/components/theme-toggle/theme-toggle.component';
import { ButtonDirective, BadgeDirective } from '../../../shared/ui';

@Component({
  selector: 'app-tenant-layout',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    ThemeToggleComponent,
    ButtonDirective,
    BadgeDirective,
  ],
  templateUrl: './tenant-layout.component.html',
})
export class TenantLayoutComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private tenantSettingsService = inject(TenantSettingsService);
  private tenantAuthService = inject(TenantAuthService);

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

    this.tenantSettingsService.getMe().subscribe({
      next: (data) => this.me.set(data),
      error: () => this.onSignOut(),
    });
  }

  onSignOut(): void {
    this.tenantAuthService.logout(this.appSlug()).subscribe();
  }
}
