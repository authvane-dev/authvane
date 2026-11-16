import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AppDetailComponent } from './app-detail.component';
import { AppManagementService } from '../../../core/api/api/app-management.service';
import { SigningKeysManagementService } from '../../../core/api/api/signing-keys-management.service';
import { AppManagerManagementService } from '../../../core/api/api/app-manager-management.service';
import { ClientManagementService } from '../../../core/api/api/client-management.service';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AppResponseStatusEnum } from '../../../core/api/model/app-response';
import { ManagerResponseStatusEnum } from '../../../core/api/model/manager-response';
import { ClientResponseClientTypeEnum, ClientResponseStatusEnum } from '../../../core/api/model/client-response';
import { CreateClientRequestClientTypeEnum } from '../../../core/api/model/create-client-request';
import { vi, describe, it, expect, beforeEach } from 'vitest';

describe('AppDetailComponent', () => {
  let fixture: ComponentFixture<AppDetailComponent>;
  let component: AppDetailComponent;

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

  const mockApp = {
    id: 'test-app-id',
    name: 'Test App',
    slug: 'test-app',
    status: AppResponseStatusEnum.Active,
    primaryOwner: true
  };

  const mockManagers = [
    {
      id: 'mem-1',
      appManagerId: 'mgr-1',
      email: 'owner@example.com',
      firstName: 'Primary',
      lastName: 'Owner',
      status: ManagerResponseStatusEnum.Active,
      primaryOwner: true
    },
    {
      id: 'mem-2',
      appManagerId: 'mgr-2',
      email: 'member@example.com',
      firstName: 'Regular',
      lastName: 'Member',
      status: ManagerResponseStatusEnum.Active,
      primaryOwner: false
    }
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
      allowedOrigins: ['http://localhost:4200']
    },
    {
      id: 'cl-uuid-2',
      appId: 'test-app-id',
      clientId: 'cl_service12345678901',
      name: 'Orders Backend Service',
      clientType: ClientResponseClientTypeEnum.Confidential,
      status: ClientResponseStatusEnum.Active,
      builtIn: false,
      allowedOrigins: []
    }
  ];

  beforeEach(async () => {
    mockAppManagementService = {
      getApp: vi.fn().mockReturnValue(of(mockApp)),
      updateApp: vi.fn(),
      disableApp: vi.fn(),
      enableApp: vi.fn()
    };

    mockSigningKeysService = {
      listKeys: vi.fn().mockReturnValue(of([])),
      rotateKey: vi.fn()
    };

    mockAppManagerManagementService = {
      listManagers: vi.fn().mockReturnValue(of(mockManagers)),
      inviteManager: vi.fn(),
      removeManager: vi.fn(),
      transferOwnership: vi.fn()
    };

    mockClientManagementService = {
      listClients: vi.fn().mockReturnValue(of(mockClients)),
      createClient: vi.fn(),
      rotateSecret: vi.fn(),
      disableClient: vi.fn(),
      enableClient: vi.fn(),
      deleteClient: vi.fn()
    };

    await TestBed.configureTestingModule({
      imports: [AppDetailComponent],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: {
                get: (key: string) => key === 'appId' ? 'test-app-id' : null
              }
            }
          }
        },
        { provide: AppManagementService, useValue: mockAppManagementService },
        { provide: SigningKeysManagementService, useValue: mockSigningKeysService },
        { provide: AppManagerManagementService, useValue: mockAppManagerManagementService },
        { provide: ClientManagementService, useValue: mockClientManagementService }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(AppDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should load app, keys, managers, and clients on initialization', () => {
    expect(mockAppManagementService.getApp).toHaveBeenCalledWith('test-app-id');
    expect(mockSigningKeysService.listKeys).toHaveBeenCalledWith('test-app-id');
    expect(mockAppManagerManagementService.listManagers).toHaveBeenCalledWith('test-app-id');
    expect(mockClientManagementService.listClients).toHaveBeenCalledWith('test-app-id');
    expect(component.app()?.name).toBe('Test App');
    expect(component.managers().length).toBe(2);
    expect(component.clients().length).toBe(2);
  });

  it('should switch tabs properly including clients', () => {
    expect(component.activeTab()).toBe('settings');

    component.activeTab.set('clients');
    expect(component.activeTab()).toBe('clients');

    component.activeTab.set('managers');
    expect(component.activeTab()).toBe('managers');

    component.activeTab.set('keys');
    expect(component.activeTab()).toBe('keys');
  });

  it('should invite a new manager through modal', () => {
    mockAppManagerManagementService.inviteManager.mockReturnValue(of({
      id: 'mem-3',
      appManagerId: 'mgr-3',
      email: 'new@example.com',
      firstName: 'New',
      lastName: 'Manager',
      status: ManagerResponseStatusEnum.Invited,
      primaryOwner: false
    }));

    component.openInviteModal();
    expect(component.showInviteModal()).toBe(true);

    component.inviteForm.setValue({
      firstName: 'New',
      lastName: 'Manager',
      email: 'new@example.com'
    });

    component.onInviteSubmit();

    expect(mockAppManagerManagementService.inviteManager).toHaveBeenCalledWith('test-app-id', {
      email: 'new@example.com',
      firstName: 'New',
      lastName: 'Manager'
    });
    expect(component.showInviteModal()).toBe(false);
  });

  it('should remove a manager after confirmation', () => {
    mockAppManagerManagementService.removeManager.mockReturnValue(of(void 0));

    const target = mockManagers[1];
    component.openRemoveModal(target);
    expect(component.showRemoveModal()).toBe(true);

    component.onConfirmRemove();

    expect(mockAppManagerManagementService.removeManager).toHaveBeenCalledWith('test-app-id', 'mgr-2');
    expect(component.showRemoveModal()).toBe(false);
  });

  it('should transfer ownership after confirmation', () => {
    mockAppManagerManagementService.transferOwnership.mockReturnValue(of(void 0));

    const target = mockManagers[1];
    component.openTransferModal(target);
    expect(component.showTransferModal()).toBe(true);

    component.onConfirmTransfer();

    expect(mockAppManagerManagementService.transferOwnership).toHaveBeenCalledWith('test-app-id', 'mgr-2');
    expect(component.showTransferModal()).toBe(false);
  });

  it('should create CONFIDENTIAL client and display secret modal', () => {
    mockClientManagementService.createClient.mockReturnValue(of({
      id: 'cl-new-1',
      appId: 'test-app-id',
      clientId: 'cl_confidential123456',
      name: 'Payment Service',
      clientType: CreateClientRequestClientTypeEnum.Confidential,
      clientSecret: 'super-secret-key-12345',
      builtIn: false,
      status: ClientResponseStatusEnum.Active
    }));

    component.openCreateClientModal();
    expect(component.showCreateClientModal()).toBe(true);

    component.createClientForm.setValue({
      name: 'Payment Service',
      clientType: 'CONFIDENTIAL',
      allowedOrigins: ''
    });

    component.onCreateClientSubmit();

    expect(mockClientManagementService.createClient).toHaveBeenCalledWith('test-app-id', {
      name: 'Payment Service',
      clientType: 'CONFIDENTIAL',
      allowedOrigins: undefined
    });
    expect(component.showCreateClientModal()).toBe(false);
    expect(component.showSecretModal()).toBe(true);
    expect(component.revealedSecret()?.secret).toBe('super-secret-key-12345');
    expect(component.revealedSecret()?.clientId).toBe('cl_confidential123456');

    component.closeSecretModal();
    expect(component.showSecretModal()).toBe(false);
    expect(component.revealedSecret()).toBeNull();
  });

  it('should create PUBLIC client with origins without showing secret modal', () => {
    mockClientManagementService.createClient.mockReturnValue(of({
      id: 'cl-new-2',
      appId: 'test-app-id',
      clientId: 'cl_public123456789012',
      name: 'Angular SPA',
      clientType: CreateClientRequestClientTypeEnum.Public,
      builtIn: false,
      status: ClientResponseStatusEnum.Active,
      allowedOrigins: ['https://spa.example.com', 'http://localhost:3000']
    }));

    component.openCreateClientModal();
    component.createClientForm.setValue({
      name: 'Angular SPA',
      clientType: 'PUBLIC',
      allowedOrigins: 'https://spa.example.com\nhttp://localhost:3000'
    });

    component.onCreateClientSubmit();

    expect(mockClientManagementService.createClient).toHaveBeenCalledWith('test-app-id', {
      name: 'Angular SPA',
      clientType: 'PUBLIC',
      allowedOrigins: ['https://spa.example.com', 'http://localhost:3000']
    });
    expect(component.showCreateClientModal()).toBe(false);
    expect(component.showSecretModal()).toBe(false);
  });

  it('should rotate secret for confidential client and display new secret modal', () => {
    mockClientManagementService.rotateSecret.mockReturnValue(of({
      id: 'cl-uuid-2',
      clientId: 'cl_service12345678901',
      name: 'Orders Backend Service',
      clientSecret: 'newly-rotated-secret-67890'
    }));

    const client = mockClients[1];
    component.openRotateSecretModal(client);
    expect(component.showRotateSecretModal()).toBe(true);

    component.onConfirmRotateSecret();

    expect(mockClientManagementService.rotateSecret).toHaveBeenCalledWith('test-app-id', 'cl_service12345678901');
    expect(component.showRotateSecretModal()).toBe(false);
    expect(component.showSecretModal()).toBe(true);
    expect(component.revealedSecret()?.secret).toBe('newly-rotated-secret-67890');
  });

  it('should disable and enable a client', () => {
    mockClientManagementService.disableClient.mockReturnValue(of(void 0));
    mockClientManagementService.enableClient.mockReturnValue(of(void 0));

    const client = mockClients[1];
    component.openDisableClientModal(client);
    expect(component.showDisableClientModal()).toBe(true);

    component.onConfirmDisableClient();
    expect(mockClientManagementService.disableClient).toHaveBeenCalledWith('test-app-id', 'cl_service12345678901');
    expect(component.showDisableClientModal()).toBe(false);

    component.onEnableClient(client);
    expect(mockClientManagementService.enableClient).toHaveBeenCalledWith('test-app-id', 'cl_service12345678901');
  });

  it('should delete a client after confirmation', () => {
    mockClientManagementService.deleteClient.mockReturnValue(of(void 0));

    const client = mockClients[1];
    component.openDeleteClientModal(client);
    expect(component.showDeleteClientModal()).toBe(true);

    component.onConfirmDeleteClient();
    expect(mockClientManagementService.deleteClient).toHaveBeenCalledWith('test-app-id', 'cl_service12345678901');
    expect(component.showDeleteClientModal()).toBe(false);
  });
});
