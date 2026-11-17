import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { PlatformAuditEventsListComponent } from './platform-audit-events-list.component';
import { PlatformAuditService, PlatformTenantService } from '../../../../../services/platform';
import {
  PagedResponseAuditEventResponse,
  PagedResponseTenantSummaryResponse,
  TenantSummaryResponseStatusEnum,
} from '../../../../../core/api/model/models';

describe('PlatformAuditEventsListComponent', () => {
  let component: PlatformAuditEventsListComponent;
  let fixture: ComponentFixture<PlatformAuditEventsListComponent>;
  let mockAuditService: {
    listAuditEvents: ReturnType<typeof vi.fn>;
  };
  let mockTenantService: {
    listTenants: ReturnType<typeof vi.fn>;
  };

  const sampleTenants: PagedResponseTenantSummaryResponse = {
    content: [
      {
        id: 'tenant-12345678-abcd',
        appId: 'app-123',
        name: 'Acme Corp',
        slug: 'acme',
        status: TenantSummaryResponseStatusEnum.Active,
        createdAt: '2026-11-01T00:00:00Z',
      },
    ],
    page: 0,
    size: 200,
    totalElements: 1,
    totalPages: 1,
  };

  const sampleResponse: PagedResponseAuditEventResponse = {
    content: [
      {
        id: 'event-1',
        appId: 'app-123',
        tenantId: 'tenant-12345678-abcd',
        actor: 'user-789',
        eventType: 'ROLE_CREATED',
        targetType: 'ROLE',
        targetId: 'role-101',
        details: { roleName: 'TEST_ROLE' },
        createdAt: '2026-11-17T10:00:00Z',
      },
    ],
    page: 0,
    size: 200,
    totalElements: 1,
    totalPages: 1,
  };

  beforeEach(async () => {
    mockAuditService = {
      listAuditEvents: vi.fn().mockReturnValue(of(sampleResponse)),
    };
    mockTenantService = {
      listTenants: vi.fn().mockReturnValue(of(sampleTenants)),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformAuditEventsListComponent],
      providers: [
        { provide: PlatformAuditService, useValue: mockAuditService },
        { provide: PlatformTenantService, useValue: mockTenantService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAuditEventsListComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appId', 'app-123');
  });

  it('should initialize, load tenants and audit events', () => {
    fixture.detectChanges();

    expect(mockTenantService.listTenants).toHaveBeenCalledWith('app-123', {
      page: 0,
      size: 200,
    });
    expect(mockAuditService.listAuditEvents).toHaveBeenCalledWith(
      'app-123',
      { page: 0, size: 20, sort: ['createdAt,desc'] },
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
    );

    expect(component.tenants().length).toBe(1);
    expect(component.events().length).toBe(1);
    expect(component.totalElements()).toBe(1);
  });

  // Test 1: Kiracı ve olay tipi seçildiğinde listAuditEvents doğru tenantId ve eventType parametreleriyle çağrılır
  it('should call listAuditEvents with correct tenantId and eventType parameters when selected', () => {
    fixture.detectChanges();
    mockAuditService.listAuditEvents.mockClear();

    component.filterForm.patchValue({
      tenantId: 'tenant-12345678-abcd',
      eventType: 'ROLE_CREATED',
    });

    component.applyFilters();

    expect(mockAuditService.listAuditEvents).toHaveBeenCalledWith(
      'app-123',
      { page: 0, size: 20, sort: ['createdAt,desc'] },
      'tenant-12345678-abcd',
      'ROLE_CREATED',
      undefined,
      undefined,
      undefined,
    );
  });

  // Test 2: Tarih aralığı girildiğinde from ve to parametreleri ISO 8601 biçiminde gönderilir
  it('should send from and to parameters in ISO 8601 format when date range is entered', () => {
    fixture.detectChanges();
    mockAuditService.listAuditEvents.mockClear();

    component.filterForm.patchValue({
      from: '2026-11-01T12:00',
      to: '2026-11-17T18:30',
    });

    component.applyFilters();

    expect(mockAuditService.listAuditEvents).toHaveBeenCalledWith(
      'app-123',
      { page: 0, size: 20, sort: ['createdAt,desc'] },
      undefined,
      undefined,
      undefined,
      new Date('2026-11-01T12:00').toISOString(),
      new Date('2026-11-17T18:30').toISOString(),
    );
  });

  // Test 3: tenantLabel bilinen kiracı için adı, bilinmeyen kiracı için kimliğin ilk 8 karakterini, boş için — döner
  it('should return tenant name for known tenant, first 8 characters for unknown tenant, and — when empty', () => {
    fixture.detectChanges();

    expect(component.tenantLabel('tenant-12345678-abcd')).toBe('Acme Corp');
    expect(component.tenantLabel('unknown-uuid-12345')).toBe('unknown-');
    expect(component.tenantLabel('short')).toBe('short');
    expect(component.tenantLabel(undefined)).toBe('—');
    expect(component.tenantLabel('')).toBe('—');
  });

  it('should set errorMessage on load error', () => {
    mockAuditService.listAuditEvents.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 403,
            error: { code: 'forbidden' },
          }),
      ),
    );

    component.loadEvents();

    expect(component.errorMessage()).toBe('You do not have permission to perform this action.');
    expect(component.events()).toEqual([]);
  });

  it('should reset filters and reload with undefined query parameters', () => {
    fixture.detectChanges();
    component.filterForm.patchValue({
      eventType: 'CLIENT_CREATED',
      tenantId: 'tenant-12345678-abcd',
    });

    mockAuditService.listAuditEvents.mockClear();
    component.resetFilters();

    expect(component.filterForm.value.eventType).toBe('');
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
