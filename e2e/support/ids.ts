import { randomBytes } from 'node:crypto';
import { E2E_EMAIL_DOMAIN } from './env';

export function uid(): string {
  return `${Date.now().toString(36)}${randomBytes(3).toString('hex')}`;
}

export function uniqueEmail(prefix: string): string {
  return `${prefix}-${uid()}@${E2E_EMAIL_DOMAIN}`;
}

export function uniqueSlug(prefix = 'e2e'): string {
  return `${prefix}-${uid()}`;
}

export function uniqueName(prefix: string): string {
  return `${prefix} ${uid()}`;
}
