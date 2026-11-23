import { ComponentFixture, TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { PlatformTenantManagersComponent } from './platform-tenant-managers.component';
import { TenantDetailStore } from '../tenant-detail.store';
import { PlatformTenantService } from '../../../../../../services/platform';
import { ToastService } from '../../../../../../shared/ui';
import { TenantManagerResponse } from '../../../../../../core/api/model/models';

describe('PlatformTenantManagersComponent', () => {
  let component: PlatformTenantManagersComponent;
  let fixture: ComponentFixture<PlatformTenantManagersComponent>;
  let mockTenantService: {
    listTenantManagers: ReturnType<typeof vi.fn>;
    assignOrInviteTenantManager: ReturnType<typeof vi.fn>;
    revokeTenantManager: ReturnType<typeof vi.fn>;
  };
  let mockToast: { show: ReturnType<typeof vi.fn> };
  let mockStore: {
    appId: ReturnType<typeof signal<string>>;
    tenantId: ReturnType<typeof signal<string>>;
  };

  const mockManagers: TenantManagerResponse[] = [
    {
      userId: 'u-1',
      email: 'tm1@tenant.com',
      firstName: 'Alice',
      lastName: 'Manager',
      status: 'ACTIVE' as any,
      assignedAt: new Date().toISOString(),
    },
  ];

  beforeEach(async () => {
    mockTenantService = {
      listTenantManagers: vi.fn().mockReturnValue(
        of({
          content: mockManagers,
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      assignOrInviteTenantManager: vi.fn(),
      revokeTenantManager: vi.fn(),
    };
    mockToast = { show: vi.fn() };
    mockStore = {
      appId: signal('app-1'),
      tenantId: signal('t-1'),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformTenantManagersComponent],
      providers: [
        { provide: TenantDetailStore, useValue: mockStore },
        { provide: PlatformTenantService, useValue: mockTenantService },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformTenantManagersComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('1. should validate email format in invite form', () => {
    component.openInviteModal();
    component.inviteForm.setValue({
      email: 'invalid-email',
      firstName: 'Alice',
      lastName: 'Doe',
    });

    expect(component.inviteForm.valid).toBe(false);

    component.inviteForm.setValue({
      email: 'valid@example.com',
      firstName: 'Alice',
      lastName: 'Doe',
    });
    expect(component.inviteForm.valid).toBe(true);
  });

  it('2. should call revokeTenantManager on confirmation', () => {
    mockTenantService.revokeTenantManager.mockReturnValue(of(void 0));
    component.managerToRevoke.set(mockManagers[0]);

    component.onConfirmRevoke();

    expect(mockTenantService.revokeTenantManager).toHaveBeenCalledWith('app-1', 't-1', 'u-1');
    expect(mockToast.show).toHaveBeenCalledWith({
      variant: 'success',
      description: 'Tenant Manager role revoked.',
    });
  });

  it('3. should render table headers and actions menu', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Tenant managers');
    expect(compiled.textContent).toContain('Alice Manager');
    expect(compiled.textContent).toContain('tm1@tenant.com');
  });
});
