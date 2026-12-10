import { test, expect } from '../support/fixtures';
import {
  collectCspViolations,
  signInPlatform,
  signInTenantConsole,
  signOut,
  pageHeading,
  openWithPlatformSession,
} from '../support/browser';
import {
  createOwnerWithApp,
  createPublicClient,
  createTenant,
  createTenantManager,
  createPermission,
  registerEndUser,
} from '../support/scenario';
import {
  MAIL_SUBJECTS,
  countMessages,
  extractToken,
  extractTokenLink,
  waitForLatestMessage,
  waitForMessages,
} from '../support/mailpit';
import { DEFAULT_PASSWORD, PUBLIC_CLIENT_ORIGIN } from '../support/env';
import { expectOk, expectProblem } from '../support/api';

test('SEC-01 runs the main console flows without CSP violations', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  const violations = collectCspViolations(page);

  await signInPlatform(page, ctx.owner.email, ctx.owner.password);
  await expect(pageHeading(page, 'Applications')).toBeVisible();

  await page.getByRole('link', { name: ctx.app.name, exact: true }).click();

  const sectionsNav = page.getByRole('navigation', { name: 'Application sections' });

  const sections = [
    { name: 'Managers', heading: 'Managers' },
    { name: 'Clients', heading: 'Clients' },
    { name: 'Permissions', heading: 'Permissions' },
    { name: 'Role templates', heading: 'Role templates' },
    { name: 'Tenants', heading: 'Tenants' },
    { name: 'Signing keys', heading: 'Signing keys' },
    { name: 'Audit events', heading: 'Audit events' },
    { name: 'Settings', heading: 'General' },
  ];

  for (const s of sections) {
    await sectionsNav.getByRole('link', { name: s.name }).click();
    await expect(page.getByRole('heading', { level: 2, name: s.heading, exact: true })).toBeVisible();
  }

  const themeBtn = page.getByRole('button', { name: /^Theme: / });
  await themeBtn.click();
  await page.getByRole('menuitemradio', { name: 'Dark' }).click();
  await expect(page.locator('html')).toHaveClass(/dark/);

  await themeBtn.click();
  await page.getByRole('menuitemradio', { name: 'Light' }).click();
  await expect(page.locator('html')).not.toHaveClass(/dark/);

  await signOut(page);

  await signInTenantConsole(page, ctx.app.slug, tm.email, tm.password);
  await expect(pageHeading(page, 'Overview')).toBeVisible();

  const tenantNav = page.getByRole('navigation', { name: 'Main' });
  const tenantSections = [
    { name: 'Users & members', heading: 'Users & members' },
    { name: 'Roles & permissions', heading: 'Roles & permissions' },
    { name: 'Settings', heading: 'Settings' },
  ];

  for (const ts of tenantSections) {
    await tenantNav.getByRole('link', { name: ts.name }).click();
    await expect(pageHeading(page, ts.heading)).toBeVisible();
  }

  await signOut(page);

  expect(violations).toEqual([]);
});

test('AUD-01 lists, filters and pages audit events', async ({ page, api }) => {
  test.slow();
  const ctx = await createOwnerWithApp(api);

  for (let i = 0; i < 21; i++) {
    await createTenant(api, ctx);
  }
  await createPermission(api, ctx);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/audit-events`,
  );

  await expect(page.getByRole('table')).toBeVisible();
  await expect(page.getByText('Page 1 of 2').first()).toBeVisible();
  await expect(page.getByText(`APP_MANAGER:${ctx.owner.managerId}`).first()).toBeVisible();

  await page.getByRole('button', { name: 'Next page', exact: true }).first().click();
  await expect(page.getByText('Page 2 of 2').first()).toBeVisible();

  await page.getByLabel('Event type', { exact: true }).selectOption('TENANT_CREATED');
  await page.getByRole('button', { name: 'Apply filters', exact: true }).click();

  await expect(page.getByText('21 events').first()).toBeVisible();
  await expect(page.getByRole('table').getByText('PERMISSION_CREATED')).toHaveCount(0);

  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  const tomorrowStr = `${tomorrow.toISOString().slice(0, 10)}T00:00`;

  await page.getByLabel('From', { exact: true }).fill(tomorrowStr);
  await page.getByRole('button', { name: 'Apply filters', exact: true }).click();

  await expect(page.getByText('No audit events found')).toBeVisible();

  await page.getByRole('button', { name: 'Reset', exact: true }).click();
  await expect(page.getByText('Page 1 of 2').first()).toBeVisible();
});

test('OBS-03 returns a trace id in problem details', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);

  const res = await api.platformLogin(ctx.owner.email, 'WrongPassword12345');
  await expectProblem(res, 401, 'invalid_credentials');

  const contentType = res.headers()['content-type'] ?? '';
  expect(contentType).toContain('application/problem+json');

  const body = (await res.json()) as { traceId?: string };
  expect(body.traceId).toBeTruthy();
  expect(typeof body.traceId).toBe('string');
});

test('SEC-02 locks app user after 10 wrong passwords and unlocks via password reset', async ({
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);

  for (let i = 0; i < 10; i++) {
    const failed = await api.appLogin(
      ctx.app.slug,
      { clientId: client.clientId, email: user.email, password: `WrongPass${i}!` },
      PUBLIC_CLIENT_ORIGIN,
    );
    await expectProblem(failed, 401, 'invalid_credentials');
  }

  // Correct password is rejected while locked
  const lockedAttempt = await api.appLogin(
    ctx.app.slug,
    { clientId: client.clientId, email: user.email, password: user.password },
    PUBLIC_CLIENT_ORIGIN,
  );
  await expectProblem(lockedAttempt, 401, 'invalid_credentials');

  // Reset password through Mailpit unlocks immediately
  const forgotRes = await api.appForgotPassword(ctx.app.slug, client.clientId, user.email);
  expect(forgotRes.status()).toBe(202);
  const resetMail = await waitForLatestMessage(user.email, MAIL_SUBJECTS.appResetPassword);
  const resetToken = extractToken(extractTokenLink(resetMail));

  const newPassword = 'UnlockedPassword123!';
  const resetRes = await api.appResetPassword(ctx.app.slug, resetToken, newPassword);
  expect(resetRes.status()).toBe(204);

  const afterReset = await api.appLogin(
    ctx.app.slug,
    { clientId: client.clientId, email: user.email, password: newPassword },
    PUBLIC_CLIENT_ORIGIN,
  );
  await expectOk(afterReset);
});

test('SEC-03 throttles forgot-password emails after 3 requests per recipient', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);

  for (let i = 0; i < 4; i++) {
    const res = await api.appForgotPassword(ctx.app.slug, client.clientId, user.email);
    expect(res.status()).toBe(202);
  }

  await waitForMessages(user.email, MAIL_SUBJECTS.appResetPassword, 3);
  await new Promise((resolve) => setTimeout(resolve, 1500));
  expect(await countMessages(user.email, MAIL_SUBJECTS.appResetPassword)).toBe(3);
});
