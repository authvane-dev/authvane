import { Injectable } from '@angular/core';

export interface TurnstileRenderOptions {
  sitekey: string;
  action?: string;
  callback?: (token: string) => void;
  'expired-callback'?: () => void;
  'error-callback'?: () => void;
}

export interface TurnstileApi {
  render(container: HTMLElement, options: TurnstileRenderOptions): string;
  reset(widgetId?: string): void;
  remove(widgetId?: string): void;
}

declare global {
  interface Window {
    turnstile?: TurnstileApi;
  }
}

const TURNSTILE_SCRIPT_SRC = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';

@Injectable({
  providedIn: 'root',
})
export class TurnstileLoaderService {
  private loadPromise: Promise<TurnstileApi> | null = null;

  load(): Promise<TurnstileApi> {
    if (typeof window === 'undefined' || typeof document === 'undefined') {
      return Promise.reject(new Error('Turnstile requires a browser environment'));
    }
    if (window.turnstile) {
      return Promise.resolve(window.turnstile);
    }
    if (this.loadPromise) {
      return this.loadPromise;
    }

    this.loadPromise = new Promise<TurnstileApi>((resolve, reject) => {
      const existing = document.querySelector<HTMLScriptElement>(
        `script[src="${TURNSTILE_SCRIPT_SRC}"]`,
      );
      if (existing) {
        existing.addEventListener('load', () => {
          if (window.turnstile) {
            resolve(window.turnstile);
          } else {
            this.loadPromise = null;
            reject(new Error('Turnstile API did not initialize'));
          }
        });
        existing.addEventListener('error', () => {
          this.loadPromise = null;
          reject(new Error('Failed to load Turnstile script'));
        });
        return;
      }

      const script = document.createElement('script');
      script.src = TURNSTILE_SCRIPT_SRC;
      script.async = true;
      script.defer = true;
      script.onload = () => {
        if (window.turnstile) {
          resolve(window.turnstile);
        } else {
          this.loadPromise = null;
          reject(new Error('Turnstile API did not initialize'));
        }
      };
      script.onerror = () => {
        this.loadPromise = null;
        reject(new Error('Failed to load Turnstile script'));
      };
      document.head.appendChild(script);
    });

    return this.loadPromise;
  }
}
