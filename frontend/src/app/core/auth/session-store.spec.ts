import { TestBed } from '@angular/core/testing';
import { SessionStore } from './session-store';

describe('SessionStore', () => {
  let store: SessionStore;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [SessionStore],
    });
    store = TestBed.inject(SessionStore);
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('should maintain platform session independently of app sessions', () => {
    store.setPlatformSession('platform-access-token', 'platform-refresh-token');

    expect(store.getPlatformAccessToken()).toBe('platform-access-token');
    expect(store.getPlatformRefreshToken()).toBe('platform-refresh-token');
    expect(store.hasPlatformSession()).toBe(true);

    // App session should still be empty
    expect(store.getAppAccessToken('my-app')).toBeNull();
    expect(store.getAppRefreshToken('my-app')).toBeNull();
    expect(store.hasAppSession('my-app')).toBe(false);
  });

  it('should maintain distinct app sessions per appSlug', () => {
    store.setAppSession('app-a', 'access-token-a', 'refresh-token-a');
    store.setAppSession('app-b', 'access-token-b', 'refresh-token-b');

    expect(store.getAppAccessToken('app-a')).toBe('access-token-a');
    expect(store.getAppRefreshToken('app-a')).toBe('refresh-token-a');

    expect(store.getAppAccessToken('app-b')).toBe('access-token-b');
    expect(store.getAppRefreshToken('app-b')).toBe('refresh-token-b');

    // Clearing app-a should not affect app-b
    store.clearAppSession('app-a');
    expect(store.getAppAccessToken('app-a')).toBeNull();
    expect(store.getAppRefreshToken('app-a')).toBeNull();
    expect(store.getAppAccessToken('app-b')).toBe('access-token-b');
    expect(store.getAppRefreshToken('app-b')).toBe('refresh-token-b');
  });

  it('should clear platform session without affecting app sessions', () => {
    store.setPlatformSession('plat-token', 'plat-refresh');
    store.setAppSession('my-app', 'app-token', 'app-refresh');

    store.clearPlatformSession();

    expect(store.getPlatformAccessToken()).toBeNull();
    expect(store.getPlatformRefreshToken()).toBeNull();
    expect(store.hasPlatformSession()).toBe(false);

    expect(store.getAppAccessToken('my-app')).toBe('app-token');
    expect(store.getAppRefreshToken('my-app')).toBe('app-refresh');
    expect(store.hasAppSession('my-app')).toBe(true);
  });

  it('should clear all sessions when clearAllSessions is invoked', () => {
    store.setPlatformSession('plat-token', 'plat-refresh');
    store.setAppSession('app-1', 'app-1-token', 'app-1-refresh');
    store.setAppSession('app-2', 'app-2-token', 'app-2-refresh');

    store.clearAllSessions();

    expect(store.hasPlatformSession()).toBe(false);
    expect(store.hasAppSession('app-1')).toBe(false);
    expect(store.hasAppSession('app-2')).toBe(false);
  });

  it('clearing the app session resets the matching active scope', () => {
    store.setAppSession('app-a', 'token-a', 'refresh-a');
    store.setActiveScope({ kind: 'app', appSlug: 'app-a' });
    expect(store.getActiveScope()).toEqual({ kind: 'app', appSlug: 'app-a' });

    store.clearAppSession('app-b');
    expect(store.getActiveScope()).toEqual({ kind: 'app', appSlug: 'app-a' });

    store.clearAppSession('app-a');
    expect(store.getActiveScope()).toBeNull();
  });

  it('clearing the platform session resets the platform scope', () => {
    store.setPlatformSession('token-p', 'refresh-p');
    store.setActiveScope({ kind: 'platform' });
    expect(store.getActiveScope()).toEqual({ kind: 'platform' });

    store.clearPlatformSession();
    expect(store.getActiveScope()).toBeNull();
  });
});
