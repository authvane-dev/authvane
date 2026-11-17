import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { PlatformAuditEventsListComponent } from './platform-audit-events-list.component';
import { AuditEventsManagementService } from '../../../../../core/api/api/audit-events-management.service';
import { PagedResponseAuditEventResponse } from '../../../../../core/api/model/paged-response-audit-event-response';

describe('PlatformAuditEventsListComponent', () => {
  let component: PlatformAuditEventsListComponent;
  let fixture: ComponentFixture<PlatformAuditEventsListComponent>;
  let mockAuditService: {
    listAuditEvents: ReturnType<typeof vi.fn>;
  };

  const sampleResponse: PagedResponseAuditEventResponse = {
    content: [
      {
        id: 'event-1',
        appId: 'app-123',
        tenantId: 'tenant-456',
        actor: 'user-789',
        eventType: 'ROLE_CREATED',
        targetType: 'ROLE',
        targetId: 'role-101',
        details: { roleName: 'TEST_ROLE' },
        createdAt: '2026-11-17T10:00:00Z',
      },
    ],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
  };

  beforeEach(async () => {
    mockAuditService = {
      listAuditEvents: vi.fn().mockReturnValue(of(sampleResponse)),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformAuditEventsListComponent],
      providers: [{ provide: AuditEventsManagementService, useValue: mockAuditService }],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAuditEventsListComponent);
    component = fixture.componentInstance;
    component.appId = 'app-123';
  });

  it('should initialize and load audit events on ngOnInit', () => {
    fixture.detectChanges();

    expect(mockAuditService.listAuditEvents).toHaveBeenCalledWith(
      'app-123',
      { page: 0, size: 20, sort: ['createdAt,desc'] },
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
    );

    expect(component.events().length).toBe(1);
    expect(component.totalElements()).toBe(1);
  });

  it('should apply filters and pass correct query parameters to listAuditEvents', () => {
    fixture.detectChanges();
    mockAuditService.listAuditEvents.mockClear();

    component.filterForm.patchValue({
      eventType: 'ROLE_CREATED',
      actor: 'admin@example.com',
      tenantId: 'tenant-999',
      from: '2026-11-01T00:00',
      to: '2026-11-17T23:59',
    });

    component.applyFilters();

    expect(mockAuditService.listAuditEvents).toHaveBeenCalledWith(
      'app-123',
      { page: 0, size: 20, sort: ['createdAt,desc'] },
      'tenant-999',
      'ROLE_CREATED',
      'admin@example.com',
      new Date('2026-11-01T00:00').toISOString(),
      new Date('2026-11-17T23:59').toISOString(),
    );
  });

  it('should reset filters and reload with undefined query parameters', () => {
    fixture.detectChanges();
    component.filterForm.patchValue({
      eventType: 'CLIENT_CREATED',
      tenantId: 't-1',
    });

    mockAuditService.listAuditEvents.mockClear();
    component.resetFilters();

    expect(component.filterForm.value.eventType).toBeNull();
    expect(mockAuditService.listAuditEvents).toHaveBeenCalledWith(
      'app-123',
      { page: 0, size: 20, sort: ['createdAt,desc'] },
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
    );
  });

  it('should toggle event expansion', () => {
    fixture.detectChanges();

    expect(component.isExpanded('event-1')).toBe(false);
    component.toggleExpand('event-1');
    expect(component.isExpanded('event-1')).toBe(true);
    component.toggleExpand('event-1');
    expect(component.isExpanded('event-1')).toBe(false);
  });

  it('should paginate to next page', () => {
    mockAuditService.listAuditEvents.mockReturnValue(
      of({
        ...sampleResponse,
        totalPages: 3,
        totalElements: 50,
      }),
    );

    fixture.detectChanges();
    mockAuditService.listAuditEvents.mockClear();

    component.goToPage(1);

    expect(component.currentPage()).toBe(1);
    expect(mockAuditService.listAuditEvents).toHaveBeenCalledWith(
      'app-123',
      { page: 1, size: 20, sort: ['createdAt,desc'] },
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
    );
  });
});
