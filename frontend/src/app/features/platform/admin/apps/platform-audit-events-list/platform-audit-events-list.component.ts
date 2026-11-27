import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { DatePipe, JsonPipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { toSignal } from '@angular/core/rxjs-interop';
import {
  LucideChevronDown as ChevronDown,
  LucideDynamicIcon,
  LucideRefreshCw as RefreshCw,
  LucideSlidersHorizontal as SlidersHorizontal,
} from '@lucide/angular';
import { PlatformAuditService, PlatformTenantService } from '../../../../../services/platform';
import {
  AuditEventResponse,
  Pageable,
  TenantSummaryResponse,
} from '../../../../../core/api/model/models';
import { AUDIT_EVENT_TYPES } from './audit-event-types';
import { problemMessage } from '../../../../../core/errors/problem-message';
import {
  ButtonDirective,
  InputDirective,
  LabelDirective,
  BadgeDirective,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  FormFieldComponent,
  PaginationComponent,
  SelectComponent,
  DialogComponent,
  CopyButtonComponent,
} from '../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../shared/layout';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../shared/components/state';

@Component({
  selector: 'app-platform-audit-events-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    DatePipe,
    JsonPipe,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    BadgeDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    FormFieldComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    SelectComponent,
    DialogComponent,
    CopyButtonComponent,
    SectionHeaderComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-audit-events-list.component.html',
})
export class PlatformAuditEventsListComponent {
  readonly appId = input.required<string>();

  private readonly fb = inject(FormBuilder);
  private readonly platformAuditService = inject(PlatformAuditService);
  private readonly platformTenantService = inject(PlatformTenantService);

  protected readonly RefreshCw = RefreshCw;
  protected readonly SlidersHorizontal = SlidersHorizontal;
  protected readonly ChevronDown = ChevronDown;

  readonly eventTypes = AUDIT_EVENT_TYPES;
  readonly tenants = signal<TenantSummaryResponse[]>([]);
  readonly events = signal<AuditEventResponse[]>([]);
  readonly loading = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);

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

  private readonly filterValues = toSignal(this.filterForm.valueChanges, {
    initialValue: this.filterForm.value,
  });
  protected readonly filtersOpen = signal(false);
  protected readonly activeFilters = computed(() => {
    const value = this.filterValues();
    const chips: string[] = [];
    if (value.eventType) chips.push(`Event: ${value.eventType}`);
    if (value.actor) chips.push(`Actor: ${value.actor}`);
    if (value.tenantId) chips.push(`Tenant: ${this.tenantLabel(value.tenantId)}`);
    if (value.from) chips.push(`From: ${value.from.replace('T', ' ')}`);
    if (value.to) chips.push(`To: ${value.to.replace('T', ' ')}`);
    return chips;
  });

  protected actorLabel(actor: string | null | undefined): string {
    if (!actor) return '—';
    return actor === 'SYSTEM' ? 'System' : actor;
  }

  protected applyFiltersFromSheet(): void {
    this.filtersOpen.set(false);
    this.applyFilters();
  }

  constructor() {
    effect(() => {
      const id = this.appId();
      if (id) {
        this.platformTenantService.listTenants(id, { page: 0, size: 200 }).subscribe({
          next: (res) => this.tenants.set(res.content || []),
          error: () => this.tenants.set([]),
        });
        this.loadEvents();
      }
    });
  }

  loadEvents(): void {
    const id = this.appId();
    if (!id) return;

    this.loading.set(true);
    this.errorMessage.set(null);

    const formValues = this.filterForm.value;
    const pageable: Pageable = {
      page: this.currentPage(),
      size: this.pageSize(),
      sort: ['createdAt,desc'],
    };

    const tenantId = formValues.tenantId?.trim() || undefined;
    const eventType = formValues.eventType?.trim() || undefined;
    const actor = formValues.actor?.trim() || undefined;
    const from = formValues.from ? new Date(formValues.from).toISOString() : undefined;
    const to = formValues.to ? new Date(formValues.to).toISOString() : undefined;

    this.platformAuditService
      .listAuditEvents(id, pageable, tenantId, eventType, actor, from, to)
      .subscribe({
        next: (page) => {
          this.events.set(page.content || []);
          this.totalPages.set(page.totalPages || 0);
          this.totalElements.set(page.totalElements || 0);
          this.loading.set(false);
        },
        error: (err) => {
          this.events.set([]);
          this.errorMessage.set(problemMessage(err, "Couldn't load audit events."));
          this.loading.set(false);
        },
      });
  }

  tenantLabel(tenantId: string | undefined): string {
    if (!tenantId) return '—';
    const found = this.tenants().find((t) => t.id === tenantId);
    if (found?.name) return found.name;
    return tenantId.length > 8 ? tenantId.slice(0, 8) : tenantId;
  }

  targetLabel(item: AuditEventResponse): string {
    const type = item.targetType;
    const id = item.targetId
      ? item.targetId.length > 8
        ? item.targetId.slice(0, 8)
        : item.targetId
      : '';
    if (type && id) return `${type}:${id}`;
    if (type) return type;
    if (id) return id;
    return '—';
  }

  applyFilters(): void {
    this.currentPage.set(0);
    this.loadEvents();
  }

  resetFilters(): void {
    this.filterForm.reset({
      eventType: '',
      actor: '',
      tenantId: '',
      from: '',
      to: '',
    });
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
