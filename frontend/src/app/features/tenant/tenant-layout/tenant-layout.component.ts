import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  ActivatedRoute,
  Router,
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';
import { MeService } from '../../../core/api/api/me.service';
import { AuthService } from '../../../core/auth/auth.service';
import { MeResponse } from '../../../core/api/model/me-response';

@Component({
  selector: 'app-tenant-layout',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './tenant-layout.component.html',
  styleUrl: './tenant-layout.component.css',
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
      error: () => this.onSignOut(),
    });
  }

  onSignOut(): void {
    this.authService.logoutApp(this.appSlug()).subscribe({
      next: () => this.router.navigate([`/${this.appSlug()}/login`]),
      error: () => this.router.navigate([`/${this.appSlug()}/login`]),
    });
  }
}
