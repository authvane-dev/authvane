import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { PlatformAppService } from '../../../../services/platform';
import { AppSummaryResponse } from '../../../../core/api/model/app-summary-response';

export type AppDto = AppSummaryResponse;

@Component({
  selector: 'app-platform-admin-dashboard',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './platform-admin-dashboard.component.html',
  styleUrl: './platform-admin-dashboard.component.css',
})
export class PlatformAdminDashboardComponent implements OnInit {
  private platformAppService = inject(PlatformAppService);
  private router = inject(Router);

  apps = signal<AppDto[]>([]);
  loading = signal(true);

  ngOnInit(): void {
    this.platformAppService.listApps().subscribe({
      next: (data) => {
        this.apps.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
      },
    });
  }

  logout(): void {
    localStorage.removeItem('uaa_access_token');
    localStorage.removeItem('uaa_refresh_token');
    localStorage.removeItem('uaa_user');
    this.router.navigate(['/auth/login']);
  }
}
