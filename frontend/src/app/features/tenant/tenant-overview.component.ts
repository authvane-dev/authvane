import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MeService } from '../../core/api/api/me.service';
import { TenantManagementService } from '../../core/api/api/tenant-management.service';
import { TenantResponse } from '../../core/api/model/tenant-response';
import { MeResponse } from '../../core/api/model/me-response';

@Component({
  selector: 'app-tenant-overview',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6 max-w-4xl">
      <div>
        <h1 class="text-2xl font-bold tracking-tight text-foreground">{{ tenant()?.name || me()?.tenantName || 'Tenant Overview' }}</h1>
        <p class="text-xs text-muted-foreground mt-1">Tenant configuration and identity management overview.</p>
      </div>

      <div *ngIf="loading()" class="py-12 text-center text-xs text-muted-foreground">
        Loading tenant details...
      </div>

      <div *ngIf="errorMessage()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
        {{ errorMessage() }}
      </div>

      <div *ngIf="!loading() && tenant()" class="space-y-6">
        <!-- Stats cards -->
        <div class="grid grid-cols-1 md:grid-cols-3 gap-4">
          <div class="p-4 bg-card border rounded-lg shadow-sm">
            <div class="text-xs text-muted-foreground font-medium">Tenant Status</div>
            <div class="mt-2 flex items-center space-x-2">
              <span
                class="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold"
                [ngClass]="{
                  'bg-green-500/10 text-green-700 dark:text-green-300': tenant()?.status === 'ACTIVE',
                  'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': tenant()?.status === 'INACTIVE'
                }"
              >
                {{ tenant()?.status }}
              </span>
            </div>
          </div>

          <div class="p-4 bg-card border rounded-lg shadow-sm">
            <div class="text-xs text-muted-foreground font-medium">Total Registered Users</div>
            <div class="mt-2 text-2xl font-bold text-foreground">
              {{ tenant()?.userCount || 0 }}
            </div>
          </div>

          <div class="p-4 bg-card border rounded-lg shadow-sm">
            <div class="text-xs text-muted-foreground font-medium">Self-Registration</div>
            <div class="mt-2 text-sm font-semibold text-foreground">
              <span *ngIf="tenant()?.selfRegistrationEnabled" class="text-green-600 dark:text-green-400">Enabled</span>
              <span *ngIf="!tenant()?.selfRegistrationEnabled" class="text-muted-foreground">Disabled</span>
            </div>
          </div>
        </div>

        <!-- Tenant Details Card -->
        <div class="p-6 bg-card border rounded-lg shadow-sm space-y-4">
          <h2 class="text-sm font-semibold text-foreground">Tenant Information</h2>

          <div class="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
            <div>
              <span class="text-muted-foreground block mb-0.5">Tenant Name</span>
              <span class="font-medium text-foreground">{{ tenant()?.name }}</span>
            </div>

            <div>
              <span class="text-muted-foreground block mb-0.5">Tenant Slug</span>
              <span class="font-mono bg-muted px-1.5 py-0.5 rounded text-foreground">{{ tenant()?.slug }}</span>
            </div>

            <div>
              <span class="text-muted-foreground block mb-0.5">Application</span>
              <span class="font-medium text-foreground">{{ me()?.appSlug }}</span>
            </div>

            <div>
              <span class="text-muted-foreground block mb-0.5">Tenant ID</span>
              <span class="font-mono text-muted-foreground">{{ tenant()?.id }}</span>
            </div>

            <div>
              <span class="text-muted-foreground block mb-0.5">Default Role</span>
              <span class="font-medium text-foreground">
                {{ tenant()?.defaultRoleId ? 'Assigned' : 'None' }}
              </span>
            </div>

            <div>
              <span class="text-muted-foreground block mb-0.5">Created At</span>
              <span class="text-foreground">{{ tenant()?.createdAt | date:'medium' }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  `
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
            }
          });
        } else {
          this.loading.set(false);
        }
      },
      error: () => {
        this.loading.set(false);
        this.errorMessage.set('Failed to resolve authenticated session.');
      }
    });
  }
}
