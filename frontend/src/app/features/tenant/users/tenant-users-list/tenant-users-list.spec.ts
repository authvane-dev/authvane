import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantUsersListComponent } from './tenant-users-list.component';
import { TenantUserService, TenantRoleService } from '../../../../services/tenant';
import { MeService } from '../../../../core/api/api/api';
import {
  RoleResponse,
  UserDetailResponse,
  UserDetailResponseStatusEnum,
  UserListItem,
  UserListItemStatusEnum,
} from '../../../../core/api/model/models';

describe('TenantUsersListComponent', () => {
  let component: TenantUsersListComponent;
  let fixture: ComponentFixture<TenantUsersListComponent>;

  let mockUserService: {
    getMe: ReturnType<typeof vi.fn>;
    listUsers: ReturnType<typeof vi.fn>;
    getUser: ReturnType<typeof vi.fn>;
    inviteUser: ReturnType<typeof vi.fn>;
    updateUser: ReturnType<typeof vi.fn>;
    disableUser: ReturnType<typeof vi.fn>;
    enableUser: ReturnType<typeof vi.fn>;
    unlockUser: ReturnType<typeof vi.fn>;
    resetUserMfa: ReturnType<typeof vi.fn>;
    deleteUser: ReturnType<typeof vi.fn>;
    assignRole: ReturnType<typeof vi.fn>;
    revokeRole: ReturnType<typeof vi.fn>;
    resendInvitation: ReturnType<typeof vi.fn>;
  };

  let mockRoleService: {
    listAllRoles: ReturnType<typeof vi.fn>;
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

  const mockUsersList: UserListItem[] = [
    {
      id: 'user-1',
      email: 'member@test.com',
      firstName: 'Member',
      lastName: 'User',
      status: UserListItemStatusEnum.Active,
      roles: [{ id: 'role-1', name: 'MEMBER' }],
      createdAt: '2026-11-16T12:00:00Z',
    },
    {
      id: 'user-tm',
      email: 'tm@test.com',
      firstName: 'Tenant',
      lastName: 'Manager',
      status: UserListItemStatusEnum.Active,
      roles: [{ id: 'role-tm', name: 'TENANT_MANAGER' }],
      createdAt: '2026-11-16T12:00:00Z',
    },
  ];

  const mockUserDetail: UserDetailResponse = {
    id: 'user-1',
    email: 'member@test.com',
    firstName: 'Member',
    lastName: 'User',
    status: UserDetailResponseStatusEnum.Active,
    roles: [{ id: 'role-1', name: 'MEMBER' }],
    createdAt: '2026-11-16T12:00:00Z',
  };

  beforeEach(async () => {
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

    mockUserService = {
      getMe: vi.fn().mockReturnValue(
        of({
          id: 'current-user-id',
          email: 'tm@test.com',
          appId: 'app-1',
          tenantId: 't-1',
          isTenantManager: true,
        }),
      ),
      listUsers: vi.fn().mockReturnValue(
        of({
          content: mockUsersList,
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
        }),
      ),
      getUser: vi.fn().mockReturnValue(of(mockUserDetail)),
      inviteUser: vi.fn(),
      updateUser: vi.fn().mockReturnValue(of(mockUserDetail)),
      disableUser: vi.fn().mockReturnValue(of(undefined)),
      enableUser: vi.fn().mockReturnValue(of(undefined)),
      unlockUser: vi.fn().mockReturnValue(of(undefined)),
      resetUserMfa: vi.fn().mockReturnValue(of(undefined)),
      deleteUser: vi.fn().mockReturnValue(of(undefined)),
      assignRole: vi.fn().mockReturnValue(of(undefined)),
      revokeRole: vi.fn().mockReturnValue(of(undefined)),
      resendInvitation: vi.fn().mockReturnValue(of(undefined)),
    };

    mockRoleService = {
      listAllRoles: vi.fn().mockReturnValue(of(mockRoles)),
    };

    await TestBed.configureTestingModule({
      imports: [TenantUsersListComponent],
      providers: [
        provideRouter([]),
        { provide: TenantUserService, useValue: mockUserService },
        { provide: TenantRoleService, useValue: mockRoleService },
        { provide: MeService, useValue: mockMeService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantUsersListComponent);
    component = fixture.componentInstance;
  });

  it('1. with route inputs provided, does not call getMe() and sets isAppManager to true', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    expect(mockUserService.getMe).not.toHaveBeenCalled();
    expect(component.isAppManager()).toBe(true);
    expect(mockRoleService.listAllRoles).toHaveBeenCalledWith('app-1', 't-1');
    expect(mockUserService.listUsers).toHaveBeenCalled();
  });

  it('2. without route inputs, calls getMe() and sets isAppManager to false', () => {
    fixture.detectChanges();

    expect(mockUserService.getMe).toHaveBeenCalled();
    expect(component.isAppManager()).toBe(false);
    expect(component.resolvedAppId()).toBe('app-1');
    expect(component.resolvedTenantId()).toBe('t-1');
  });

  it('3. Tenant Manager user cannot see Disable, Enable or Delete buttons for another Tenant Manager', () => {
    fixture.detectChanges();
    expect(component.isAppManager()).toBe(false);

    const tmUserDetail: UserDetailResponse = {
      ...mockUserDetail,
      roles: [{ id: 'role-tm', name: 'TENANT_MANAGER' }],
    };
    component.selectedUser.set(tmUserDetail);

    expect(component.canModifyStatus()).toBe(false);
  });

  it('4. invite dialog role options must not include TENANT_MANAGER', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    expect(component.assignableRoles().length).toBe(1);
    expect(component.assignableRoles()[0].name).toBe('MEMBER');
    expect(component.assignableRoles().some((r) => r.name === 'TENANT_MANAGER')).toBe(false);
  });

  it('5. openDetailModal and assign role', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    component.openDetailModal('user-1');
    expect(mockUserService.getUser).toHaveBeenCalledWith('app-1', 't-1', 'user-1');
    expect(component.selectedUser()).toEqual(mockUserDetail);

    component.onAssignRole('role-1');
    expect(mockUserService.assignRole).toHaveBeenCalledWith('app-1', 't-1', 'user-1', 'role-1');
  });

  it('6. delete user confirmation calls deleteUser on confirmed', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    component.selectedUser.set(mockUserDetail);
    component.onDeleteUser();
    expect(component.confirmDeleteOpen()).toBe(true);

    component.onConfirmDelete();
    expect(mockUserService.deleteUser).toHaveBeenCalledWith('app-1', 't-1', 'user-1');
    expect(component.confirmDeleteOpen()).toBe(false);
  });

  it('7. should show Resend invitation button for INVITED user and not for ACTIVE user', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    // For ACTIVE user
    component.selectedUser.set({
      ...mockUserDetail,
      status: UserDetailResponseStatusEnum.Active,
    });
    fixture.detectChanges();
    let compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).not.toContain('Resend invitation');

    // For INVITED user
    component.selectedUser.set({
      ...mockUserDetail,
      status: UserDetailResponseStatusEnum.Invited,
    });
    fixture.detectChanges();
    compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Resend invitation');
  });

  it('8. email field in manage user modal should be readonly', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    component.selectedUser.set(mockUserDetail);
    fixture.detectChanges();

    const emailInput = fixture.nativeElement.querySelector('#editEmail') as HTMLInputElement;
    expect(emailInput).toBeTruthy();
    expect(emailInput.readOnly).toBe(true);
  });

  it('9. shows Locked badge and Unlock account only for locked users and unlocks on click', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    // Unlocked user has no Locked badge and no Unlock account action
    component.selectedUser.set(mockUserDetail);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Unlock account');

    // Locked user shows Locked badge and Unlock account action
    component.selectedUser.set({
      ...mockUserDetail,
      lockedUntil: '2026-12-10T18:00:00Z',
    });
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Locked');
    expect(compiled.textContent).toContain('Unlock account');

    component.onUnlockUser();
    expect(mockUserService.unlockUser).toHaveBeenCalledWith('app-1', 't-1', 'user-1');
    expect(mockUserService.getUser).toHaveBeenCalledWith('app-1', 't-1', 'user-1');
  });

  it('10. shows MFA badge and Reset two-step verification only for MFA-enabled users', () => {
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();

    // Without MFA
    component.selectedUser.set({ ...mockUserDetail, mfaEnabled: false });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain(
      'Reset two-step verification',
    );

    // With MFA
    component.selectedUser.set({ ...mockUserDetail, mfaEnabled: true });
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('MFA');
    expect(compiled.textContent).toContain('Reset two-step verification');

    component.onResetUserMfa();
    expect(mockUserService.resetUserMfa).toHaveBeenCalledWith('app-1', 't-1', 'user-1');
    expect(mockUserService.getUser).toHaveBeenCalledWith('app-1', 't-1', 'user-1');
  });
});
