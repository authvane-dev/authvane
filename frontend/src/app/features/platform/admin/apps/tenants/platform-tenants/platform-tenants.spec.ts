import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformTenantsComponent } from './platform-tenants.component';
import { PlatformTenantService } from '../../../../../../services/platform';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { provideRouter } from '@angular/router';
import { TenantSummaryResponseStatusEnum } from '../../../../../../core/api/model/models';

describe('PlatformTenantsComponent', () => {
  let component: PlatformTenantsComponent;
  let fixture: ComponentFixture<PlatformTenantsComponent>;

  let mockTenantService: {
    listTenants: ReturnType<typeof vi.fn>;
    createTenant: ReturnType<typeof vi.fn>;
    disableTenant: ReturnType<typeof vi.fn>;
    enableTenant: ReturnType<typeof vi.fn>;
  };

  const mockTenantsPage = {
    content: [
      {
        id: 't-1',
        appId: 'app-1',
        name: 'Acme Corp',
        slug: 'acme-corp',
        status: TenantSummaryResponseStatusEnum.Active,
        selfRegistrationEnabled: true,
        userCount: 5,
        createdAt: '2026-01-01T00:00:00Z',
      },
    ],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
    first: true,
    last: true,
  };

  beforeEach(async () => {
    mockTenantService = {
      listTenants: vi.fn().mockReturnValue(of(mockTenantsPage)),
      createTenant: vi.fn(),
      disableTenant: vi.fn(),
      enableTenant: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformTenantsComponent],
      providers: [
        provideRouter([]),
        { provide: PlatformTenantService, useValue: mockTenantService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformTenantsComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.detectChanges();
  });

  it('should initialize and load tenants', () => {
    expect(mockTenantService.listTenants).toHaveBeenCalledWith(
      'app-1',
      { page: 0, size: 20 },
      undefined,
    );
    expect(component.tenants().length).toBe(1);
    expect(component.tenants()[0].name).toBe('Acme Corp');
    expect(component.totalElements()).toBe(1);
  });

  it('should auto-generate slug from name in create modal', () => {
    component.openCreateModal();
    expect(component.showCreateModal()).toBe(true);

    component.createTenantForm.controls.name.setValue('Global Solutions & Tech');
    component.onNameInput();

    expect(component.createTenantForm.controls.slug.value).toBe('global-solutions-tech');
  });

  it('should submit new tenant and reload list', () => {
    component.openCreateModal();
    component.createTenantForm.controls.name.setValue('New Tech');
    component.createTenantForm.controls.slug.setValue('new-tech');
    component.createTenantForm.controls.selfRegistrationEnabled.setValue(true);

    mockTenantService.createTenant.mockReturnValue(
      of({
        id: 't-2',
        appId: 'app-1',
        name: 'New Tech',
        slug: 'new-tech',
      }),
    );

    component.onCreateSubmit();

    expect(mockTenantService.createTenant).toHaveBeenCalledWith('app-1', {
      name: 'New Tech',
      slug: 'new-tech',
      selfRegistrationEnabled: true,
    });
    expect(component.showCreateModal()).toBe(false);
  });

  it('should toggle tenant status on disable or enable', () => {
    mockTenantService.disableTenant.mockReturnValue(of(null));

    const activeTenant = mockTenantsPage.content[0];
    component.toggleTenantStatus(activeTenant);

    expect(mockTenantService.disableTenant).toHaveBeenCalledWith('app-1', 't-1');
  });

  it('ACTIVE tenant action list includes Disable, INACTIVE tenant action list includes Enable', () => {
    const activeActions = (component as any).tenantActions(mockTenantsPage.content[0]);
    expect(activeActions.some((a: any) => a.label === 'Disable')).toBe(true);

    const inactiveTenant = {
      ...mockTenantsPage.content[0],
      status: TenantSummaryResponseStatusEnum.Inactive,
    };
    const inactiveActions = (component as any).tenantActions(inactiveTenant);
    expect(inactiveActions.some((a: any) => a.label === 'Enable')).toBe(true);
  });
});
