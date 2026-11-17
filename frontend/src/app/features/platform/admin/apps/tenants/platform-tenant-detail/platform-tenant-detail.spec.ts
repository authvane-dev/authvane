import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformTenantDetailComponent } from './platform-tenant-detail.component';
import { PlatformTenantService, PlatformAppService } from '../../../../../../services/platform';
import { TenantManagementService } from '../../../../../../core/api/api/tenant-management.service';
import { TenantManagerManagementService } from '../../../../../../core/api/api/tenant-manager-management.service';
import { RoleManagementService } from '../../../../../../core/api/api/role-management.service';
import { UserManagementService } from '../../../../../../core/api/api/user-management.service';
import { PermissionCatalogManagementService } from '../../../../../../core/api/api/permission-catalog-management.service';
import { MeService } from '../../../../../../core/api/api/me.service';
import { AppManagementService } from '../../../../../../core/api/api/app-management.service';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { TenantResponseStatusEnum } from '../../../../../../core/api/model/tenant-response';

describe('PlatformTenantDetailComponent', () => {
  let component: PlatformTenantDetailComponent;
  let fixture: ComponentFixture<PlatformTenantDetailComponent>;
  let router: Router;

  let mockTenantService: {
    getTenant: ReturnType<typeof vi.fn>;
    listRoles: ReturnType<typeof vi.fn>;
    updateTenant: ReturnType<typeof vi.fn>;
    disableTenant: ReturnType<typeof vi.fn>;
    enableTenant: ReturnType<typeof vi.fn>;
    deleteTenant: ReturnType<typeof vi.fn>;
  };

  let mockTenantManagerService: {
    listTenantManagers: ReturnType<typeof vi.fn>;
    assignOrInviteTenantManager: ReturnType<typeof vi.fn>;
    revokeTenantManager: ReturnType<typeof vi.fn>;
  };

  let mockRoleService: {
    listRoles: ReturnType<typeof vi.fn>;
    getRole: ReturnType<typeof vi.fn>;
    createRole: ReturnType<typeof vi.fn>;
    updateRole: ReturnType<typeof vi.fn>;
    deleteRole: ReturnType<typeof vi.fn>;
    assignPermission: ReturnType<typeof vi.fn>;
    revokePermission: ReturnType<typeof vi.fn>;
  };

  let mockAppService: {
    getApp: ReturnType<typeof vi.fn>;
  };

  const mockTenant = {
    id: 't-123',
    appId: 'app-456',
    name: 'Enterprise Inc',
    slug: 'enterprise-inc',
    status: TenantResponseStatusEnum.Inactive,
    selfRegistrationEnabled: true,
    defaultRoleId: undefined,
    userCount: 10,
  };

  const mockRoles = [
    {
      id: 'role-tm',
      appId: 'app-456',
      tenantId: 't-123',
      name: 'TENANT_MANAGER',
      builtIn: true,
    },
    {
      id: 'role-viewer',
      appId: 'app-456',
      tenantId: 't-123',
      name: 'Viewer',
      builtIn: false,
    },
  ];

  const mockTenantManagers = [
    {
      userId: 'user-tm-1',
      email: 'tm1@tenant.com',
      firstName: 'Alice',
      lastName: 'Manager',
      status: 'ACTIVE' as const,
      assignedAt: '2026-11-16T12:00:00Z',
    },
  ];

  beforeEach(async () => {
    mockTenantService = {
      getTenant: vi.fn().mockReturnValue(of(mockTenant)),
      listRoles: vi.fn().mockReturnValue(of(mockRoles)),
      updateTenant: vi.fn(),
      disableTenant: vi.fn(),
      enableTenant: vi.fn(),
      deleteTenant: vi.fn(),
    };

    mockTenantManagerService = {
      listTenantManagers: vi.fn().mockReturnValue(of(mockTenantManagers)),
      assignOrInviteTenantManager: vi.fn(),
      revokeTenantManager: vi.fn(),
    };

    mockRoleService = {
      listRoles: vi.fn().mockReturnValue(of(mockRoles)),
      getRole: vi.fn().mockReturnValue(of(mockRoles[0])),
      createRole: vi.fn(),
      updateRole: vi.fn(),
      deleteRole: vi.fn(),
      assignPermission: vi.fn(),
      revokePermission: vi.fn(),
    };

    mockAppService = {
      getApp: vi.fn().mockReturnValue(of({ id: 'app-456', name: 'Main App' })),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformTenantDetailComponent],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: {
                get: (key: string) => {
                  if (key === 'appId') return 'app-456';
                  if (key === 'tenantId') return 't-123';
                  return null;
                },
              },
            },
          },
        },
        {
          provide: PlatformTenantService,
          useValue: {
            ...mockTenantService,
            ...mockTenantManagerService,
            listRoles: mockRoleService.listRoles,
          },
        },
        { provide: PlatformAppService, useValue: mockAppService },
        { provide: TenantManagementService, useValue: mockTenantService },
        { provide: TenantManagerManagementService, useValue: mockTenantManagerService },
        { provide: RoleManagementService, useValue: mockRoleService },
        {
          provide: UserManagementService,
          useValue: {
            listUsers: vi
              .fn()
              .mockReturnValue(of({ content: [], totalPages: 0, totalElements: 0 })),
            getUser: vi.fn(),
            inviteUser: vi.fn(),
            updateUser: vi.fn(),
            disableUser: vi.fn(),
            enableUser: vi.fn(),
            deleteUser: vi.fn(),
            assignRole: vi.fn(),
            revokeRole: vi.fn(),
            resendInvitation: vi.fn(),
          },
        },
        {
          provide: PermissionCatalogManagementService,
          useValue: {
            listPermissions: vi.fn().mockReturnValue(of([])),
          },
        },
        {
          provide: MeService,
          useValue: {
            me: vi
              .fn()
              .mockReturnValue(of({ appId: 'app-456', tenantId: 't-123', isTenantManager: false })),
          },
        },
        { provide: AppManagementService, useValue: mockAppService },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate');

    fixture = TestBed.createComponent(PlatformTenantDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should initialize and load tenant, app, and selectable roles', () => {
    expect(mockAppService.getApp).toHaveBeenCalledWith('app-456');
    expect(mockTenantService.getTenant).toHaveBeenCalledWith('app-456', 't-123');
    expect(mockRoleService.listRoles).toHaveBeenCalledWith('app-456', 't-123');

    expect(component.tenant()?.name).toBe('Enterprise Inc');
    // TENANT_MANAGER role must be filtered out of selectable roles
    expect(component.selectableRoles().length).toBe(1);
    expect(component.selectableRoles()[0].name).toBe('Viewer');
  });

  it('should save tenant settings with updated name and default role', () => {
    component.settingsForm.controls.name.setValue('Enterprise Corp');
    component.settingsForm.controls.defaultRoleId.setValue('role-viewer');

    mockTenantService.updateTenant.mockReturnValue(
      of({
        ...mockTenant,
        name: 'Enterprise Corp',
        defaultRoleId: 'role-viewer',
      }),
    );

    component.onSaveSettings();

    expect(mockTenantService.updateTenant).toHaveBeenCalledWith('app-456', 't-123', {
      name: 'Enterprise Corp',
      selfRegistrationEnabled: true,
      defaultRoleId: 'role-viewer',
    });
  });

  it('should enable inactive tenant', () => {
    mockTenantService.enableTenant.mockReturnValue(of(null));
    component.onEnable();

    expect(mockTenantService.enableTenant).toHaveBeenCalledWith('app-456', 't-123');
  });

  it('should require typing matching slug before allowing permanent delete of inactive tenant', () => {
    component.openDeleteModal();
    expect(component.showDeleteModal()).toBe(true);

    mockTenantService.deleteTenant.mockReturnValue(of(null));

    // Wrong slug -> cannot delete
    component.confirmSlugInput = 'wrong-slug';
    component.onConfirmDelete();
    expect(mockTenantService.deleteTenant).not.toHaveBeenCalled();

    // Correct slug -> deletes and navigates
    component.confirmSlugInput = 'enterprise-inc';
    component.onConfirmDelete();

    expect(mockTenantService.deleteTenant).toHaveBeenCalledWith('app-456', 't-123');
    expect(router.navigate).toHaveBeenCalledWith(['/admin/apps', 'app-456']);
  });

  it('should load tenant managers when switching to tenant-managers tab', () => {
    component.onSelectTenantManagersTab();

    expect(component.activeTab()).toBe('tenant-managers');
    expect(mockTenantManagerService.listTenantManagers).toHaveBeenCalledWith('app-456', 't-123');
    expect(component.tenantManagers().length).toBe(1);
    expect(component.tenantManagers()[0].email).toBe('tm1@tenant.com');
  });

  it('should invite new tenant manager through dialog', () => {
    component.openInviteModal();
    expect(component.showInviteModal()).toBe(true);

    component.inviteForm.controls.email.setValue('new-admin@tenant.com');
    component.inviteForm.controls.firstName.setValue('Bob');
    component.inviteForm.controls.lastName.setValue('Smith');

    mockTenantManagerService.assignOrInviteTenantManager.mockReturnValue(
      of({
        userId: 'user-tm-2',
        email: 'new-admin@tenant.com',
        status: 'INVITED',
      }),
    );

    component.onConfirmInvite();

    expect(mockTenantManagerService.assignOrInviteTenantManager).toHaveBeenCalledWith(
      'app-456',
      't-123',
      {
        email: 'new-admin@tenant.com',
        firstName: 'Bob',
        lastName: 'Smith',
      },
    );
    expect(component.showInviteModal()).toBe(false);
  });

  it('should open confirmation dialog and revoke tenant manager privileges preserving user', () => {
    const manager = mockTenantManagers[0];
    component.openRevokeModal(manager as any);

    expect(component.showRevokeModal()).toBe(true);
    expect(component.managerToRevoke()).toEqual(manager);

    mockTenantManagerService.revokeTenantManager.mockReturnValue(of(null));

    component.onConfirmRevoke();

    expect(mockTenantManagerService.revokeTenantManager).toHaveBeenCalledWith(
      'app-456',
      't-123',
      'user-tm-1',
    );
    expect(component.showRevokeModal()).toBe(false);
  });
});
