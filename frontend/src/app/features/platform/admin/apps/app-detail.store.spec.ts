import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AppDetailStore } from './app-detail.store';
import { PlatformAppService } from '../../../../services/platform';
import { MeService } from '../../../../core/api/api/me.service';
import { AppResponse, MeResponse } from '../../../../core/api/model/models';

describe('AppDetailStore', () => {
  let store: AppDetailStore;
  let appService: { getApp: ReturnType<typeof vi.fn> };
  let meService: { me: ReturnType<typeof vi.fn> };

  const mockApp: AppResponse = {
    id: 'a1',
    name: 'App One',
    slug: 'app-one',
    status: 'ACTIVE' as any,
    primaryOwner: true,
  };

  const mockMe: MeResponse = {
    id: 'u1',
    email: 'admin@test.com',
  };

  beforeEach(() => {
    appService = {
      getApp: vi.fn().mockReturnValue(of(mockApp)),
    };
    meService = {
      me: vi.fn().mockReturnValue(of(mockMe)),
    };

    TestBed.configureTestingModule({
      providers: [
        AppDetailStore,
        { provide: PlatformAppService, useValue: appService },
        { provide: MeService, useValue: meService },
      ],
    });

    store = TestBed.inject(AppDetailStore);
  });

  it('load("a1") calls getApp("a1") and me()', () => {
    store.load('a1');

    expect(appService.getApp).toHaveBeenCalledWith('a1');
    expect(meService.me).toHaveBeenCalled();
    expect(store.app()).toEqual(mockApp);
    expect(store.me()).toEqual(mockMe);
    expect(store.isPrimaryOwner()).toBe(true);
    expect(store.isActive()).toBe(true);
  });

  it('calling load("a1") with the same appId when app is already loaded does not send new requests', () => {
    store.load('a1');
    expect(appService.getApp).toHaveBeenCalledTimes(1);
    expect(meService.me).toHaveBeenCalledTimes(1);

    store.load('a1');
    expect(appService.getApp).toHaveBeenCalledTimes(1);
    expect(meService.me).toHaveBeenCalledTimes(1);
  });

  it('reload() sends a new getApp request on each invocation', () => {
    store.load('a1');
    expect(appService.getApp).toHaveBeenCalledTimes(1);

    store.reload();
    expect(appService.getApp).toHaveBeenCalledTimes(2);

    store.reload();
    expect(appService.getApp).toHaveBeenCalledTimes(3);
  });
});
