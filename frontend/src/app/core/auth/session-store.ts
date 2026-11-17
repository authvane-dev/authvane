import { Injectable, signal } from '@angular/core';

export type SessionType = 'platform' | 'app';

@Injectable({
  providedIn: 'root',
})
export class SessionStore {
  // In-memory access tokens (never in localStorage)
  private platformAccessToken = signal<string | null>(null);
  private currentAppSlug = signal<string | null>(null);
  private appAccessTokens = new Map<string, string>();

  private readonly PLATFORM_REFRESH_KEY = 'uaa_refresh_token_platform';
  private readonly APP_REFRESH_KEY_PREFIX = 'uaa_refresh_token_app_';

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
  }

  hasPlatformSession(): boolean {
    return !!this.platformAccessToken() || !!this.getPlatformRefreshToken();
  }

  // --- App Session ---

  setCurrentAppSlug(slug: string | null): void {
    this.currentAppSlug.set(slug);
  }

  getCurrentAppSlug(): string | null {
    return this.currentAppSlug();
  }

  setAppSession(appSlug: string, accessToken: string, refreshToken?: string): void {
    this.currentAppSlug.set(appSlug);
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
    if (this.currentAppSlug() === appSlug) {
      this.currentAppSlug.set(null);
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
