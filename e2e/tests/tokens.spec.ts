import { test, expect } from '../support/fixtures';
import {
  openWithPlatformSession,
  openWithAppSession,
  expireAccessTokenOnce,
  confirmInDialog,
  expectToast,
  pageHeading,
} from '../support/browser';
import {
  createOwnerWithApp,
  createTenant,
  createPublicClient,
  createTenantManager,
  registerEndUser,
  createRole,
  assignRole,
  waitForAuditEvent,
  listAuditEvents,
} from '../support/scenario';
import { consoleClientId } from '../support/api';
import { decodeJwt } from '../support/jwt';
import { expectProblem } from '../support/api';

test('TOK-01 rotates refresh tokens and revokes the family on reuse', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);
  const r1 = user.tokens.refreshToken;

  const ref1Res = await api.appRefresh(ctx.app.slug, client.clientId, r1);
  expect(ref1Res.status()).toBe(200);
  const ref1Body = (await ref1Res.json()) as {
    accessToken: string;
    refreshToken: string;
  };
  const r2 = ref1Body.refreshToken;
  expect(r2).toBeTruthy();
  expect(r2).not.toBe(r1);

  const reuse1Res = await api.appRefresh(ctx.app.slug, client.clientId, r1);
  await expectProblem(reuse1Res, 401, 'invalid_grant');

  const ref2Res = await api.appRefresh(ctx.app.slug, client.clientId, r2);
  await expectProblem(ref2Res, 401, 'invalid_grant');

  await waitForAuditEvent(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    'REFRESH_TOKEN_REUSE_DETECTED',
  );
});

test('TOK-02 refreshes an expired access token silently in both consoles', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  // Platform console
  await openWithPlatformSession(page, ctx.owner.tokens.refreshToken, '/admin/apps');
  const appRow = page.getByRole('row', { name: new RegExp(ctx.app.name) });
  await expect(appRow).toBeVisible();

  await expireAccessTokenOnce(page, (url) => url.pathname === `/api/v1/apps/${ctx.app.id}/clients`);
  const refreshPlatReqPromise = page.waitForRequest(
    (req) => req.url().includes('/v1/platform/auth/refresh') && req.method() === 'POST',
  );

  await appRow.getByRole('link', { name: ctx.app.name, exact: true }).click();
  const clientsNav = page.getByRole('navigation', { name: 'Application sections' });
  await clientsNav.getByRole('link', { name: 'Clients' }).click();

  await refreshPlatReqPromise;
  await expect(page.getByRole('row', { name: /Authvane Console/ })).toBeVisible();
  await expect(page).toHaveURL(new RegExp(`/admin/apps/${ctx.app.id}/clients$`));
  await expect(page.getByRole('button', { name: 'Dismiss notification' })).toHaveCount(0);

  // Tenant console
  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/overview`,
  );
  await expect(pageHeading(page, 'Overview')).toBeVisible();

  await expireAccessTokenOnce(
    page,
    (url) => url.pathname === `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users`,
  );
  const refreshTenantReqPromise = page.waitForRequest(
    (req) => req.url().includes(`/v1/${ctx.app.slug}/auth/refresh`) && req.method() === 'POST',
  );

  const mainNav = page.getByRole('navigation', { name: 'Main' });
  await mainNav.getByRole('link', { name: 'Users & members' }).click();

  await refreshTenantReqPromise;
  await expect(pageHeading(page, 'Users & members')).toBeVisible();
  await expect(page.getByRole('row', { name: new RegExp(tm.email) })).toBeVisible();
  await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/tenant/users$`));
  await expect(page.getByRole('button', { name: 'Dismiss notification' })).toHaveCount(0);
});

test('TOK-03 serializes token refresh across browser tabs', async ({ browser, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const usersPath = `/${ctx.app.slug}/tenant/users`;

  const context = await browser.newContext();
  const sentRefreshTokens: string[] = [];
  context.on('request', (request) => {
    if (request.method() === 'POST' && request.url().endsWith(`/v1/${ctx.app.slug}/auth/refresh`)) {
      sentRefreshTokens.push((request.postDataJSON() as { refreshToken: string }).refreshToken);
    }
  });

  const first = await context.newPage();
  await openWithAppSession(first, ctx.app.slug, tm.tokens.refreshToken, usersPath);
  await expect(pageHeading(first, 'Users & members')).toBeVisible();
  const second = await context.newPage();
  await second.goto(usersPath);
  await expect(pageHeading(second, 'Users & members')).toBeVisible();

  await test.step('Step 3: reload both tabs at the same time', async () => {
    await Promise.all([first.reload(), second.reload()]);
    for (const page of [first, second]) {
      await expect(pageHeading(page, 'Users & members')).toBeVisible();
      await expect(page).toHaveURL(new RegExp(`${usersPath}$`));
    }
  });

  expect(sentRefreshTokens.length).toBeGreaterThanOrEqual(4);
  expect(new Set(sentRefreshTokens).size).toBe(sentRefreshTokens.length);
  const reuse = await listAuditEvents(api, ctx.owner.tokens.accessToken, ctx.app.id, {
    eventType: 'REFRESH_TOKEN_REUSE_DETECTED',
  });
  expect(reuse).toHaveLength(0);
  await context.close();
});

test('TOK-04 reflects a role change on the next refresh', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);
  const role = await createRole(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    'ANALYST',
    [],
  );

  await assignRole(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id, user.userId, role.id);

  const decodedInitial = decodeJwt(user.tokens.accessToken);
  expect(decodedInitial.claims.roles).not.toContain('ANALYST');

  const refRes = await api.appRefresh(ctx.app.slug, client.clientId, user.tokens.refreshToken);
  expect(refRes.status()).toBe(200);
  const refBody = (await refRes.json()) as { accessToken: string };

  const decodedRefreshed = decodeJwt(refBody.accessToken);
  expect(decodedRefreshed.claims.roles).toContain('ANALYST');
  expect(decodedRefreshed.claims.role_ids).toContain(role.id);
});

test('TOK-05 rotates the signing key and keeps old tokens valid', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  const oldAccessToken = tm.tokens.accessToken;
  const decodedOld = decodeJwt(oldAccessToken);
  const oldKid = decodedOld.header.kid;

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/signing-keys`,
  );

  await page.getByRole('button', { name: 'Rotate key', exact: true }).click();
  await confirmInDialog(page, 'Rotate signing key', 'Rotate key');
  await expectToast(page, 'Signing key rotated.');

  const table = page.getByRole('table');
  await expect(table.getByText('Active', { exact: true })).toBeVisible();
  await expect(table.getByText('Retiring', { exact: true })).toBeVisible();

  const keysRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/signing-keys`,
    ctx.owner.tokens.accessToken,
  );
  expect(keysRes.status()).toBe(200);
  const keysPage = (await keysRes.json()) as { content: Array<{ kid: string; status: string }> };
  const keys = keysPage.content;
  expect(keys.some((k) => k.status === 'ACTIVE')).toBe(true);
  expect(keys.some((k) => k.status === 'RETIRING')).toBe(true);

  const jwksRes = await api.jwks(ctx.app.slug);
  expect(jwksRes.status()).toBe(200);
  const jwks = (await jwksRes.json()) as { keys: Array<{ kid: string }> };
  const jwksKids = jwks.keys.map((k) => k.kid);
  for (const k of keys) {
    expect(jwksKids).toContain(k.kid);
  }

  const meRes = await api.get('/api/v1/me', oldAccessToken);
  expect(meRes.status()).toBe(200);

  const refreshRes = await api.appRefresh(
    ctx.app.slug,
    consoleClientId(ctx.app.slug),
    tm.tokens.refreshToken,
  );
  expect(refreshRes.status()).toBe(200);
  const refreshBody = (await refreshRes.json()) as { accessToken: string };

  const decodedNew = decodeJwt(refreshBody.accessToken);
  expect(decodedNew.header.kid).not.toBe(oldKid);
  const activeKey = keys.find((k) => k.status === 'ACTIVE');
  expect(decodedNew.header.kid).toBe(activeKey!.kid);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'SIGNING_KEY_ROTATED');
});
