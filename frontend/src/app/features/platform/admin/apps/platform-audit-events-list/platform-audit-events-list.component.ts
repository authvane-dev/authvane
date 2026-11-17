import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { AuditEventsManagementService } from '../../../../../core/api/api/audit-events-management.service';
import { AuditEventResponse } from '../../../../../core/api/model/audit-event-response';

@Component({
  selector: 'app-platform-audit-events-list',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './platform-audit-events-list.component.html',
  styleUrl: './platform-audit-events-list.component.css',
})
export class PlatformAuditEventsListComponent implements OnInit {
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
    to: [''],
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
      sort: ['createdAt,desc'],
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
        },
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
