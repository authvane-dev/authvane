import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AppDetailComponent } from './app-detail.component';
import { AppManagementService } from '../../../core/api/api/app-management.service';
import { SigningKeysManagementService } from '../../../core/api/api/signing-keys-management.service';
import { AppManagerManagementService } from '../../../core/api/api/app-manager-management.service';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AppResponseStatusEnum } from '../../../core/api/model/app-response';
import { ManagerResponseStatusEnum } from '../../../core/api/model/manager-response';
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
        { provide: AppManagerManagementService, useValue: mockAppManagerManagementService }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(AppDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should load app, keys, and managers on initialization', () => {
    expect(mockAppManagementService.getApp).toHaveBeenCalledWith('test-app-id');
    expect(mockSigningKeysService.listKeys).toHaveBeenCalledWith('test-app-id');
    expect(mockAppManagerManagementService.listManagers).toHaveBeenCalledWith('test-app-id');
    expect(component.app()?.name).toBe('Test App');
    expect(component.managers().length).toBe(2);
  });

  it('should switch tabs properly', () => {
    expect(component.activeTab()).toBe('settings');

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
});
