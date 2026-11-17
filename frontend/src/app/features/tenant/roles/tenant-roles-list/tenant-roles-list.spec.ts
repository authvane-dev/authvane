import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantRolesListComponent } from './tenant-roles-list.component';
import { RoleManagementService } from '../../../../core/api/api/role-management.service';
import { PermissionCatalogManagementService } from '../../../../core/api/api/permission-catalog-management.service';
import { MeService } from '../../../../core/api/api/me.service';
import { RoleResponse } from '../../../../core/api/model/role-response';
import {
  PermissionResponse,
  PermissionResponseStatusEnum,
} from '../../../../core/api/model/permission-response';

describe('TenantRolesListComponent', () => {
  let component: TenantRolesListComponent;
  let fixture: ComponentFixture<TenantRolesListComponent>;

  let mockRoleService: {
    listRoles: ReturnType<typeof vi.fn>;
    getRole: ReturnType<typeof vi.fn>;
    createRole: ReturnType<typeof vi.fn>;
    updateRole: ReturnType<typeof vi.fn>;
    deleteRole: ReturnType<typeof vi.fn>;
    assignPermission: ReturnType<typeof vi.fn>;
    revokePermission: ReturnType<typeof vi.fn>;
  };

  let mockPermissionService: {
    listPermissions: ReturnType<typeof vi.fn>;
  };

  let mockMeService: {
    me: ReturnType<typeof vi.fn>;
  };

  const mockRoles: RoleResponse[] = [
    {
      id: 'role-1',
      appId: 'app-1',
      tenantId: 't-1',
      name: 'MEMBER',
      builtIn: false,
      userCount: 2,
      permissionCount: 1,
    },
    {
      id: 'role-tm',
      appId: 'app-1',
      tenantId: 't-1',
      name: 'TENANT_MANAGER',
      builtIn: true,
      userCount: 1,
      permissionCount: 5,
    },
  ];

  const mockCatalogPermissions: PermissionResponse[] = [
    {
      id: 'perm-1',
      appId: 'app-1',
      name: 'users.read',
      groupName: 'Users',
      status: PermissionResponseStatusEnum.Active,
    },
    {
      id: 'perm-2',
      appId: 'app-1',
      name: 'users.write',
      groupName: 'Users',
      status: PermissionResponseStatusEnum.Active,
    },
    {
      id: 'perm-dep',
      appId: 'app-1',
      name: 'legacy.view',
      groupName: 'Legacy',
      status: PermissionResponseStatusEnum.Deprecated,
    },
  ];

  beforeEach(async () => {
    mockRoleService = {
      listRoles: vi.fn().mockReturnValue(of(mockRoles)),
      getRole: vi.fn().mockReturnValue(
        of({
          ...mockRoles[0],
          permissions: [{ id: 'perm-1', name: 'users.read', groupName: 'Users' }],
        }),
      ),
      createRole: vi.fn(),
      updateRole: vi.fn(),
      deleteRole: vi.fn().mockReturnValue(of(undefined)),
      assignPermission: vi.fn().mockReturnValue(of(undefined)),
      revokePermission: vi.fn().mockReturnValue(of(undefined)),
    };

    mockPermissionService = {
      listPermissions: vi.fn().mockReturnValue(of(mockCatalogPermissions)),
    };

    mockMeService = {
      me: vi.fn().mockReturnValue(
        of({
          appId: 'app-1',
          tenantId: 't-1',
          isTenantManager: true,
        }),
      ),
    };

    await TestBed.configureTestingModule({
      imports: [TenantRolesListComponent],
      providers: [
        provideRouter([]),
        { provide: RoleManagementService, useValue: mockRoleService },
        { provide: PermissionCatalogManagementService, useValue: mockPermissionService },
        { provide: MeService, useValue: mockMeService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantRolesListComponent);
    component = fixture.componentInstance;
    component.appIdInput = 'app-1';
    component.tenantIdInput = 't-1';
    fixture.detectChanges();
  });

  it('should initialize and load roles', () => {
    expect(mockRoleService.listRoles).toHaveBeenCalledWith('app-1', 't-1');
    expect(component.roles().length).toBe(2);
  });

  it('should open create role modal and edit role modal', () => {
    component.openCreateModal();
    expect(component.showRoleModal()).toBe(true);
    expect(component.selectedRoleForEdit()).toBeNull();

    component.openEditModal(mockRoles[0]);
    expect(component.showRoleModal()).toBe(true);
    expect(component.selectedRoleForEdit()).toEqual(mockRoles[0]);
  });

  it('should open permissions modal, load catalog, and assign permission', () => {
    component.openPermissionsModal(mockRoles[0]);
    expect(mockRoleService.getRole).toHaveBeenCalledWith('app-1', 't-1', 'role-1');
    expect(mockPermissionService.listPermissions).toHaveBeenCalledWith('app-1');
    // Deprecated permissions should be filtered out
    expect(component.catalogPermissions().length).toBe(2);
    expect(component.selectedPermissionIds()).toEqual(['perm-1']);

    // Select second permission
    component.onPermissionSelectionChanged(['perm-1', 'perm-2']);
    expect(mockRoleService.assignPermission).toHaveBeenCalledWith(
      'app-1',
      't-1',
      'role-1',
      'perm-2',
    );
  });

  it('should revoke permission when deselected', () => {
    component.openPermissionsModal(mockRoles[0]);
    component.onPermissionSelectionChanged([]);
    expect(mockRoleService.revokePermission).toHaveBeenCalledWith(
      'app-1',
      't-1',
      'role-1',
      'perm-1',
    );
  });

  it('should delete custom role when confirmed', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    component.onDeleteRole(mockRoles[0]);
    expect(mockRoleService.deleteRole).toHaveBeenCalledWith('app-1', 't-1', 'role-1');
  });
});
