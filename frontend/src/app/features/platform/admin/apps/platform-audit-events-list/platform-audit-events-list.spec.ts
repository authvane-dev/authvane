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

  it('actorLabel("SYSTEM") returns "System"', () => {
    expect((component as any).actorLabel('SYSTEM')).toBe('System');
    expect((component as any).actorLabel('user@example.com')).toBe('user@example.com');
    expect((component as any).actorLabel(null)).toBe('—');
  });

  it('when eventType and tenantId are populated, activeFilters returns two items and tenant chip includes tenant name', () => {
    fixture.detectChanges();

    component.filterForm.patchValue({
      eventType: 'ROLE_CREATED',
      tenantId: 'tenant-12345678-abcd',
    });

    const chips = (component as any).activeFilters();
    expect(chips.length).toBe(2);
    expect(chips).toContain('Event: ROLE_CREATED');
    expect(chips).toContain('Tenant: Acme Corp');
  });

  it('should toggle expand state when row is clicked', () => {
    fixture.detectChanges();

    expect(component.isExpanded('event-1')).toBe(false);

    component.toggleExpand('event-1');
    expect(component.isExpanded('event-1')).toBe(true);

    component.toggleExpand('event-1');
    expect(component.isExpanded('event-1')).toBe(false);
  });
});
