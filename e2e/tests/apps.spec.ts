import { DEFAULT_PASSWORD, PUBLIC_CLIENT_ORIGIN } from '../support/env';
import { test, expect } from '../support/fixtures';
import {
  createActiveManager,
  createConfidentialClient,
  createOwnerWithApp,
  createPermission,
  createPublicClient,
  createTenant,
  createTenantManager,
  registerEndUser,
  waitForAuditEvent,
} from '../support/scenario';
import {
  alertWithTitle,
  confirmInDialog,
  expectToast,
  openWithAppSession,
  openWithPlatformSession,
  signInTenantConsole,
} from '../support/browser';
import { expectOk, expectProblem } from '../support/api';
import { uid, uniqueName, uniqueSlug } from '../support/ids';

test('APP-01 creates a new application with a console client and a signing key', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const appName = uniqueName('App');
  const appSlug = uniqueSlug();

  await openWithPlatformSession(page, ctx.owner.tokens.refreshToken, '/admin/apps');
  await page.getByRole('button', { name: 'New application', exact: true }).click();

  const createDialog = page.getByRole('dialog', { name: 'New application', exact: true });
  await createDialog.getByLabel('Application name', { exact: true }).fill(appName);
  const slugInput = createDialog.getByLabel('Application slug', { exact: true });
  await slugInput.clear();
  await slugInput.fill(appSlug);
  await createDialog.getByRole('button', { name: 'Create application', exact: true }).click();

  await expect(page).toHaveURL(/\/admin\/apps\/[a-zA-Z0-9-]+/);
  await expect(page.getByRole('heading', { level: 1, name: appName, exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { level: 1, name: appName }).locator('..').getByText('Primary owner', { exact: true })).toBeVisible();

  const newAppId = new URL(page.url()).pathname.split('/')[3];

  await test.step('Step 2: verify console client in Clients tab', async () => {
    await page.getByLabel('Application sections').getByRole('link', { name: 'Clients' }).click();
    const row = page.getByRole('row', { name: /Authvane Console/ });
    await expect(row.getByText('Built-in', { exact: true })).toBeVisible();
    await expect(row.getByText(`console_${appSlug}`)).toBeVisible();
    await expect(row.getByRole('button', { name: 'Actions for Authvane Console' })).toHaveCount(0);
    await expect(row.getByLabel('Managed by Authvane')).toBeVisible();
  });

  await test.step('Step 3: verify signing key in Signing keys tab', async () => {
    await page.getByLabel('Application sections').getByRole('link', { name: 'Signing keys' }).click();
    const activeRows = page.getByRole('row').filter({ hasText: 'Active' });
    await expect(activeRows).toHaveCount(1);

    const keysRes = await api.get(
      `/api/v1/apps/${newAppId}/signing-keys`,
      ctx.owner.tokens.accessToken,
    );
    const keysBody = (await keysRes.json()) as { content: Array<{ status: string }> };
    expect(keysBody.content).toHaveLength(1);
    expect(keysBody.content[0].status).toBe('ACTIVE');
  });

  await test.step('Step 4: verify app list includes new app with primary owner', async () => {
    const appsRes = await api.get('/api/v1/apps?size=100', ctx.owner.tokens.accessToken);
    const appsBody = (await appsRes.json()) as {
      content: Array<{ slug: string; primaryOwner: boolean }>;
    };
    const found = appsBody.content.find((a) => a.slug === appSlug);
    expect(found).toBeTruthy();
    expect(found!.primaryOwner).toBe(true);
  });
});

test('APP-02 updates the application settings', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const newName = uniqueName('Updated App');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/settings`,
  );

  // Wait for initial app data to load into the form before filling
  await expect(page.getByLabel('Name', { exact: true })).toHaveValue(ctx.app.name);

  await page.getByLabel('Name', { exact: true }).fill(newName);
  await page.getByLabel('Description', { exact: true }).fill('E2E description');
  await page.getByLabel('Email link base URL', { exact: true }).fill(PUBLIC_CLIENT_ORIGIN);
  await page.getByRole('button', { name: 'Save changes', exact: true }).click();

  await expectToast(page, 'Application settings saved.');

  await page.reload();

  await expect(page.getByLabel('Name', { exact: true })).toHaveValue(newName);
  await expect(page.getByLabel('Description', { exact: true })).toHaveValue('E2E description');
  await expect(page.getByLabel('Email link base URL', { exact: true })).toHaveValue(
    PUBLIC_CLIENT_ORIGIN,
  );

  const slugField = page.getByLabel('Slug', { exact: true });
  await expect(slugField).toBeDisabled();
  await expect(slugField).toHaveValue(ctx.app.slug);

  const appRes = await api.get(`/api/v1/apps/${ctx.app.id}`, ctx.owner.tokens.accessToken);
  const appBody = (await appRes.json()) as {
    name: string;
    description: string;
    emailLinkBaseUrl: string;
    slug: string;
  };
  expect(appBody.name).toBe(newName);
  expect(appBody.description).toBe('E2E description');
  expect(appBody.emailLinkBaseUrl).toBe(PUBLIC_CLIENT_ORIGIN);
  expect(appBody.slug).toBe(ctx.app.slug);
});

test('APP-04 revokes every session when the application is disabled', async ({
  page,
  api,
  browser,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const publicClient = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, publicClient);
  const endUserRefreshToken = endUser.tokens.refreshToken;

  const tmContext = await browser.newContext();
  const tmPage = await tmContext.newPage();

  try {
    await openWithAppSession(
      tmPage,
      ctx.app.slug,
      tm.tokens.refreshToken,
      `/${ctx.app.slug}/tenant/users`,
    );
    await expect(
      tmPage.getByRole('heading', { level: 1, name: 'Users & members', exact: true }),
    ).toBeVisible();

    await openWithPlatformSession(
      page,
      ctx.owner.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/settings`,
    );
    await page.getByRole('button', { name: 'Disable application', exact: true }).click();
    await confirmInDialog(page, 'Disable application', 'Disable application', ctx.app.slug);
    await expectToast(page, 'Application disabled.');

    await tmPage.reload();
    await expect(tmPage).toHaveURL(new RegExp(`/${ctx.app.slug}/login`));

    const euRefreshRes = await api.appRefresh(
      ctx.app.slug,
      publicClient.clientId,
      endUserRefreshToken,
    );
    expect(euRefreshRes.ok()).toBe(false);

    await signInTenantConsole(tmPage, ctx.app.slug, tm.email, tm.password);
    await expect(alertWithTitle(tmPage, "Couldn't sign you in")).toBeVisible();

    const euLoginRes = await api.appLogin(ctx.app.slug, {
      clientId: publicClient.clientId,
      email: endUser.email,
      password: endUser.password,
    });
    await expectProblem(euLoginRes, 404, 'not_found');

    await page.getByRole('button', { name: 'Enable application', exact: true }).click();
    await expectToast(page, 'Application enabled.');

    const oldTokenRefresh = await api.appRefresh(
      ctx.app.slug,
      publicClient.clientId,
      endUserRefreshToken,
    );
    await expectProblem(oldTokenRefresh, 401, 'invalid_grant');

    await signInTenantConsole(tmPage, ctx.app.slug, tm.email, tm.password);
    await expect(tmPage).toHaveURL(new RegExp(`/${ctx.app.slug}/tenant/overview`));

    const euLoginAfter = await api.appLogin(ctx.app.slug, {
      clientId: publicClient.clientId,
      email: endUser.email,
      password: endUser.password,
    });
    await expectOk(euLoginAfter);

    await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'APP_DISABLED');
    await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'APP_ENABLED');
  } finally {
    await tmContext.close();
  }
});

test('APP-05 restricts owner-only actions for a regular manager', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const member = await createActiveManager(api, ctx);

  await openWithPlatformSession(
    page,
    member.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/settings`,
  );
  await expect(page.getByRole('button', { name: 'Save changes', exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Disable application', exact: true })).toHaveCount(
    0,
  );

  await page.getByLabel('Application sections').getByRole('link', { name: 'Signing keys' }).click();
  await expect(page.getByText('Active', { exact: true }).filter({ visible: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Rotate key', exact: true })).toHaveCount(0);

  await page.getByLabel('Application sections').getByRole('link', { name: 'Managers' }).click();
  await expect(page.getByRole('row', { name: new RegExp(ctx.owner.email) })).toBeVisible();
  await expect(page.getByRole('button', { name: /^Actions for/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Leave application', exact: true })).toBeVisible();

  await expectProblem(
    await api.post(`/api/v1/apps/${ctx.app.id}/disable`, member.tokens.accessToken),
    403,
    'forbidden',
  );
  await expectProblem(
    await api.post(`/api/v1/apps/${ctx.app.id}/signing-keys/rotate`, member.tokens.accessToken),
    403,
    'forbidden',
  );
  await expectProblem(
    await api.post(
      `/api/v1/apps/${ctx.app.id}/managers/${member.managerId}/transfer-ownership`,
      member.tokens.accessToken,
    ),
    403,
    'forbidden',
  );

  await page.getByLabel('Application sections').getByRole('link', { name: 'Tenants' }).click();
  await page.getByRole('button', { name: 'Create tenant', exact: true }).first().click();
  const tenantDialog = page.getByRole('dialog', { name: 'Create tenant', exact: true });
  const tenantSlug = uniqueSlug('t');
  await tenantDialog.getByLabel(/Tenant name/, { exact: false }).fill(uniqueName('Tenant'));
  await tenantDialog.getByLabel('Slug *', { exact: true }).fill(tenantSlug);
  await tenantDialog.getByRole('button', { name: 'Create tenant', exact: true }).click();

  await expect(page.getByRole('row', { name: new RegExp(tenantSlug) })).toBeVisible();

  const clientRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/clients`,
    member.tokens.accessToken,
    {
      name: uniqueName('Confidential Client'),
      clientType: 'CONFIDENTIAL',
    },
  );
  await expectOk(clientRes);

  const permRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/permissions`,
    member.tokens.accessToken,
    {
      name: `member:perm:${uid()}`,
      groupName: 'MemberGroup',
      description: 'Member created permission',
    },
  );
  await expectOk(permRes);
});

test('APP-06 denies access to an application the manager does not belong to', async ({
  page,
  api,
}) => {
  const ctxA = await createOwnerWithApp(api);
  const ctxB = await createOwnerWithApp(api);

  await openWithPlatformSession(page, ctxA.owner.tokens.refreshToken, `/admin/apps/${ctxB.app.id}`);
  await expect(alertWithTitle(page, "Couldn't load the application")).toBeVisible();
  await expect(
    page.getByRole('heading', { level: 1, name: ctxB.app.name, exact: true }),
  ).toHaveCount(0);

  const directRes = await api.get(`/api/v1/apps/${ctxB.app.id}`, ctxA.owner.tokens.accessToken);
  await expectProblem(directRes, 403, 'forbidden');

  const listRes = await api.get('/api/v1/apps?size=100', ctxA.owner.tokens.accessToken);
  const listBody = (await listRes.json()) as { content: Array<{ id: string }> };
  expect(listBody.content.some((a) => a.id === ctxB.app.id)).toBe(false);
});
