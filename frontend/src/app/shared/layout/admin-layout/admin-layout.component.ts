import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { PlatformAuthService } from '../../../services/platform';
import { MeService } from '../../../core/api/api/me.service';
import { MeResponse } from '../../../core/api/model/models';
import { ThemeToggleComponent } from '../../components/theme-toggle/theme-toggle.component';
import { ButtonDirective, BadgeDirective } from '../../ui';

@Component({
  selector: 'app-admin-layout',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    ThemeToggleComponent,
    ButtonDirective,
    BadgeDirective,
  ],
  templateUrl: './admin-layout.component.html',
})
export class AdminLayoutComponent implements OnInit {
  private platformAuthService = inject(PlatformAuthService);
  private meService = inject(MeService);

  me = signal<MeResponse | null>(null);

  ngOnInit(): void {
    this.meService.me().subscribe({
      next: (profile) => this.me.set(profile),
      error: () => {},
    });
  }

  onSignOut(): void {
    this.platformAuthService.logout().subscribe();
  }
}
