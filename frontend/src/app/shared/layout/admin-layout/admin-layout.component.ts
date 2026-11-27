import { Component, OnInit, inject, signal } from '@angular/core';
import { LucideLayoutGrid as LayoutGrid } from '@lucide/angular';
import { PlatformAuthService } from '../../../services/platform';
import { MeService } from '../../../core/api/api/me.service';
import { MeResponse } from '../../../core/api/model/models';
import { AppShellComponent, ShellNavItem } from '../app-shell/app-shell.component';

@Component({
  selector: 'app-admin-layout',
  standalone: true,
  imports: [AppShellComponent],
  templateUrl: './admin-layout.component.html',
})
export class AdminLayoutComponent implements OnInit {
  private platformAuthService = inject(PlatformAuthService);
  private meService = inject(MeService);

  me = signal<MeResponse | null>(null);

  protected readonly navItems: ShellNavItem[] = [
    { label: 'Applications', icon: LayoutGrid, link: ['/admin/apps'] },
  ];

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
