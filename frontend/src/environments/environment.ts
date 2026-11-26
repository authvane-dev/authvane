export interface AppEnvironment {
  production: boolean;
  apiUrl: string;
}

declare global {
  interface Window {
    __env?: {
      production?: boolean;
      apiUrl?: string;
    };
  }
}

const browserWindow = typeof window !== 'undefined' ? window : ({} as Window);
const env = browserWindow.__env || {};

export const environment: AppEnvironment = {
  production: env.production ?? false,
  apiUrl: env.apiUrl || 'http://localhost:8080',
};
