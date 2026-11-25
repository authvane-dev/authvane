import { Locator, Page, expect } from '@playwright/test';
import { APP_REFRESH_KEY_PREFIX, PLATFORM_REFRESH_KEY } from './env';

export async function openWithPlatformSession(
  page: Page,
  refreshToken: string,
  path: string,
): Promise<void> {
  await page.goto('/platform/login');
  await page.evaluate(
    ([key, value]) => window.localStorage.setItem(key, value),
    [PLATFORM_REFRESH_KEY, refreshToken],
  );
  await page.goto(path);
}

export async function openWithAppSession(
  page: Page,
  appSlug: string,
  refreshToken: string,
  path: string,
): Promise<void> {
  await page.goto(`/${appSlug}/login`);
  await page.evaluate(
    ([key, value]) => window.localStorage.setItem(key, value),
    [`${APP_REFRESH_KEY_PREFIX}${appSlug}`, refreshToken],
  );
  await page.goto(path);
}

export async function readStoredRefreshToken(page: Page, key: string): Promise<string | null> {
  return page.evaluate((storageKey) => window.localStorage.getItem(storageKey), key);
}

export async function signInPlatform(page: Page, email: string, password: string): Promise<void> {
  await page.goto('/platform/login');
  await page.getByLabel('Email', { exact: true }).fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
}

export async function signInTenantConsole(
  page: Page,
  appSlug: string,
  email: string,
  password: string,
): Promise<void> {
  await page.goto(`/${appSlug}/login`);
  await page.getByLabel('Email', { exact: true }).fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
}

export async function signOut(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Account menu', exact: true }).click();
  await page.getByRole('menuitem', { name: 'Sign out', exact: true }).click();
}

export function pageHeading(page: Page, name: string): Locator {
  return page.getByRole('heading', { level: 1, name, exact: true });
}

export function dialog(page: Page, title: string): Locator {
  return page.getByRole('dialog', { name: title, exact: true });
}

export function alertWithTitle(page: Page, title: string): Locator {
  return page.getByRole('alert').filter({ hasText: title });
}

export function statusWithTitle(page: Page, title: string): Locator {
  return page.getByRole('status').filter({ hasText: title });
}

export async function chooseRowAction(
  page: Page,
  menuLabel: string,
  actionLabel: string,
): Promise<void> {
  await page.getByRole('button', { name: menuLabel, exact: true }).click();
  await page.getByRole('menuitem', { name: actionLabel, exact: true }).click();
}

export async function confirmInDialog(
  page: Page,
  title: string,
  confirmLabel: string,
  typedConfirmation?: string,
): Promise<void> {
  const confirm = dialog(page, title);
  if (typedConfirmation) {
    await confirm.getByRole('textbox').fill(typedConfirmation);
  }
  await confirm.getByRole('button', { name: confirmLabel, exact: true }).click();
}

export function dismissButtons(page: Page): Locator {
  return page.getByRole('button', { name: 'Dismiss notification', exact: true });
}

export function toastRegion(page: Page): Locator {
  return page.getByRole('status').filter({ has: dismissButtons(page) });
}

export async function expectToast(page: Page, message: string): Promise<void> {
  await expect(toastRegion(page).getByText(message, { exact: true })).toBeVisible();
}

export function collectCspViolations(page: Page): string[] {
  const violations: string[] = [];
  page.on('console', (message) => {
    if (message.text().includes('Content Security Policy')) {
      violations.push(message.text());
    }
  });
  return violations;
}

export async function expireAccessTokenOnce(
  page: Page,
  matches: (url: URL) => boolean,
): Promise<void> {
  let expired = false;
  await page.route(
    (url) => matches(url),
    async (route) => {
      if (!expired && route.request().method() === 'GET') {
        expired = true;
        await route.continue({
          headers: { ...route.request().headers(), authorization: 'Bearer expired.e2e.token' },
        });
        return;
      }
      await route.continue();
    },
  );
}

export async function failRequests(
  page: Page,
  method: string,
  matches: (url: URL) => boolean,
): Promise<{ count: () => number }> {
  let count = 0;
  await page.route(
    (url) => matches(url),
    async (route) => {
      if (route.request().method() === method) {
        count += 1;
        await route.abort('connectionrefused');
        return;
      }
      await route.continue();
    },
  );
  return { count: () => count };
}
