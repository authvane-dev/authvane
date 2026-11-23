import { ComponentFixture, TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { Router } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { PlatformTenantSettingsComponent } from './platform-tenant-settings.component';
import { TenantDetailStore } from '../tenant-detail.store';
import { PlatformTenantService } from '../../../../../../services/platform';
import { ToastService } from '../../../../../../shared/ui';
import { RoleResponse, TenantResponse } from '../../../../../../core/api/model/models';

describe('PlatformTenantSettingsComponent', () => {
  let component: PlatformTenantSettingsComponent;
  let fixture: ComponentFixture<PlatformTenantSettingsComponent>;
  let mockTenantService: {
    updateTenant: ReturnType<typeof vi.fn>;
    disableTenant: ReturnType<typeof vi.fn>;
    enableTenant: ReturnType<typeof vi.fn>;
    deleteTenant: ReturnType<typeof vi.fn>;
  };
  let mockRouter: { navigate: ReturnType<typeof vi.fn> };
  let mockToast: { show: ReturnType<typeof vi.fn> };

  let tenantSignal: ReturnType<typeof signal<TenantResponse | null>>;
  let rolesSignal: ReturnType<typeof signal<RoleResponse[]>>;
  let mockStore: {
    appId: ReturnType<typeof signal<string>>;
    tenantId: ReturnType<typeof signal<string>>;
    tenant: ReturnType<typeof signal<TenantResponse | null>>;
    roles: ReturnType<typeof signal<RoleResponse[]>>;
    setTenant: ReturnType<typeof vi.fn>;
    reloadTenant: ReturnType<typeof vi.fn>;
  };

  const initialTenant: TenantResponse = {
    id: 't-1',
    appId: 'app-1',
    name: 'Acme Corp',
    slug: 'acme-corp',
    status: 'ACTIVE' as any,
    selfRegistrationEnabled: true,
    defaultRoleId: undefined,
  };

  const initialRoles: RoleResponse[] = [
    { id: 'r1', name: 'TENANT_MANAGER', builtIn: true },
    { id: 'r2', name: 'Member', builtIn: false },
    { id: 'r3', name: 'Admin', builtIn: false },
  ];

  beforeEach(async () => {
    mockTenantService = {
      updateTenant: vi.fn(),
      disableTenant: vi.fn(),
      enableTenant: vi.fn(),
      deleteTenant: vi.fn(),
    };
    mockRouter = { navigate: vi.fn() };
    mockToast = { show: vi.fn() };

    tenantSignal = signal<TenantResponse | null>(initialTenant);
    rolesSignal = signal<RoleResponse[]>(initialRoles);
    mockStore = {
      appId: signal('app-1'),
      tenantId: signal('t-1'),
      tenant: tenantSignal,
      roles: rolesSignal,
      setTenant: vi.fn(),
      reloadTenant: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformTenantSettingsComponent],
      providers: [
        { provide: TenantDetailStore, useValue: mockStore },
        { provide: PlatformTenantService, useValue: mockTenantService },
        { provide: Router, useValue: mockRouter },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformTenantSettingsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('1. should disable Delete tenant button when tenant is ACTIVE', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Disable tenant');
    expect(compiled.textContent).toContain('Delete tenant');
    expect(compiled.textContent).toContain('Disable the tenant before deleting it.');

    const deleteBtn = Array.from(compiled.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Delete tenant'),
    );
    expect(deleteBtn?.disabled).toBe(true);
  });

  it('2. should enable Delete tenant button when tenant is INACTIVE and allow delete', () => {
    tenantSignal.set({ ...initialTenant, status: 'INACTIVE' as any });
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Delete tenant');
    expect(compiled.textContent).toContain('Enable tenant');

    const deleteBtn = Array.from(compiled.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Delete tenant'),
    );
    expect(deleteBtn?.disabled).toBe(false);

    mockTenantService.deleteTenant.mockReturnValue(of(void 0));
    component.onDelete();

    expect(mockTenantService.deleteTenant).toHaveBeenCalledWith('app-1', 't-1');
    expect(mockRouter.navigate).toHaveBeenCalledWith(['/admin/apps', 'app-1', 'tenants']);
  });

  it('3. selectableRoles should exclude built-in roles', () => {
    expect(component.selectableRoles.length).toBe(2);
    expect(component.selectableRoles.some((r) => r.builtIn)).toBe(false);
  });
});
