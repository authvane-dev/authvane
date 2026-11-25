import type { Page } from '@playwright/test';
import { test, expect } from '../support/fixtures';
import {
  openWithPlatformSession,
  openWithAppSession,
  confirmInDialog,
  dialog,
  signInPlatform,
  pageHeading,
} from '../support/browser';
import {
  createOwnerWithApp,
  createTenant,
  createTenantManager,
  createRole,
  createPermission,
  createConfidentialClient,
  createRoleTemplate,
  inviteManager,
  createAppForOwner,
  inviteEndUser,
} from '../support/scenario';
import { uniqueEmail, uniqueSlug } from '../support/ids';
import { expectProblem } from '../support/api';

async function openAndReadFirstPage(
  page: Page,
  path: string,
  apiPathSuffix: string,
): Promise<{ content: unknown[]; totalElements: number }> {
  const response = page.waitForResponse(
    (candidate) =>
      candidate.request().method() === 'GET' &&
      candidate.status() === 200 &&
      (candidate.request().resourceType() === 'fetch' || candidate.request().resourceType() === 'xhr') &&
      candidate.url().includes('size=20') &&
      new URL(candidate.url()).pathname.endsWith(apiPathSuffix),
  );
  await page.goto(path);
  return (await (await response).json()) as { content: unknown[]; totalElements: number };
}

test('PAG-01 pages every management table', async ({ page, api }) => {
  test.slow();
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);

  for (let i = 0; i < 24; i++) {
    await createRole(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id);
  }
  for (let i = 0; i < 25; i++) {
    await createPermission(api, ctx);
  }
  for (let i = 0; i < 20; i++) {
    await createConfidentialClient(api, ctx);
  }
  for (let i = 0; i < 21; i++) {
    await createRoleTemplate(api, ctx, `tpl-${i}`, []);
  }
  for (let i = 0; i < 21; i++) {
    await inviteManager(api, ctx);
  }
  for (let i = 0; i < 21; i++) {
    await api.post(
      `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
      ctx.owner.tokens.accessToken,
      { email: uniqueEmail('tm-invite') },
    );
  }
  for (let i = 0; i < 20; i++) {
    await createAppForOwner(api, ctx);
  }
  for (let i = 0; i < 20; i++) {
    await api.post(
      `/api/v1/apps/${ctx.app.id}/signing-keys/rotate`,
      ctx.owner.tokens.accessToken,
      {},
    );
  }

  await signInPlatform(page, ctx.owner.email, ctx.owner.password);
  await expect(pageHeading(page, 'Applications')).toBeVisible();

  const screens = [
    {
      path: `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/roles`,
      suffix: '/roles',
      label: 'roles',
      total: 25,
    },
    {
      path: `/admin/apps/${ctx.app.id}/permissions`,
      suffix: '/permissions',
      label: 'permissions',
      total: 25,
    },
    {
      path: `/admin/apps`,
      suffix: '/api/v1/apps',
      label: 'applications',
      total: 21,
    },
    {
      path: `/admin/apps/${ctx.app.id}/managers`,
      suffix: '/managers',
      label: 'managers',
      total: 22,
    },
    {
      path: `/admin/apps/${ctx.app.id}/clients`,
      suffix: '/clients',
      label: 'clients',
      total: 21,
    },
    {
      path: `/admin/apps/${ctx.app.id}/role-templates`,
      suffix: '/role-templates',
      label: 'role templates',
      total: 21,
    },
    {
      path: `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
      suffix: '/tenant-managers',
      label: 'tenant managers',
      total: 21,
    },
    {
      path: `/admin/apps/${ctx.app.id}/signing-keys`,
      suffix: '/signing-keys',
      label: 'keys',
      total: 21,
    },
  ];

  for (const s of screens) {
    const data = await openAndReadFirstPage(page, s.path, s.suffix);
    expect(data.content.length).toBe(20);
    expect(data.totalElements).toBe(s.total);
    await expect(page.getByText(`${s.total} ${s.label}`).first()).toBeVisible();
    await expect(page.getByText('Page 1 of 2').first()).toBeVisible();

    await page.getByRole('button', { name: 'Next page', exact: true }).first().click();
    await expect(page.getByText('Page 2 of 2').first()).toBeVisible();
  }

  // Step 9: Delete permission on page 2
  await openAndReadFirstPage(page, `/admin/apps/${ctx.app.id}/permissions`, '/permissions');
  await page.getByRole('button', { name: 'Next page', exact: true }).first().click();
  await expect(page.getByText('Page 2 of 2').first()).toBeVisible();

  const firstRow = page.getByRole('row').nth(1);
  await firstRow.getByRole('button', { name: /^Actions for / }).click();
  await page.getByRole('menuitem', { name: 'Delete' }).click();
  await confirmInDialog(page, 'Delete permission', 'Delete');

  await expect(page.getByText('24 permissions').first()).toBeVisible();
  await expect(page.getByText('Page 2 of 2').first()).toBeVisible();
});

test('PAG-02 loads every permission into the pickers', async ({ browser, page, api }) => {
  test.slow();
  const ctx = await createOwnerWithApp(api);

  for (let i = 0; i < 110; i++) {
    await createPermission(api, ctx);
  }

  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const billingRole = await createRole(
    api,
    tm.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    'BILLING',
  );
  await inviteEndUser(api, tm.tokens.accessToken, ctx.app.id, tenant.id);

  let p100Requests = 0;
  page.on('request', (req) => {
    if (
      req.method() === 'GET' &&
      req.url().includes(`/api/v1/apps/${ctx.app.id}/permissions`) &&
      req.url().includes('size=100')
    ) {
      p100Requests++;
    }
  });

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/roles`,
  );
  const billingRow = page.getByRole('row', { name: /BILLING/ });
  await billingRow.getByRole('button', { name: 'Actions for BILLING' }).click();
  await page.getByRole('menuitem', { name: 'Edit permissions' }).click();

  const permModal = dialog(page, 'Edit permissions');
  await expect(permModal.getByRole('checkbox', { name: /^e2e:/ })).toHaveCount(110);
  expect(p100Requests).toBeGreaterThanOrEqual(2);

  // Step 2: In a separate context for owner
  const ownerContext = await browser.newContext();
  const ownerPage = await ownerContext.newPage();
  try {
    await openWithPlatformSession(
      ownerPage,
      ctx.owner.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/role-templates`,
    );
    await ownerPage.getByRole('button', { name: 'Create role template', exact: true }).click();
    const tmplModal = dialog(ownerPage, 'Create role template');
    await expect(tmplModal.getByRole('checkbox', { name: /^e2e:/ })).toHaveCount(110);
  } finally {
    await ownerContext.close();
  }

  // Close the edit permissions modal before proceeding
  await permModal.getByRole('button', { name: 'Done', exact: true }).click();

  // Step 3: Check Manage user dialog in TM session
  await page.goto(`/${ctx.app.slug}/tenant/users`);
  const userRow = page.getByRole('row', { name: /user/ }).first();
  await userRow.getByRole('button', { name: /^Manage / }).click();
  const manageUserModal = dialog(page, 'Manage user');
  await expect(manageUserModal.getByRole('checkbox', { name: /^TENANT_MANAGER/ })).toHaveCount(0);
});

test('PAG-03 accepts only whitelisted sort fields', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);

  await inviteEndUser(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    [],
    uniqueEmail('c-user'),
  );
  await inviteEndUser(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    [],
    uniqueEmail('a-user'),
  );
  await inviteEndUser(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    [],
    uniqueEmail('b-user'),
  );

  const step1Res = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users?sort=passwordHash,asc`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(step1Res, 400, 'validation_failed');

  const step2Res = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users?sort=email,asc`,
    ctx.owner.tokens.accessToken,
  );
  expect(step2Res.status()).toBe(200);
  const step2Body = (await step2Res.json()) as { content: Array<{ email: string }> };
  const emails = step2Body.content.map((u) => u.email);
  expect(emails[0]).toMatch(/^a-user/);
  expect(emails[1]).toMatch(/^b-user/);
  expect(emails[2]).toMatch(/^c-user/);

  const step3Res = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/roles?sort=name,desc`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(step3Res, 400, 'validation_failed');

  const step4Res = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants?sort=status,asc`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(step4Res, 400, 'validation_failed');
});

test('PAG-05 searches users and tenants with special characters', async ({ browser, page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant1 = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant1);

  await api.post(`/api/v1/apps/${ctx.app.id}/tenants/${tenant1.id}/users`, tm.tokens.accessToken, {
    email: uniqueEmail('promo'),
    firstName: '50%_off',
    lastName: 'User',
  });
  await api.post(`/api/v1/apps/${ctx.app.id}/tenants/${tenant1.id}/users`, tm.tokens.accessToken, {
    email: uniqueEmail('plain'),
    firstName: '5000ff',
    lastName: 'User',
  });
  await inviteEndUser(api, tm.tokens.accessToken, ctx.app.id, tenant1.id, [], uniqueEmail('kaan'));

  const tenant2Slug = uniqueSlug('t');
  await createTenant(api, ctx, { slug: tenant2Slug });

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  const searchBox = page.getByRole('textbox', { name: 'Search users' });

  const searchPercent = page.waitForResponse(
    (res) =>
      res.request().method() === 'GET' &&
      res.status() === 200 &&
      res.url().includes('/users?') &&
      res.url().includes('query=%25'),
  );
  await searchBox.fill('%');
  await searchPercent;
  await expect(page.getByRole('row', { name: /50%_off/ })).toBeVisible();
  await expect(page.getByRole('row', { name: /5000ff/ })).toHaveCount(0);

  const searchClear1 = page.waitForResponse(
    (res) =>
      res.request().method() === 'GET' &&
      res.status() === 200 &&
      res.url().includes('/users?') &&
      !res.url().includes('query='),
  );
  await searchBox.fill('');
  await searchClear1;

  const searchUnderscore = page.waitForResponse(
    (res) =>
      res.request().method() === 'GET' &&
      res.status() === 200 &&
      res.url().includes('/users?') &&
      res.url().includes('query=_'),
  );
  await searchBox.fill('_');
  await searchUnderscore;
  await expect(page.getByRole('row', { name: /50%_off/ })).toBeVisible();
  await expect(page.getByRole('row', { name: /5000ff/ })).toHaveCount(0);

  const searchClear2 = page.waitForResponse(
    (res) =>
      res.request().method() === 'GET' &&
      res.status() === 200 &&
      res.url().includes('/users?') &&
      !res.url().includes('query='),
  );
  await searchBox.fill('');
  await searchClear2;

  const searchKaan = page.waitForResponse(
    (res) =>
      res.request().method() === 'GET' &&
      res.status() === 200 &&
      res.url().includes('/users?') &&
      res.url().includes('query=KAAN'),
  );
  await searchBox.fill('KAAN');
  await searchKaan;
  await expect(page.getByRole('row', { name: /kaan-/ })).toBeVisible();

  // Search tenants using owner session in a separate context
  const ownerContext = await browser.newContext();
  const ownerPage = await ownerContext.newPage();
  try {
    await openWithPlatformSession(
      ownerPage,
      ctx.owner.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/tenants`,
    );
    const tenantSearch = ownerPage.getByRole('searchbox', { name: 'Search tenants' });
    const searchResponse = ownerPage.waitForResponse(
      (res) =>
        res.request().method() === 'GET' &&
        res.status() === 200 &&
        res.url().includes('/tenants?') &&
        res.url().includes(`query=${tenant2Slug.slice(-8)}`),
    );
    await tenantSearch.fill(tenant2Slug.slice(-8));
    await searchResponse;

    await expect(ownerPage.getByRole('row', { name: new RegExp(tenant2Slug) })).toBeVisible();
    await expect(ownerPage.getByRole('row', { name: new RegExp(tenant1.slug) })).toHaveCount(0);
  } finally {
    await ownerContext.close();
  }
});
