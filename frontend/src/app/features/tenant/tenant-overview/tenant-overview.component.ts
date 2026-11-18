import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { TenantSettingsService } from '../../../services/tenant';
import { MeResponse, TenantResponse } from '../../../core/api/model/models';
import { problemMessage } from '../../../core/errors/problem-message';
import { CardComponent, BadgeDirective, statusBadgeVariant } from '../../../shared/ui';

@Component({
  selector: 'app-tenant-overview',
  standalone: true,
  imports: [DatePipe, CardComponent, BadgeDirective],
  templateUrl: './tenant-overview.component.html',
})
export class TenantOverviewComponent implements OnInit {
  private tenantSettingsService = inject(TenantSettingsService);
  protected readonly statusBadgeVariant = statusBadgeVariant;

  me = signal<MeResponse | null>(null);
  tenant = signal<TenantResponse | null>(null);
  loading = signal(true);
  errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    this.tenantSettingsService.getMe().subscribe({
      next: (meData) => {
        this.me.set(meData);
        if (meData.appId && meData.tenantId) {
          this.tenantSettingsService.getTenant(meData.appId, meData.tenantId).subscribe({
            next: (t) => {
              this.tenant.set(t);
              this.loading.set(false);
            },
            error: (err) => {
              this.loading.set(false);
              this.errorMessage.set(problemMessage(err, 'Failed to load tenant details.'));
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
