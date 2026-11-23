import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantRolesListComponent } from './tenant-roles-list.component';
import { TenantRoleService } from '../../../../services/tenant';
import { MeService } from '../../../../core/api/api/api';
import {
  PermissionResponse,
  PermissionResponseStatusEnum,
  RoleResponse,
} from '../../../../core/api/model/models';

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
      name: 'Custom Role',
      description: 'A custom role',
      builtIn: false,
      userCount: 3,
      permissionCount: 2,
    },
    {
      id: 'role-built-in',
      appId: 'app-1',
      tenantId: 't-1',
      name: 'TENANT_MANAGER',
      description: 'Built-in manager role',
      builtIn: true,
      userCount: 1,
      permissionCount: 5,
    },
  ];

  const mockPermissions: PermissionResponse[] = [
    {
      id: 'perm-1',
      name: 'documents:read',
      groupName: 'Documents',
      status: PermissionResponseStatusEnum.Active,
    },
    {
      id: 'perm-2',
      name: 'documents:write',
      groupName: 'Documents',
      status: PermissionResponseStatusEnum.Active,
    },
    {
      id: 'perm-deprecated',
      name: 'documents:delete',
      groupName: 'Documents',
      status: PermissionResponseStatusEnum.Deprecated,
    },
  ];

  beforeEach(async () => {
    mockRoleService = {
      listRoles: vi.fn().mockReturnValue(
        of({
          content: mockRoles,
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      getRole: vi.fn().mockReturnValue(
        of({
          ...mockRoles[0],
          permissions: [mockPermissions[0]],
        }),
      ),
      createRole: vi.fn().mockReturnValue(of(mockRoles[0])),
      updateRole: vi.fn().mockReturnValue(of(mockRoles[0])),
      deleteRole: vi.fn().mockReturnValue(of(undefined)),
      assignPermission: vi.fn().mockReturnValue(of(undefined)),
      revokePermission: vi.fn().mockReturnValue(of(undefined)),
    };

    mockPermissionService = {
      listPermissions: vi.fn().mockReturnValue(of(mockPermissions)),
    };

    mockMeService = {
      me: vi.fn().mockReturnValue(
        of({
          id: 'current-user-id',
          email: 'tm@test.com',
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
        {
          provide: TenantRoleService,
          useValue: {
            ...mockRoleService,
            listAllAppPermissions: mockPermissionService.listPermissions,
            getMe: mockMeService.me,
          },
        },
        { provide: MeService, useValue: mockMeService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantRolesListComponent);
    component = fixture.componentInstance;
  });

  it('1. should initialize and load roles with route inputs', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    expect(mockRoleService.listRoles).toHaveBeenCalledWith('app-1', 't-1', { page: 0, size: 20 });
    expect(component.roles().length).toBe(2);
  });

  it('2. should open create role modal and edit role modal', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    component.openCreateModal();
    expect(component.showRoleModal()).toBe(true);
    expect(component.selectedRoleForEdit()).toBeNull();

    component.openEditModal(mockRoles[0]);
    expect(component.showRoleModal()).toBe(true);
    expect(component.selectedRoleForEdit()).toEqual(mockRoles[0]);
  });

  it('3. should open permissions modal, load catalog, and assign permission when changed', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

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

  it('4. should revoke permission when deselected', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    component.openPermissionsModal(mockRoles[0]);
    component.onPermissionSelectionChanged([]);
    expect(mockRoleService.revokePermission).toHaveBeenCalledWith(
      'app-1',
      't-1',
      'role-1',
      'perm-1',
    );
  });

  it('5. should open confirm dialog on onDeleteRole and call deleteRole on confirmation', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    component.onDeleteRole(mockRoles[0]);
    expect(component.confirmDeleteOpen()).toBe(true);
    expect(component.roleToDelete()).toEqual(mockRoles[0]);

    component.onConfirmDelete();
    expect(mockRoleService.deleteRole).toHaveBeenCalledWith('app-1', 't-1', 'role-1');
    expect(component.confirmDeleteOpen()).toBe(false);
  });

  it('6. should call listRoles with page: 1 when Next button is clicked', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();
    mockRoleService.listRoles.mockClear();

    component.totalPages.set(3);
    component.goToPage(1);

    expect(mockRoleService.listRoles).toHaveBeenCalledWith('app-1', 't-1', { page: 1, size: 20 });
  });

  it('7. built-in role should not have delete action', () => {
    const builtInActions = component.roleActions(mockRoles[1]);
    expect(builtInActions.some((a) => a.id === 'delete')).toBe(false);

    const customActions = component.roleActions(mockRoles[0]);
    expect(customActions.some((a) => a.id === 'delete')).toBe(true);
  });
});
