import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { TenantDetailStore } from './tenant-detail.store';
import { PlatformAppService, PlatformTenantService } from '../../../../../services/platform';
import { AppResponse, RoleResponse, TenantResponse } from '../../../../../core/api/model/models';

describe('TenantDetailStore', () => {
  let store: TenantDetailStore;
  let appService: { getApp: ReturnType<typeof vi.fn> };
  let tenantService: {
    getTenant: ReturnType<typeof vi.fn>;
    listAllRoles: ReturnType<typeof vi.fn>;
  };

  const mockApp: AppResponse = {
    id: 'a1',
    name: 'App One',
    slug: 'app-one',
  };

  const mockTenant: TenantResponse = {
    id: 't1',
    appId: 'a1',
    name: 'Tenant One',
    slug: 'tenant-one',
    status: 'ACTIVE' as any,
  };

  const mockRoles: RoleResponse[] = [{ id: 'r1', name: 'Role One', builtIn: false }];

  beforeEach(() => {
    appService = {
      getApp: vi.fn().mockReturnValue(of(mockApp)),
    };
    tenantService = {
      getTenant: vi.fn().mockReturnValue(of(mockTenant)),
      listAllRoles: vi.fn().mockReturnValue(of(mockRoles)),
    };

    TestBed.configureTestingModule({
      providers: [
        TenantDetailStore,
        { provide: PlatformAppService, useValue: appService },
        { provide: PlatformTenantService, useValue: tenantService },
      ],
    });

    store = TestBed.inject(TenantDetailStore);
  });

  it('1. load("a1", "t1") sends 3 requests once and subsequent call with same args does not resend', () => {
    store.load('a1', 't1');

    expect(appService.getApp).toHaveBeenCalledTimes(1);
    expect(tenantService.getTenant).toHaveBeenCalledTimes(1);
    expect(tenantService.listAllRoles).toHaveBeenCalledTimes(1);

    expect(store.app()).toEqual(mockApp);
    expect(store.tenant()).toEqual(mockTenant);
    expect(store.roles()).toEqual(mockRoles);

    // Second call with same parameters
    store.load('a1', 't1');
    expect(appService.getApp).toHaveBeenCalledTimes(1);
    expect(tenantService.getTenant).toHaveBeenCalledTimes(1);
    expect(tenantService.listAllRoles).toHaveBeenCalledTimes(1);
  });

  it('2. reloadTenant only queries getTenant', () => {
    store.load('a1', 't1');
    store.reloadTenant();

    expect(tenantService.getTenant).toHaveBeenCalledTimes(2);
    expect(appService.getApp).toHaveBeenCalledTimes(1);
    expect(tenantService.listAllRoles).toHaveBeenCalledTimes(1);
  });
});
