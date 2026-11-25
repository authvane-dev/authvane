import { test, expect } from '../support/fixtures';
import {
  openWithPlatformSession,
  openWithAppSession,
  signInPlatform,
  failRequests,
  dialog,
  statusWithTitle,
} from '../support/browser';
import {
  createOwnerWithApp,
  createTenant,
  createTenantManager,
  signupPlatformAccount,
} from '../support/scenario';

test('ERR-01 retries a failed GET and shows a single toast', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/managers`,
  );
  await expect(page.getByRole('row', { name: new RegExp(ctx.owner.email) })).toBeVisible();

  const failHandle = await failRequests(
    page,
    'GET',
    (url) => url.pathname === `/api/v1/apps/${ctx.app.id}/clients`,
  );

  const sectionsNav = page.getByRole('navigation', { name: 'Application sections' });
  await sectionsNav.getByRole('link', { name: 'Clients' }).click();

  await expect(
    page.getByRole('status').getByText('Cannot reach the server. Please check your connection.'),
  ).toBeVisible();
  await expect(page.getByRole('button', { name: 'Dismiss notification' })).toHaveCount(1);
  expect(failHandle.count()).toBe(3);

  await expect(page.getByText("Couldn't load clients")).toBeVisible();
  await expect(page.getByRole('button', { name: 'Try again', exact: true })).toBeVisible();
});

test('ERR-02 does not retry a failed write request', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/roles`,
  );

  const failHandle = await failRequests(page, 'POST', (url) => url.pathname.endsWith('/roles'));

  await page.getByRole('button', { name: 'Create role', exact: true }).click();
  const createModal = dialog(page, 'Create role');
  await createModal.getByLabel('Role name', { exact: true }).fill('AUDITOR');
  await createModal.getByRole('button', { name: 'Create role', exact: true }).click();

  expect(failHandle.count()).toBe(1);
  await expect(
    page.getByRole('status').getByText('Cannot reach the server. Please check your connection.'),
  ).toBeVisible();
  await expect(page.getByRole('button', { name: 'Dismiss notification' })).toHaveCount(1);
});

test('ERR-03 shows context errors inline without a toast', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const unverified = await signupPlatformAccount(api);

  // Step 1: Wrong password
  await signInPlatform(page, ctx.owner.email, 'WrongPassword12345');
  await expect(page.getByText("Couldn't sign you in")).toBeVisible();
  await expect(page.getByRole('button', { name: 'Dismiss notification' })).toHaveCount(0);

  // Step 2: Unverified account
  await signInPlatform(page, unverified.email, unverified.password);
  await expect(statusWithTitle(page, 'Account not verified')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Dismiss notification' })).toHaveCount(0);

  // Step 3: Duplicate tenant slug
  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants`,
  );
  await page.getByRole('button', { name: 'Create tenant', exact: true }).click();
  const tenantModal = dialog(page, 'Create tenant');
  await tenantModal.getByLabel('Tenant name *', { exact: true }).fill('Duplicate Tenant');
  await tenantModal.getByLabel('Slug *', { exact: true }).fill(tenant.slug);
  await tenantModal.getByRole('button', { name: 'Create tenant', exact: true }).click();

  await expect(
    page.getByText('This slug is already taken. Please choose another one.'),
  ).toHaveCount(1);
  await expect(page.getByRole('button', { name: 'Dismiss notification' })).toHaveCount(0);
});

test('ERR-04 shows empty and error states and recovers on retry', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/role-templates`,
  );
  await expect(page.getByText('No role templates yet')).toBeVisible();

  const sectionsNav = page.getByRole('navigation', { name: 'Application sections' });
  await sectionsNav.getByRole('link', { name: 'Permissions' }).click();
  await expect(page.getByText('No permissions yet')).toBeVisible();

  await failRequests(page, 'GET', (url) => url.pathname === `/api/v1/apps/${ctx.app.id}/clients`);

  await sectionsNav.getByRole('link', { name: 'Clients' }).click();
  await expect(page.getByText("Couldn't load clients")).toBeVisible();
  const tryAgainBtn = page.getByRole('button', { name: 'Try again', exact: true });
  await expect(tryAgainBtn).toBeVisible();

  await page.unrouteAll({ behavior: 'wait' });
  await tryAgainBtn.click();

  await expect(page.getByRole('row', { name: /Authvane Console/ })).toBeVisible();
});
