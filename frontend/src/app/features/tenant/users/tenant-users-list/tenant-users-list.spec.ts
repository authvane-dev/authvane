import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantUsersListComponent } from './tenant-users-list.component';
import { UserManagementService } from '../../../../core/api/api/user-management.service';
import { RoleManagementService } from '../../../../core/api/api/role-management.service';
import { MeService } from '../../../../core/api/api/me.service';
import { UserListItem, UserListItemStatusEnum } from '../../../../core/api/model/user-list-item';
import {
  UserDetailResponse,
  UserDetailResponseStatusEnum,
} from '../../../../core/api/model/user-detail-response';
import { RoleResponse } from '../../../../core/api/model/role-response';

describe('TenantUsersListComponent', () => {
  let component: TenantUsersListComponent;
  let fixture: ComponentFixture<TenantUsersListComponent>;

  let mockUserService: {
    listUsers: ReturnType<typeof vi.fn>;
    getUser: ReturnType<typeof vi.fn>;
    inviteUser: ReturnType<typeof vi.fn>;
    updateUser: ReturnType<typeof vi.fn>;
    disableUser: ReturnType<typeof vi.fn>;
    enableUser: ReturnType<typeof vi.fn>;
    deleteUser: ReturnType<typeof vi.fn>;
    assignRole: ReturnType<typeof vi.fn>;
    revokeRole: ReturnType<typeof vi.fn>;
    resendInvitation: ReturnType<typeof vi.fn>;
  };

  let mockRoleService: {
    listRoles: ReturnType<typeof vi.fn>;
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

  const mockUsers: UserListItem[] = [
    {
      id: 'user-1',
      email: 'member@test.com',
      firstName: 'John',
      lastName: 'Doe',
      status: UserListItemStatusEnum.Active,
      roles: [{ id: 'role-1', name: 'MEMBER' }],
      createdAt: '2026-11-16T10:00:00Z',
    },
    {
      id: 'user-2',
      email: 'manager@test.com',
      firstName: 'Alice',
      lastName: 'Smith',
      status: UserListItemStatusEnum.Active,
      roles: [{ id: 'role-tm', name: 'TENANT_MANAGER' }],
      createdAt: '2026-11-16T10:00:00Z',
    },
  ];

  const mockUserDetail: UserDetailResponse = {
    id: 'user-1',
    appId: 'app-1',
    tenantId: 't-1',
    email: 'member@test.com',
    firstName: 'John',
    lastName: 'Doe',
    status: UserDetailResponseStatusEnum.Active,
    roles: [{ id: 'role-1', name: 'MEMBER' }],
    metadata: {},
    createdAt: '2026-11-16T10:00:00Z',
    updatedAt: '2026-11-16T10:00:00Z',
  };

  beforeEach(async () => {
    mockUserService = {
      listUsers: vi.fn().mockReturnValue(
        of({
          content: mockUsers,
          totalElements: 2,
          totalPages: 1,
          page: 0,
          size: 20,
        }),
      ),
      getUser: vi.fn().mockReturnValue(of(mockUserDetail)),
      inviteUser: vi.fn(),
      updateUser: vi.fn().mockReturnValue(of(mockUserDetail)),
      disableUser: vi.fn().mockReturnValue(of(undefined)),
      enableUser: vi.fn().mockReturnValue(of(undefined)),
      deleteUser: vi.fn().mockReturnValue(of(undefined)),
      assignRole: vi.fn().mockReturnValue(of(undefined)),
      revokeRole: vi.fn().mockReturnValue(of(undefined)),
      resendInvitation: vi.fn().mockReturnValue(of(undefined)),
    };

    mockRoleService = {
      listRoles: vi.fn().mockReturnValue(of(mockRoles)),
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
      imports: [TenantUsersListComponent],
      providers: [
        provideRouter([]),
        { provide: UserManagementService, useValue: mockUserService },
        { provide: RoleManagementService, useValue: mockRoleService },
        { provide: MeService, useValue: mockMeService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantUsersListComponent);
    component = fixture.componentInstance;
    component.appIdInput = 'app-1';
    component.tenantIdInput = 't-1';
    fixture.detectChanges();
  });

  it('should initialize and load users and assignable roles', () => {
    expect(mockRoleService.listRoles).toHaveBeenCalledWith('app-1', 't-1');
    expect(mockUserService.listUsers).toHaveBeenCalled();
    expect(component.users().length).toBe(2);
    // TENANT_MANAGER role must be filtered out of assignableRoles
    expect(component.assignableRoles().length).toBe(1);
    expect(component.assignableRoles()[0].name).toBe('MEMBER');
  });

  it('should perform search when search input changes', () => {
    component.onSearchInput({ target: { value: 'member' } } as any);
    expect(component.searchQuery()).toBe('member');
    expect(mockUserService.listUsers).toHaveBeenCalled();
  });

  it('should open user detail modal and assign role', () => {
    component.openDetailModal('user-1');
    expect(mockUserService.getUser).toHaveBeenCalledWith('app-1', 't-1', 'user-1');
    expect(component.selectedUser()).toEqual(mockUserDetail);

    // Assign role
    component.onAssignRole('role-1');
    expect(mockUserService.assignRole).toHaveBeenCalledWith('app-1', 't-1', 'user-1', 'role-1');
  });

  it('should revoke role from user', () => {
    component.openDetailModal('user-1');
    component.onRevokeRole('role-1');
    expect(mockUserService.revokeRole).toHaveBeenCalledWith('app-1', 't-1', 'user-1', 'role-1');
  });

  it('should prevent Tenant Manager from disabling or deleting a user with TENANT_MANAGER role', () => {
    // Current user is Tenant Manager (isAppManager is false)
    expect(component.isAppManager()).toBe(false);

    // Selected user is a TENANT_MANAGER
    const tmUserDetail: UserDetailResponse = {
      ...mockUserDetail,
      roles: [{ id: 'role-tm', name: 'TENANT_MANAGER' }],
    };
    component.selectedUser.set(tmUserDetail);

    expect(component.canModifyStatus()).toBe(false);
  });

  it('should allow App Owner to disable or delete a user with TENANT_MANAGER role', () => {
    // App Owner
    component.isAppManager.set(true);

    const tmUserDetail: UserDetailResponse = {
      ...mockUserDetail,
      roles: [{ id: 'role-tm', name: 'TENANT_MANAGER' }],
    };
    component.selectedUser.set(tmUserDetail);

    expect(component.canModifyStatus()).toBe(true);
  });
});
