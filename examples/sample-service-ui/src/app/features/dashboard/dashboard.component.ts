import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import {
  SampleServiceService,
  AuthvanePrincipal,
  ReportSummary,
} from '../../core/services/sample-service.service';
import {
  CardComponent,
  CardHeaderComponent,
  CardTitleComponent,
  CardDescriptionComponent,
  CardContentComponent,
  CardFooterComponent,
  ButtonDirective,
  BadgeDirective,
  SpinnerComponent,
  AlertComponent,
} from '../../shared/ui';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [
    CommonModule,
    RouterLink,
    CardComponent,
    CardHeaderComponent,
    CardTitleComponent,
    CardDescriptionComponent,
    CardContentComponent,
    CardFooterComponent,
    ButtonDirective,
    BadgeDirective,
    SpinnerComponent,
    AlertComponent,
  ],
  template: `
    <div class="space-y-6">
      <div class="flex items-center justify-between">
        <div>
          <h1 class="text-2xl font-bold tracking-tight">System Overview</h1>
          <p class="text-sm text-muted-foreground">
            Live telemetry and principal details from Spring Boot Sample Service.
          </p>
        </div>

        <div class="flex items-center gap-2">
          <button hlmBtn variant="outline" size="sm" (click)="refreshAll()">
            Refresh Data
          </button>
        </div>
      </div>

      <!-- Ping Banner -->
      <app-card>
        <app-card-content class="p-4 flex items-center justify-between">
          <div class="flex items-center gap-3">
            <span class="relative flex h-3 w-3">
              <span
                class="animate-ping absolute inline-flex h-full w-full rounded-full opacity-75"
                [class.bg-emerald-400]="pingStatus() === 'pong'"
                [class.bg-red-400]="pingStatus() !== 'pong' && pingStatus() !== 'testing...'"
                [class.bg-amber-400]="pingStatus() === 'testing...'"
              ></span>
              <span
                class="relative inline-flex rounded-full h-3 w-3"
                [class.bg-emerald-500]="pingStatus() === 'pong'"
                [class.bg-red-500]="pingStatus() !== 'pong' && pingStatus() !== 'testing...'"
                [class.bg-amber-500]="pingStatus() === 'testing...'"
              ></span>
            </span>
            <div>
              <div class="text-sm font-semibold">Service Health: <code>/public/ping</code></div>
              <div class="text-xs text-muted-foreground">Public unauthenticated endpoint response check</div>
            </div>
          </div>
          <div class="flex items-center gap-2">
            <span hlmBadge [variant]="pingStatus() === 'pong' ? 'secondary' : 'destructive'" class="font-mono">
              {{ pingStatus() }}
            </span>
            <button hlmBtn variant="ghost" size="sm" (click)="checkPing()">
              Test Ping
            </button>
          </div>
        </app-card-content>
      </app-card>

      <!-- KPI Summary Cards -->
      <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
        <app-card>
          <app-card-header>
            <app-card-description>Total Invoices (Tenant)</app-card-description>
            <app-card-title class="text-3xl font-mono">
              @if (summaryLoading()) {
                <app-spinner [size]="16"></app-spinner>
              } @else {
                {{ summary()?.count ?? 0 }}
              }
            </app-card-title>
          </app-card-header>
          <app-card-footer class="text-xs text-muted-foreground">
            Fetched via <code>/reports/summary</code> (AppPermission: <code>report:read</code>)
          </app-card-footer>
        </app-card>

        <app-card>
          <app-card-header>
            <app-card-description>Total Invoiced Amount</app-card-description>
            <app-card-title class="text-3xl font-mono text-emerald-600 dark:text-emerald-400">
              @if (summaryLoading()) {
                <app-spinner [size]="16"></app-spinner>
              } @else {
                {{ (summary()?.totalAmount ?? 0) | currency:'USD':'symbol':'1.2-2' }}
              }
            </app-card-title>
          </app-card-header>
          <app-card-footer class="text-xs text-muted-foreground">
            Aggregated sum across active tenant invoices
          </app-card-footer>
        </app-card>
      </div>

      <!-- Authenticated Principal Details (/me) -->
      <app-card>
        <app-card-header>
          <app-card-title>Current Security Principal (<code>/me</code>)</app-card-title>
          <app-card-description>
            Populated by Authvane Security Context from the decoded JWT token.
          </app-card-description>
        </app-card-header>

        <app-card-content>
          @if (principalLoading()) {
            <div class="py-6 flex items-center justify-center">
              <app-spinner [size]="24"></app-spinner>
            </div>
          } @else if (principalError()) {
            <app-alert variant="destructive" [title]="'Error Fetching /me'">
              {{ principalError() }}
            </app-alert>
          } @else if (principal()) {
            <div class="space-y-4">
              <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <div class="p-3 bg-muted rounded border">
                  <div class="text-xs text-muted-foreground">User ID</div>
                  <div class="text-xs font-mono font-medium truncate" [title]="principal()!.userId">
                    {{ principal()!.userId }}
                  </div>
                </div>

                <div class="p-3 bg-muted rounded border">
                  <div class="text-xs text-muted-foreground">Tenant ID</div>
                  <div class="text-xs font-mono font-medium truncate" [title]="principal()!.tenantId">
                    {{ principal()!.tenantId }}
                  </div>
                </div>

                <div class="p-3 bg-muted rounded border">
                  <div class="text-xs text-muted-foreground">Email</div>
                  <div class="text-xs font-mono font-medium truncate">
                    {{ principal()!.email }}
                  </div>
                </div>

                <div class="p-3 bg-muted rounded border">
                  <div class="text-xs text-muted-foreground">App Slug</div>
                  <div class="text-xs font-mono font-medium">
                    {{ principal()!.appSlug }}
                  </div>
                </div>
              </div>

              <!-- Roles & Permissions -->
              <div class="space-y-2">
                <div class="text-sm font-semibold">Assigned Roles:</div>
                <div class="flex flex-wrap gap-1.5">
                  @for (role of principal()!.roles; track role) {
                    <span hlmBadge variant="secondary" class="font-mono text-xs">{{ role }}</span>
                  } @empty {
                    <span class="text-xs text-muted-foreground italic">No roles assigned</span>
                  }
                </div>
              </div>

              <div class="space-y-2">
                <div class="text-sm font-semibold">Effective Permissions:</div>
                <div class="flex flex-wrap gap-1.5">
                  @for (perm of principal()!.permissions; track perm) {
                    <span hlmBadge variant="outline" class="font-mono text-xs">{{ perm }}</span>
                  } @empty {
                    <span class="text-xs text-muted-foreground italic">No permissions assigned</span>
                  }
                </div>
              </div>
            </div>
          }
        </app-card-content>

        <app-card-footer class="flex justify-between items-center border-t pt-4">
          <span class="text-xs text-muted-foreground font-mono">Endpoint: GET /me (Requires authenticated JWT)</span>
          <a routerLink="/invoices" hlmBtn size="sm">Manage Invoices &rarr;</a>
        </app-card-footer>
      </app-card>
    </div>
  `,
})
export class DashboardComponent implements OnInit {
  private sampleService = inject(SampleServiceService);

  pingStatus = signal<string>('testing...');
  summary = signal<ReportSummary | null>(null);
  summaryLoading = signal(false);

  principal = signal<AuthvanePrincipal | null>(null);
  principalLoading = signal(false);
  principalError = signal<string | null>(null);

  ngOnInit(): void {
    this.refreshAll();
  }

  refreshAll(): void {
    this.checkPing();
    this.fetchSummary();
    this.fetchPrincipal();
  }

  checkPing(): void {
    this.pingStatus.set('testing...');
    this.sampleService.ping().subscribe({
      next: (res) => this.pingStatus.set(res || 'pong'),
      error: () => this.pingStatus.set('unreachable'),
    });
  }

  fetchSummary(): void {
    this.summaryLoading.set(true);
    this.sampleService.getReportSummary().subscribe({
      next: (data) => {
        this.summary.set(data);
        this.summaryLoading.set(false);
      },
      error: () => {
        this.summaryLoading.set(false);
      },
    });
  }

  fetchPrincipal(): void {
    this.principalLoading.set(true);
    this.principalError.set(null);
    this.sampleService.getMe().subscribe({
      next: (data) => {
        this.principal.set(data);
        this.principalLoading.set(false);
      },
      error: (err) => {
        this.principalLoading.set(false);
        this.principalError.set(err.error?.message || err.message || 'Failed to fetch /me');
      },
    });
  }
}
