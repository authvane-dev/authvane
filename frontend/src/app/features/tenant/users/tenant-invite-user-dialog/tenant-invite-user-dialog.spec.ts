import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TenantInviteUserDialogComponent } from './tenant-invite-user-dialog.component';
import { UserManagementService } from '../../../../core/api/api/user-management.service';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';

describe('TenantInviteUserDialogComponent', () => {
  let component: TenantInviteUserDialogComponent;
  let fixture: ComponentFixture<TenantInviteUserDialogComponent>;

  let mockUserService: {
    inviteUser: ReturnType<typeof vi.fn>;
  };

  const sampleRoles = [
    { id: 'r-tm', name: 'TENANT_MANAGER', builtIn: true },
    { id: 'r-editor', name: 'EDITOR', description: 'Can edit content', builtIn: false },
    { id: 'r-viewer', name: 'VIEWER', description: 'Read only', builtIn: false },
  ];

  beforeEach(async () => {
    mockUserService = {
      inviteUser: vi.fn().mockReturnValue(of({ id: 'u-new', email: 'test@example.com' })),
    };

    await TestBed.configureTestingModule({
      imports: [TenantInviteUserDialogComponent],
      providers: [{ provide: UserManagementService, useValue: mockUserService }],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantInviteUserDialogComponent);
    component = fixture.componentInstance;
    component.appId = 'app-123';
    component.tenantId = 'tenant-456';
    component.roles = sampleRoles;
    fixture.detectChanges();
  });

  it('should filter out TENANT_MANAGER role from selectable roles', () => {
    expect(component.selectableRoles().length).toBe(2);
    expect(component.selectableRoles().some((r) => r.name === 'TENANT_MANAGER')).toBe(false);
    expect(component.selectableRoles().some((r) => r.name === 'EDITOR')).toBe(true);
    expect(component.selectableRoles().some((r) => r.name === 'VIEWER')).toBe(true);
  });

  it('should toggle role selection correctly', () => {
    expect(component.isRoleSelected('r-editor')).toBe(false);

    component.toggleRole('r-editor');
    expect(component.isRoleSelected('r-editor')).toBe(true);

    component.toggleRole('r-editor');
    expect(component.isRoleSelected('r-editor')).toBe(false);
  });

  it('should call inviteUser with email and selected role IDs', () => {
    component.form.patchValue({
      email: 'newuser@example.com',
      firstName: 'Alice',
      lastName: 'Wonderland',
    });
    component.toggleRole('r-editor');

    const emittedSpy = vi.fn();
    component.userInvited.subscribe(emittedSpy);

    component.onSubmit();

    expect(mockUserService.inviteUser).toHaveBeenCalledWith(
      'app-123',
      'tenant-456',
      expect.objectContaining({
        email: 'newuser@example.com',
        firstName: 'Alice',
        lastName: 'Wonderland',
        roleIds: new Set(['r-editor']),
      }),
    );
    expect(emittedSpy).toHaveBeenCalled();
  });
});
