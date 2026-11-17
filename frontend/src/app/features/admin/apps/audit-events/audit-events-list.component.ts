import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { AuditEventsManagementService } from '../../../../core/api/api/audit-events-management.service';
import { AuditEventResponse } from '../../../../core/api/model/audit-event-response';

@Component({
  selector: 'app-audit-events-list',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  template: `
    <div class="space-y-6">
      <div class="flex items-center justify-between">
        <div>
          <h2 class="text-base font-semibold text-foreground">Audit Events</h2>
          <p class="text-xs text-muted-foreground mt-0.5">
            Immutable log of all administrative and security actions within this application.
          </p>
        </div>
        <button
          type="button"
          (click)="loadEvents()"
          [disabled]="loading()"
          class="inline-flex items-center px-3 py-1.5 border rounded-md text-xs font-medium text-foreground bg-background hover:bg-muted transition-colors disabled:opacity-50"
        >
          <svg *ngIf="loading()" class="animate-spin -ml-0.5 mr-1.5 h-3.5 w-3.5" fill="none" viewBox="0 0 24 24">
            <circle class="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" stroke-width="4"></circle>
            <path class="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z"></path>
          </svg>
          Refresh
        </button>
      </div>

      <!-- Filters Form -->
      <form [formGroup]="filterForm" (ngSubmit)="applyFilters()" class="p-4 bg-card border rounded-lg space-y-3">
        <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="filter-event-type">Event Type</label>
            <input
              id="filter-event-type"
              type="text"
              formControlName="eventType"
              placeholder="e.g. ROLE_CREATED"
              class="w-full px-2.5 py-1.5 border rounded-md text-xs bg-background text-foreground"
            />
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="filter-actor">Actor</label>
            <input
              id="filter-actor"
              type="text"
              formControlName="actor"
              placeholder="Actor ID / Email"
              class="w-full px-2.5 py-1.5 border rounded-md text-xs bg-background text-foreground"
            />
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="filter-tenant-id">Tenant ID</label>
            <input
              id="filter-tenant-id"
              type="text"
              formControlName="tenantId"
              placeholder="UUID"
              class="w-full px-2.5 py-1.5 border rounded-md text-xs bg-background text-foreground font-mono"
            />
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="filter-from">From</label>
            <input
              id="filter-from"
              type="datetime-local"
              formControlName="from"
              class="w-full px-2.5 py-1.5 border rounded-md text-xs bg-background text-foreground"
            />
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="filter-to">To</label>
            <input
              id="filter-to"
              type="datetime-local"
              formControlName="to"
              class="w-full px-2.5 py-1.5 border rounded-md text-xs bg-background text-foreground"
            />
          </div>
        </div>

        <div class="flex items-center justify-end space-x-2 pt-1 border-t">
          <button
            type="button"
            (click)="resetFilters()"
            class="px-2.5 py-1 border rounded-md text-xs font-medium text-muted-foreground hover:text-foreground bg-background hover:bg-muted transition-colors"
          >
            Reset
          </button>
          <button
            type="submit"
            class="px-3 py-1 bg-primary text-primary-foreground rounded-md text-xs font-medium hover:bg-primary/90 transition-colors"
          >
            Apply Filters
          </button>
        </div>
      </form>

      <!-- Events Table -->
      <div class="border rounded-lg overflow-hidden bg-card">
        <div class="overflow-x-auto">
          <table class="w-full text-left text-xs">
            <thead class="bg-muted/50 border-b text-muted-foreground">
              <tr>
                <th class="px-4 py-2.5 font-medium">Timestamp</th>
                <th class="px-4 py-2.5 font-medium">Event Type</th>
                <th class="px-4 py-2.5 font-medium">Actor</th>
                <th class="px-4 py-2.5 font-medium">Tenant</th>
                <th class="px-4 py-2.5 font-medium">Target</th>
                <th class="px-4 py-2.5 font-medium text-right">Details</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-border">
              <tr *ngIf="loading() && events().length === 0">
                <td colspan="6" class="px-4 py-8 text-center text-muted-foreground">Loading audit events...</td>
              </tr>
              <tr *ngIf="!loading() && events().length === 0">
                <td colspan="6" class="px-4 py-8 text-center text-muted-foreground">No audit events found.</td>
              </tr>

              <ng-container *ngFor="let item of events()">
                <tr
                  (click)="toggleExpand(item.id!)"
                  class="hover:bg-muted/40 cursor-pointer transition-colors"
                  [ngClass]="{ 'bg-muted/20': isExpanded(item.id!) }"
                >
                  <td class="px-4 py-3 whitespace-nowrap text-muted-foreground font-mono text-[11px]">
                    {{ item.createdAt | date: 'yyyy-MM-dd HH:mm:ss' }}
                  </td>
                  <td class="px-4 py-3 whitespace-nowrap">
                    <span class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium bg-blue-500/10 text-blue-700 dark:text-blue-300 font-mono">
                      {{ item.eventType }}
                    </span>
                  </td>
                  <td class="px-4 py-3 whitespace-nowrap text-foreground font-mono text-[11px]">
                    {{ item.actor || '-' }}
                  </td>
                  <td class="px-4 py-3 whitespace-nowrap text-muted-foreground font-mono text-[11px]">
                    {{ item.tenantId ? (item.tenantId | slice: 0:8) + '...' : '-' }}
                  </td>
                  <td class="px-4 py-3 whitespace-nowrap text-muted-foreground text-[11px]">
                    <span *ngIf="item.targetType" class="font-medium text-foreground">{{ item.targetType }}</span>
                    <span *ngIf="item.targetId" class="font-mono text-muted-foreground text-[10px] ml-1">({{ item.targetId | slice: 0:8 }}...)</span>
                    <span *ngIf="!item.targetType && !item.targetId">-</span>
                  </td>
                  <td class="px-4 py-3 whitespace-nowrap text-right text-muted-foreground">
                    <button
                      type="button"
                      class="text-xs text-primary hover:underline font-medium"
                      (click)="toggleExpand(item.id!); $event.stopPropagation()"
                    >
                      {{ isExpanded(item.id!) ? 'Collapse' : 'Expand' }}
                    </button>
                  </td>
                </tr>

                <!-- Expanded Details Row -->
                <tr *ngIf="isExpanded(item.id!)" class="bg-muted/10 border-b">
                  <td colspan="6" class="px-6 py-3">
                    <div class="space-y-2">
                      <div class="flex items-center space-x-4 text-[11px] text-muted-foreground">
                        <span><strong>Event ID:</strong> <code class="font-mono">{{ item.id }}</code></span>
                        <span *ngIf="item.tenantId"><strong>Tenant ID:</strong> <code class="font-mono">{{ item.tenantId }}</code></span>
                        <span *ngIf="item.targetId"><strong>Target ID:</strong> <code class="font-mono">{{ item.targetId }}</code></span>
                      </div>
                      <div>
                        <span class="text-[11px] font-semibold text-foreground">Payload Details:</span>
                        <pre class="mt-1 p-3 rounded bg-muted/60 text-foreground font-mono text-[11px] overflow-x-auto max-h-60 border">{{ item.details | json }}</pre>
                      </div>
                    </div>
                  </td>
                </tr>
              </ng-container>
            </tbody>
          </table>
        </div>

        <!-- Pagination Controls -->
        <div *ngIf="totalPages() > 1" class="flex items-center justify-between px-4 py-3 border-t bg-card text-xs">
          <span class="text-muted-foreground">
            Page {{ currentPage() + 1 }} of {{ totalPages() }} ({{ totalElements() }} events)
          </span>
          <div class="flex items-center space-x-2">
            <button
              type="button"
              (click)="goToPage(currentPage() - 1)"
              [disabled]="currentPage() === 0"
              class="px-2.5 py-1 border rounded text-xs font-medium disabled:opacity-40 hover:bg-muted transition-colors"
            >
              Previous
            </button>
            <button
              type="button"
              (click)="goToPage(currentPage() + 1)"
              [disabled]="currentPage() >= totalPages() - 1"
              class="px-2.5 py-1 border rounded text-xs font-medium disabled:opacity-40 hover:bg-muted transition-colors"
            >
              Next
            </button>
          </div>
        </div>
      </div>
    </div>
  `
})
export class AuditEventsListComponent implements OnInit {
  @Input({ required: true }) appId!: string;

  private readonly fb = inject(FormBuilder);
  private readonly auditService = inject(AuditEventsManagementService);

  readonly events = signal<AuditEventResponse[]>([]);
  readonly loading = signal<boolean>(false);
  readonly currentPage = signal<number>(0);
  readonly pageSize = signal<number>(20);
  readonly totalPages = signal<number>(0);
  readonly totalElements = signal<number>(0);
  readonly expandedIds = signal<Set<string>>(new Set());

  readonly filterForm = this.fb.group({
    eventType: [''],
    actor: [''],
    tenantId: [''],
    from: [''],
    to: ['']
  });

  ngOnInit(): void {
    this.loadEvents();
  }

  loadEvents(): void {
    if (!this.appId) return;

    this.loading.set(true);

    const formValues = this.filterForm.value;
    const pageable = {
      page: this.currentPage(),
      size: this.pageSize(),
      sort: ['createdAt,desc']
    };

    const tenantId = formValues.tenantId?.trim() || undefined;
    const eventType = formValues.eventType?.trim() || undefined;
    const actor = formValues.actor?.trim() || undefined;
    const from = formValues.from ? new Date(formValues.from).toISOString() : undefined;
    const to = formValues.to ? new Date(formValues.to).toISOString() : undefined;

    this.auditService
      .listAuditEvents(this.appId, pageable as any, tenantId, eventType, actor, from, to)
      .subscribe({
        next: (page) => {
          this.events.set(page.content || []);
          this.totalPages.set(page.totalPages || 0);
          this.totalElements.set(page.totalElements || 0);
          this.loading.set(false);
        },
        error: () => {
          this.events.set([]);
          this.loading.set(false);
        }
      });
  }

  applyFilters(): void {
    this.currentPage.set(0);
    this.loadEvents();
  }

  resetFilters(): void {
    this.filterForm.reset();
    this.currentPage.set(0);
    this.loadEvents();
  }

  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadEvents();
    }
  }

  toggleExpand(id: string): void {
    const current = new Set(this.expandedIds());
    if (current.has(id)) {
      current.delete(id);
    } else {
      current.add(id);
    }
    this.expandedIds.set(current);
  }

  isExpanded(id: string): boolean {
    return this.expandedIds().has(id);
  }
}
