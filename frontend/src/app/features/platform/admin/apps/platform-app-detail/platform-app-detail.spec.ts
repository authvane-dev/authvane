import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformAppDetailComponent } from './platform-app-detail.component';
import { AppManagementService } from '../../../../../core/api/api/app-management.service';
import { SigningKeysManagementService } from '../../../../../core/api/api/signing-keys-management.service';
import { AppManagerManagementService } from '../../../../../core/api/api/app-manager-management.service';
import { ClientManagementService } from '../../../../../core/api/api/client-management.service';
import { PermissionCatalogManagementService } from '../../../../../core/api/api/permission-catalog-management.service';
import { RoleTemplatesManagementService } from '../../../../../core/api/api/role-templates-management.service';
import { TenantManagementService } from '../../../../../core/api/api/tenant-management.service';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AppResponseStatusEnum } from '../../../../../core/api/model/app-response';
import { ManagerResponseStatusEnum } from '../../../../../core/api/model/manager-response';
import {
  ClientResponseClientTypeEnum,
  ClientResponseStatusEnum,
} from '../../../../../core/api/model/client-response';
import { CreateClientRequestClientTypeEnum } from '../../../../../core/api/model/create-client-request';
import {
  PermissionResponse,
  PermissionResponseSourceEnum,
  PermissionResponseStatusEnum,
} from '../../../../../core/api/model/permission-response';
import { vi, describe, it, expect, beforeEach } from 'vitest';

describe('PlatformAppDetailComponent', () => {
  let fixture: ComponentFixture<PlatformAppDetailComponent>;
  let component: PlatformAppDetailComponent;

  let mockAppManagementService: {
    getApp: ReturnType<typeof vi.fn>;
    updateApp: ReturnType<typeof vi.fn>;
    disableApp: ReturnType<typeof vi.fn>;
    enableApp: ReturnType<typeof vi.fn>;
  };

  let mockSigningKeysService: {
    listKeys: ReturnType<typeof vi.fn>;
    rotateKey: ReturnType<typeof vi.fn>;
  };

  let mockAppManagerManagementService: {
    listManagers: ReturnType<typeof vi.fn>;
    inviteManager: ReturnType<typeof vi.fn>;
    removeManager: ReturnType<typeof vi.fn>;
    transferOwnership: ReturnType<typeof vi.fn>;
  };

  let mockClientManagementService: {
    listClients: ReturnType<typeof vi.fn>;
    createClient: ReturnType<typeof vi.fn>;
    rotateSecret: ReturnType<typeof vi.fn>;
    disableClient: ReturnType<typeof vi.fn>;
    enableClient: ReturnType<typeof vi.fn>;
    deleteClient: ReturnType<typeof vi.fn>;
  };

  let mockPermissionService: {
    listPermissions: ReturnType<typeof vi.fn>;
    createPermission: ReturnType<typeof vi.fn>;
    updatePermission: ReturnType<typeof vi.fn>;
    deletePermission: ReturnType<typeof vi.fn>;
  };

  let mockRoleTemplatesService: {
    listRoleTemplates: ReturnType<typeof vi.fn>;
    createRoleTemplate: ReturnType<typeof vi.fn>;
    updateRoleTemplate: ReturnType<typeof vi.fn>;
    deleteRoleTemplate: ReturnType<typeof vi.fn>;
    setPermissions: ReturnType<typeof vi.fn>;
  };

  let mockTenantManagementService: {
    listTenants: ReturnType<typeof vi.fn>;
  };

  const mockApp = {
    id: 'test-app-id',
    name: 'Test App',
    slug: 'test-app',
    status: AppResponseStatusEnum.Active,
    primaryOwner: true,
  };

  const mockManagers = [
    {
      id: 'mem-1',
      appManagerId: 'mgr-1',
      email: 'owner@example.com',
      firstName: 'Primary',
      lastName: 'Owner',
      status: ManagerResponseStatusEnum.Active,
      primaryOwner: true,
    },
    {
      id: 'mem-2',
      appManagerId: 'mgr-2',
      email: 'member@example.com',
      firstName: 'Regular',
      lastName: 'Member',
      status: ManagerResponseStatusEnum.Active,
      primaryOwner: false,
    },
  ];

  const mockClients = [
    {
      id: 'cl-uuid-1',
      appId: 'test-app-id',
      clientId: 'cl_builtin12345678901',
      name: 'Default Built-in Client',
      clientType: ClientResponseClientTypeEnum.Public,
      status: ClientResponseStatusEnum.Active,
      builtIn: true,
      allowedOrigins: ['http://localhost:4200'],
    },
    {
      id: 'cl-uuid-2',
      appId: 'test-app-id',
      clientId: 'cl_service12345678901',
      name: 'Orders Backend Service',
      clientType: ClientResponseClientTypeEnum.Confidential,
      status: ClientResponseStatusEnum.Active,
      builtIn: false,
      allowedOrigins: [],
    },
  ];

  const mockPermissions = [
    {
      id: 'p1',
      appId: 'test-app-id',
      name: 'order:create',
      groupName: 'orders',
      description: 'Create orders',
      source: PermissionResponseSourceEnum.Code,
      status: PermissionResponseStatusEnum.Active,
      endpoints: [{ method: 'POST', path: '/orders' }],
    },
    {
      id: 'p2',
      appId: 'test-app-id',
      name: 'manual:custom',
      groupName: 'custom',
      description: 'Custom manual permission',
      source: PermissionResponseSourceEnum.Manual,
      status: PermissionResponseStatusEnum.Active,
      endpoints: [],
    },
  ];

  beforeEach(async () => {
    mockAppManagementService = {
      getApp: vi.fn().mockReturnValue(of(mockApp)),
      updateApp: vi.fn(),
      disableApp: vi.fn(),
      enableApp: vi.fn(),
    };

    mockSigningKeysService = {
      listKeys: vi.fn().mockReturnValue(of([])),
      rotateKey: vi.fn(),
    };

    mockAppManagerManagementService = {
      listManagers: vi.fn().mockReturnValue(of(mockManagers)),
      inviteManager: vi.fn(),
      removeManager: vi.fn(),
      transferOwnership: vi.fn(),
    };

    mockClientManagementService = {
      listClients: vi.fn().mockReturnValue(of(mockClients)),
      createClient: vi.fn(),
      rotateSecret: vi.fn(),
      disableClient: vi.fn(),
      enableClient: vi.fn(),
      deleteClient: vi.fn(),
    };

    mockPermissionService = {
      listPermissions: vi.fn().mockReturnValue(of(mockPermissions)),
      createPermission: vi.fn(),
      updatePermission: vi.fn(),
      deletePermission: vi.fn(),
    };

    mockRoleTemplatesService = {
      listRoleTemplates: vi.fn().mockReturnValue(of([])),
      createRoleTemplate: vi.fn(),
      updateRoleTemplate: vi.fn(),
      deleteRoleTemplate: vi.fn(),
      setPermissions: vi.fn(),
    };

    mockTenantManagementService = {
      listTenants: vi.fn().mockReturnValue(of({ content: [], totalElements: 0, totalPages: 0 })),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformAppDetailComponent],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: {
                get: (key: string) => (key === 'appId' ? 'test-app-id' : null),
              },
            },
          },
        },
        { provide: AppManagementService, useValue: mockAppManagementService },
        { provide: SigningKeysManagementService, useValue: mockSigningKeysService },
        { provide: AppManagerManagementService, useValue: mockAppManagerManagementService },
        { provide: ClientManagementService, useValue: mockClientManagementService },
        { provide: PermissionCatalogManagementService, useValue: mockPermissionService },
        { provide: RoleTemplatesManagementService, useValue: mockRoleTemplatesService },
        { provide: TenantManagementService, useValue: mockTenantManagementService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAppDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should load app, keys, managers, clients, and permissions on initialization', () => {
    expect(mockAppManagementService.getApp).toHaveBeenCalledWith('test-app-id');
    expect(mockSigningKeysService.listKeys).toHaveBeenCalledWith('test-app-id');
    expect(mockAppManagerManagementService.listManagers).toHaveBeenCalledWith('test-app-id');
    expect(mockClientManagementService.listClients).toHaveBeenCalledWith('test-app-id');
    expect(mockPermissionService.listPermissions).toHaveBeenCalledWith('test-app-id');
    expect(component.app()?.name).toBe('Test App');
    expect(component.managers().length).toBe(2);
    expect(component.clients().length).toBe(2);
    expect(component.permissions().length).toBe(2);
  });

  it('should switch tabs properly including clients and permissions', () => {
    expect(component.activeTab()).toBe('settings');

    component.activeTab.set('clients');
    expect(component.activeTab()).toBe('clients');

    component.activeTab.set('permissions');
    expect(component.activeTab()).toBe('permissions');

    component.activeTab.set('role-templates');
    expect(component.activeTab()).toBe('role-templates');

    component.activeTab.set('tenants');
    expect(component.activeTab()).toBe('tenants');

    component.activeTab.set('managers');
    expect(component.activeTab()).toBe('managers');

    component.activeTab.set('keys');
    expect(component.activeTab()).toBe('keys');
  });

  it('should invite a new manager through modal', () => {
    mockAppManagerManagementService.inviteManager.mockReturnValue(
      of({
        id: 'mem-3',
        appManagerId: 'mgr-3',
        email: 'new@example.com',
        firstName: 'New',
        lastName: 'Manager',
        status: ManagerResponseStatusEnum.Invited,
        primaryOwner: false,
      }),
    );

    component.openInviteModal();
    expect(component.showInviteModal()).toBe(true);

    component.inviteForm.setValue({
      firstName: 'New',
      lastName: 'Manager',
      email: 'new@example.com',
    });

    component.onInviteSubmit();

    expect(mockAppManagerManagementService.inviteManager).toHaveBeenCalledWith('test-app-id', {
      email: 'new@example.com',
      firstName: 'New',
      lastName: 'Manager',
    });
    expect(component.showInviteModal()).toBe(false);
  });

  it('should create CONFIDENTIAL client and display secret modal', () => {
    mockClientManagementService.createClient.mockReturnValue(
      of({
        id: 'cl-new-1',
        appId: 'test-app-id',
        clientId: 'cl_confidential123456',
        name: 'Payment Service',
        clientType: CreateClientRequestClientTypeEnum.Confidential,
        clientSecret: 'super-secret-key-12345',
        builtIn: false,
        status: ClientResponseStatusEnum.Active,
      }),
    );

    component.openCreateClientModal();
    expect(component.showCreateClientModal()).toBe(true);

    component.createClientForm.setValue({
      name: 'Payment Service',
      clientType: 'CONFIDENTIAL',
      allowedOrigins: '',
    });

    component.onCreateClientSubmit();

    expect(mockClientManagementService.createClient).toHaveBeenCalledWith('test-app-id', {
      name: 'Payment Service',
      clientType: 'CONFIDENTIAL',
      allowedOrigins: undefined,
    });
    expect(component.showCreateClientModal()).toBe(false);
    expect(component.showSecretModal()).toBe(true);
    expect(component.revealedSecret()?.secret).toBe('super-secret-key-12345');
  });

  it('should create manual permission through modal', () => {
    mockPermissionService.createPermission.mockReturnValue(
      of({
        id: 'p3',
        appId: 'test-app-id',
        name: 'invoice:read',
        groupName: 'Invoices',
        description: 'Read invoices',
        source: PermissionResponseSourceEnum.Manual,
        status: PermissionResponseStatusEnum.Active,
      }),
    );

    component.openCreatePermissionModal();
    expect(component.showCreatePermissionModal()).toBe(true);

    component.createPermissionForm.setValue({
      name: 'invoice:read',
      groupName: 'Invoices',
      description: 'Read invoices',
    });

    component.onCreatePermissionSubmit();

    expect(mockPermissionService.createPermission).toHaveBeenCalledWith('test-app-id', {
      name: 'invoice:read',
      groupName: 'Invoices',
      description: 'Read invoices',
    });
    expect(component.showCreatePermissionModal()).toBe(false);
  });

  it('should edit manual permission', () => {
    mockPermissionService.updatePermission.mockReturnValue(
      of({
        id: 'p2',
        appId: 'test-app-id',
        name: 'manual:custom',
        groupName: 'UpdatedGroup',
        description: 'Updated description',
        source: PermissionResponseSourceEnum.Manual,
        status: PermissionResponseStatusEnum.Active,
      }),
    );

    const perm = mockPermissions[1];
    component.openEditPermissionModal(perm);
    expect(component.showEditPermissionModal()).toBe(true);
    expect(component.editPermissionForm.value.groupName).toBe('custom');

    component.editPermissionForm.setValue({
      groupName: 'UpdatedGroup',
      description: 'Updated description',
    });

    component.onEditPermissionSubmit();

    expect(mockPermissionService.updatePermission).toHaveBeenCalledWith('test-app-id', 'p2', {
      groupName: 'UpdatedGroup',
      description: 'Updated description',
    });
    expect(component.showEditPermissionModal()).toBe(false);
  });

  it('should delete manual permission after confirmation', () => {
    mockPermissionService.deletePermission.mockReturnValue(of(void 0));

    const perm = mockPermissions[1];
    component.openDeletePermissionModal(perm);
    expect(component.showDeletePermissionModal()).toBe(true);

    component.onConfirmDeletePermission();

    expect(mockPermissionService.deletePermission).toHaveBeenCalledWith('test-app-id', 'p2');
    expect(component.showDeletePermissionModal()).toBe(false);
  });

  it('should validate emailLinkBaseUrl and submit valid address to updateApp', () => {
    // 1. Invalid remote HTTP
    component.settingsForm.controls.emailLinkBaseUrl.setValue('http://insecure.remote.com');
    expect(component.settingsForm.controls.emailLinkBaseUrl.hasError('invalidScheme')).toBe(true);
    expect(component.settingsForm.invalid).toBe(true);

    // 2. Invalid with query
    component.settingsForm.controls.emailLinkBaseUrl.setValue('https://app.com?query=1');
    expect(
      component.settingsForm.controls.emailLinkBaseUrl.hasError('invalidQueryOrFragment'),
    ).toBe(true);
    expect(component.settingsForm.invalid).toBe(true);

    // 3. Invalid with fragment
    component.settingsForm.controls.emailLinkBaseUrl.setValue('https://app.com#hash');
    expect(
      component.settingsForm.controls.emailLinkBaseUrl.hasError('invalidQueryOrFragment'),
    ).toBe(true);
    expect(component.settingsForm.invalid).toBe(true);

    // 4. Valid localhost
    component.settingsForm.controls.emailLinkBaseUrl.setValue('http://localhost:3000');
    expect(component.settingsForm.controls.emailLinkBaseUrl.errors).toBeNull();

    // 5. Valid HTTPS
    component.settingsForm.controls.name.setValue('Updated App Name');
    component.settingsForm.controls.emailLinkBaseUrl.setValue('https://auth.clientapp.com');
    expect(component.settingsForm.valid).toBe(true);

    mockAppManagementService.updateApp.mockReturnValue(
      of({
        ...mockApp,
        name: 'Updated App Name',
        emailLinkBaseUrl: 'https://auth.clientapp.com',
      }),
    );

    component.onSaveSettings();

    expect(mockAppManagementService.updateApp).toHaveBeenCalledWith('test-app-id', {
      name: 'Updated App Name',
      description: undefined,
      emailLinkBaseUrl: 'https://auth.clientapp.com',
    });
  });
});
