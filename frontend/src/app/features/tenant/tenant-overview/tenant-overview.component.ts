import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MeService } from '../../../core/api/api/me.service';
import { TenantManagementService } from '../../../core/api/api/tenant-management.service';
import { TenantResponse } from '../../../core/api/model/tenant-response';
import { MeResponse } from '../../../core/api/model/me-response';

@Component({
  selector: 'app-tenant-overview',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './tenant-overview.component.html',
  styleUrl: './tenant-overview.component.css',
})
export class TenantOverviewComponent implements OnInit {
  private meService = inject(MeService);
  private tenantManagementService = inject(TenantManagementService);

  me = signal<MeResponse | null>(null);
  tenant = signal<TenantResponse | null>(null);
  loading = signal(true);
  errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    this.meService.me().subscribe({
      next: (meData) => {
        this.me.set(meData);
        if (meData.appId && meData.tenantId) {
          this.tenantManagementService.getTenant(meData.appId, meData.tenantId).subscribe({
            next: (t) => {
              this.tenant.set(t);
              this.loading.set(false);
            },
            error: (err) => {
              this.loading.set(false);
              this.errorMessage.set(err?.error?.detail || 'Failed to load tenant details.');
            },
          });
        } else {
          this.loading.set(false);
        }
      },
      error: () => {
        this.loading.set(false);
        this.errorMessage.set('Failed to resolve authenticated session.');
      },
    });
  }
}
