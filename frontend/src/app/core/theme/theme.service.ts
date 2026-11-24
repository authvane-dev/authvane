import { Injectable, signal } from '@angular/core';

export type ThemeMode = 'system' | 'light' | 'dark';

const STORAGE_KEY = 'authvane_theme_mode';
const MODES: ThemeMode[] = ['system', 'light', 'dark'];

@Injectable({ providedIn: 'root' })
export class ThemeService {
  readonly mode = signal<ThemeMode>('system');

  private mediaQuery: MediaQueryList | null = null;

  init(): void {
    this.mediaQuery =
      typeof window !== 'undefined' && window.matchMedia
        ? window.matchMedia('(prefers-color-scheme: dark)')
        : null;
    this.mediaQuery?.addEventListener('change', () => this.apply());
    this.mode.set(this.readStoredMode());
    this.apply();
  }

  setMode(mode: ThemeMode): void {
    this.mode.set(mode);
    try {
      localStorage.setItem(STORAGE_KEY, mode);
    } catch {
      // Storage may be unavailable; the mode still applies for this page load
    }
    this.apply();
  }

  cycle(): void {
    const next = MODES[(MODES.indexOf(this.mode()) + 1) % MODES.length];
    this.setMode(next);
  }

  isDark(): boolean {
    const mode = this.mode();
    return mode === 'dark' || (mode === 'system' && !!this.mediaQuery?.matches);
  }

  private apply(): void {
    document.documentElement.classList.toggle('dark', this.isDark());
  }

  private readStoredMode(): ThemeMode {
    try {
      const stored = localStorage.getItem(STORAGE_KEY);
      return MODES.includes(stored as ThemeMode) ? (stored as ThemeMode) : 'system';
    } catch {
      return 'system';
    }
  }
}
