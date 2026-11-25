export const CONSOLE_URL = process.env.E2E_CONSOLE_URL ?? 'http://localhost:4200';
export const API_URL = process.env.E2E_API_URL ?? 'http://localhost:8080';
export const BACKEND_HEALTH_URL =
  process.env.E2E_BACKEND_HEALTH_URL ?? 'http://localhost:8090/actuator/health';
export const MAILPIT_URL = process.env.E2E_MAILPIT_URL ?? 'http://localhost:8025';
export const DATABASE_URL =
  process.env.E2E_DATABASE_URL ?? 'postgres://authvane:authvane@localhost:5432/authvane';

export const E2E_EMAIL_DOMAIN = 'e2e.test';
export const DEFAULT_PASSWORD = 'Password12345';
export const PUBLIC_CLIENT_ORIGIN = 'http://localhost:3000';

export const PLATFORM_REFRESH_KEY = 'authvane_refresh_token_platform';
export const APP_REFRESH_KEY_PREFIX = 'authvane_refresh_token_app_';
