import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformRoleTemplatesComponent } from './platform-role-templates.component';
import { RoleTemplatesManagementService } from '../../../../../core/api/api/role-templates-management.service';
import { PermissionCatalogManagementService } from '../../../../../core/api/api/permission-catalog-management.service';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import {
  PermissionResponseStatusEnum,
  PermissionResponseSourceEnum,
} from '../../../../../core/api/model/permission-response';

describe('PlatformRoleTemplatesComponent', () => {
  let component: PlatformRoleTemplatesComponent;
  let fixture: ComponentFixture<PlatformRoleTemplatesComponent>;

  let mockRoleTemplatesService: {
    listRoleTemplates: ReturnType<typeof vi.fn>;
    createRoleTemplate: ReturnType<typeof vi.fn>;
    updateRoleTemplate: ReturnType<typeof vi.fn>;
    deleteRoleTemplate: ReturnType<typeof vi.fn>;
    setPermissions: ReturnType<typeof vi.fn>;
  };

  let mockPermissionService: {
    listPermissions: ReturnType<typeof vi.fn>;
  };

  const mockTemplates = [
    {
      id: 'tmpl-1',
      appId: 'app-1',
      name: 'Sales Manager',
      description: 'Can manage sales',
      permissionIds: ['perm-1'],
      permissionCount: 1,
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
    },
  ];

  const mockPermissions = [
    {
      id: 'perm-1',
      name: 'order:read',
      groupName: 'orders',
      source: PermissionResponseSourceEnum.Code,
      status: PermissionResponseStatusEnum.Active,
    },
    {
      id: 'perm-2',
      name: 'order:create',
      groupName: 'orders',
      source: PermissionResponseSourceEnum.Code,
      status: PermissionResponseStatusEnum.Active,
    },
  ];

  beforeEach(async () => {
    mockRoleTemplatesService = {
      listRoleTemplates: vi.fn().mockReturnValue(of(mockTemplates)),
      createRoleTemplate: vi.fn(),
      updateRoleTemplate: vi.fn(),
      deleteRoleTemplate: vi.fn(),
      setPermissions: vi.fn(),
    };

    mockPermissionService = {
      listPermissions: vi.fn().mockReturnValue(of(mockPermissions)),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformRoleTemplatesComponent],
      providers: [
        { provide: RoleTemplatesManagementService, useValue: mockRoleTemplatesService },
        { provide: PermissionCatalogManagementService, useValue: mockPermissionService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformRoleTemplatesComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.detectChanges();
  });

  it('should initialize and load role templates and permissions', () => {
    expect(mockRoleTemplatesService.listRoleTemplates).toHaveBeenCalledWith('app-1');
    expect(mockPermissionService.listPermissions).toHaveBeenCalledWith('app-1');
    expect(component.templates().length).toBe(1);
    expect(component.templates()[0].name).toBe('Sales Manager');
    expect(component.permissions().length).toBe(2);
  });

  it('should open create modal, prevent reserved name TENANT_MANAGER, and submit valid template', () => {
    component.openCreateModal();
    expect(component.showCreateModal()).toBe(true);

    // Test reserved name validation
    component.templateForm.controls.name.setValue('TENANT_MANAGER');
    expect(component.templateForm.controls.name.hasError('reservedName')).toBe(true);
    expect(component.templateForm.invalid).toBe(true);

    component.templateForm.controls.name.setValue('tenant_manager');
    expect(component.templateForm.controls.name.hasError('reservedName')).toBe(true);

    // Set valid values
    component.templateForm.controls.name.setValue('Support Lead');
    component.templateForm.controls.description.setValue('Support team lead');
    component.selectedPermissionIds.set(['perm-1', 'perm-2']);

    mockRoleTemplatesService.createRoleTemplate.mockReturnValue(
      of({
        id: 'tmpl-2',
        appId: 'app-1',
        name: 'Support Lead',
        description: 'Support team lead',
        permissionIds: ['perm-1', 'perm-2'],
        permissionCount: 2,
      }),
    );

    component.onCreateSubmit();

    expect(mockRoleTemplatesService.createRoleTemplate).toHaveBeenCalledWith('app-1', {
      name: 'Support Lead',
      description: 'Support team lead',
      permissionIds: ['perm-1', 'perm-2'],
    });
    expect(component.showCreateModal()).toBe(false);
  });

  it('should open edit modal and save changes to template name, description, and permissions', () => {
    const templateToEdit = mockTemplates[0];
    component.openEditModal(templateToEdit);

    expect(component.showEditModal()).toBe(true);
    expect(component.templateForm.controls.name.value).toBe('Sales Manager');
    expect(component.selectedPermissionIds()).toEqual(['perm-1']);

    // Change details
    component.templateForm.controls.name.setValue('Sales Director');
    component.selectedPermissionIds.set(['perm-1', 'perm-2']);

    mockRoleTemplatesService.updateRoleTemplate.mockReturnValue(
      of({
        ...templateToEdit,
        name: 'Sales Director',
      }),
    );

    mockRoleTemplatesService.setPermissions.mockReturnValue(
      of({
        ...templateToEdit,
        name: 'Sales Director',
        permissionIds: ['perm-1', 'perm-2'],
        permissionCount: 2,
      }),
    );

    component.onEditSubmit();

    expect(mockRoleTemplatesService.updateRoleTemplate).toHaveBeenCalledWith('app-1', 'tmpl-1', {
      name: 'Sales Director',
      description: 'Can manage sales',
    });

    expect(mockRoleTemplatesService.setPermissions).toHaveBeenCalledWith('app-1', 'tmpl-1', {
      permissionIds: ['perm-1', 'perm-2'],
    });

    expect(component.showEditModal()).toBe(false);
  });

  it('should open delete modal and call deleteRoleTemplate on confirmation', () => {
    const templateToDelete = mockTemplates[0];
    component.openDeleteModal(templateToDelete);

    expect(component.showDeleteModal()).toBe(true);
    expect(component.templateToDelete()?.id).toBe('tmpl-1');

    mockRoleTemplatesService.deleteRoleTemplate.mockReturnValue(of(null));

    component.onConfirmDelete();

    expect(mockRoleTemplatesService.deleteRoleTemplate).toHaveBeenCalledWith('app-1', 'tmpl-1');
    expect(component.showDeleteModal()).toBe(false);
  });
});
