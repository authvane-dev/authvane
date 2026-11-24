import { Injectable, signal } from '@angular/core';

export type SessionScope = { kind: 'platform' } | { kind: 'app'; appSlug: string };
export type SessionType = 'platform' | 'app';

@Injectable({
  providedIn: 'root',
})
export class SessionStore {
  // In-memory access tokens (never in localStorage)
  private platformAccessToken = signal<string | null>(null);
  private activeScope = signal<SessionScope | null>(null);
  private appAccessTokens = new Map<string, string>();

  private readonly PLATFORM_REFRESH_KEY = 'authvane_refresh_token_platform';
  private readonly APP_REFRESH_KEY_PREFIX = 'authvane_refresh_token_app_';

  setActiveScope(scope: SessionScope | null): void {
    this.activeScope.set(scope);
  }

  getActiveScope(): SessionScope | null {
    return this.activeScope();
  }

  // --- Platform Session ---

  setPlatformSession(accessToken: string, refreshToken?: string): void {
    this.platformAccessToken.set(accessToken);
    if (refreshToken) {
      this.safeLocalStorageSet(this.PLATFORM_REFRESH_KEY, refreshToken);
    }
  }

  getPlatformAccessToken(): string | null {
    return this.platformAccessToken();
  }

  getPlatformRefreshToken(): string | null {
    return this.safeLocalStorageGet(this.PLATFORM_REFRESH_KEY);
  }

  clearPlatformSession(): void {
    this.platformAccessToken.set(null);
    this.safeLocalStorageRemove(this.PLATFORM_REFRESH_KEY);
    if (this.activeScope()?.kind === 'platform') {
      this.activeScope.set(null);
    }
  }

  hasPlatformSession(): boolean {
    return !!this.platformAccessToken() || !!this.getPlatformRefreshToken();
  }

  // --- App Session ---

  setAppSession(appSlug: string, accessToken: string, refreshToken?: string): void {
    this.appAccessTokens.set(appSlug, accessToken);
    if (refreshToken) {
      this.safeLocalStorageSet(this.getAppRefreshKey(appSlug), refreshToken);
    }
  }

  getAppAccessToken(appSlug: string): string | null {
    return this.appAccessTokens.get(appSlug) ?? null;
  }

  getAppRefreshToken(appSlug: string): string | null {
    return this.safeLocalStorageGet(this.getAppRefreshKey(appSlug));
  }

  clearAppSession(appSlug: string): void {
    const scope = this.activeScope();
    if (scope?.kind === 'app' && scope.appSlug === appSlug) {
      this.activeScope.set(null);
    }
    this.appAccessTokens.delete(appSlug);
    this.safeLocalStorageRemove(this.getAppRefreshKey(appSlug));
  }

  hasAppSession(appSlug: string): boolean {
    return !!this.getAppAccessToken(appSlug) || !!this.getAppRefreshToken(appSlug);
  }

  clearAllSessions(): void {
    this.clearPlatformSession();
    const appKeys: string[] = [];
    try {
      for (let i = 0; i < localStorage.length; i++) {
        const key = localStorage.key(i);
        if (key && key.startsWith(this.APP_REFRESH_KEY_PREFIX)) {
          appKeys.push(key);
        }
      }
      for (const k of appKeys) {
        localStorage.removeItem(k);
      }
    } catch {
      // Ignore storage errors
    }
    this.appAccessTokens.clear();
  }

  private getAppRefreshKey(appSlug: string): string {
    return `${this.APP_REFRESH_KEY_PREFIX}${appSlug}`;
  }

  private safeLocalStorageSet(key: string, value: string): void {
    try {
      localStorage.setItem(key, value);
    } catch {
      // Storage might be restricted or full
    }
  }

  private safeLocalStorageGet(key: string): string | null {
    try {
      return localStorage.getItem(key);
    } catch {
      return null;
    }
  }

  private safeLocalStorageRemove(key: string): void {
    try {
      localStorage.removeItem(key);
    } catch {
      // Ignore storage removal errors
    }
  }
}
