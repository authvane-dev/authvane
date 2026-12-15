export interface AppEnvironment {
  production: boolean;
  apiUrl: string;
  turnstileSiteKey: string;
  platformSignupEnabled: boolean;
  emailDeliveryEnabled: boolean;
}

declare global {
  interface Window {
    __env?: {
      production?: boolean;
      apiUrl?: string;
      turnstileSiteKey?: string;
      platformSignupEnabled?: boolean;
      emailDeliveryEnabled?: boolean;
    };
  }
}

const browserWindow = typeof window !== 'undefined' ? window : ({} as Window);
const env = browserWindow.__env || {};

export function getTurnstileSiteKey(): string {
  if (typeof window === 'undefined') {
    return '';
  }
  return (window.__env?.turnstileSiteKey ?? '').trim();
}

export const environment: AppEnvironment = {
  production: env.production ?? false,
  apiUrl: env.apiUrl || 'http://localhost:8080',
  turnstileSiteKey: (env.turnstileSiteKey ?? '').trim(),
  platformSignupEnabled: env.platformSignupEnabled ?? true,
  emailDeliveryEnabled: env.emailDeliveryEnabled ?? true,
};
