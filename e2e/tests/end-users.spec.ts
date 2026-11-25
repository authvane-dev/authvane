import { test, expect } from '../support/fixtures';
import { statusWithTitle } from '../support/browser';
import {
  createOwnerWithApp,
  createTenant,
  createPublicClient,
  registerEndUser,
  createRoleTemplate,
  listRoles,
  updateTenantSettings,
  waitForAuditEvent,
} from '../support/scenario';
import { DEFAULT_PASSWORD, PUBLIC_CLIENT_ORIGIN, CONSOLE_URL, API_URL } from '../support/env';
import { uniqueEmail } from '../support/ids';
import {
  waitForMessages,
  getMessage,
  extractTokenLink,
  expectNoMessages,
  MAIL_SUBJECTS,
} from '../support/mailpit';
import { decodeJwt } from '../support/jwt';
import { expectProblem } from '../support/api';

test('EU-01 registers an end user and sends a verification link', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);

  const email1 = uniqueEmail('eu1');
  const reg1Res = await api.appRegister(ctx.app.slug, {
    clientId: client.clientId,
    tenantSlug: tenant.slug,
    email: email1,
    password: DEFAULT_PASSWORD,
  });
  expect(reg1Res.status()).toBe(202);

  const patchRes = await api.patch(`/api/v1/apps/${ctx.app.id}`, ctx.owner.tokens.accessToken, {
    emailLinkBaseUrl: PUBLIC_CLIENT_ORIGIN,
  });
  expect(patchRes.ok()).toBe(true);

  const email2 = uniqueEmail('eu2');
  const reg2Res = await api.appRegister(ctx.app.slug, {
    clientId: client.clientId,
    tenantSlug: tenant.slug,
    email: email2,
    password: DEFAULT_PASSWORD,
  });
  expect(reg2Res.status()).toBe(202);

  const msgs1 = await waitForMessages(email1, MAIL_SUBJECTS.appVerifyEmail, 1);
  const link1 = extractTokenLink(await getMessage(msgs1[0].ID));
  expect(link1).toMatch(new RegExp(`^${CONSOLE_URL}/${ctx.app.slug}/verify-email#token=`));

  const msgs2 = await waitForMessages(email2, MAIL_SUBJECTS.appVerifyEmail, 1);
  const link2 = extractTokenLink(await getMessage(msgs2[0].ID));
  expect(link2).toMatch(new RegExp(`^${PUBLIC_CLIENT_ORIGIN}/verify-email#token=`));
});

test('EU-02 blocks sign-in before email verification', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const email = uniqueEmail('eu-unverified');

  const regRes = await api.appRegister(ctx.app.slug, {
    clientId: client.clientId,
    tenantSlug: tenant.slug,
    email,
    password: DEFAULT_PASSWORD,
  });
  expect(regRes.status()).toBe(202);

  const loginRes = await api.appLogin(ctx.app.slug, {
    clientId: client.clientId,
    email,
    password: DEFAULT_PASSWORD,
  });
  await expectProblem(loginRes, 403, 'account_not_verified');
});

test('EU-03 verifies the email in the console and issues the expected claims', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const email = uniqueEmail('eu-verify');

  await api.appRegister(ctx.app.slug, {
    clientId: client.clientId,
    tenantSlug: tenant.slug,
    email,
    password: DEFAULT_PASSWORD,
  });

  const msgs = await waitForMessages(email, MAIL_SUBJECTS.appVerifyEmail, 1);
  const verifyLink = extractTokenLink(await getMessage(msgs[0].ID));

  await page.goto(verifyLink);
  await expect(statusWithTitle(page, 'Email verified')).toBeVisible();

  const loginRes = await api.appLogin(ctx.app.slug, {
    clientId: client.clientId,
    email,
    password: DEFAULT_PASSWORD,
  });
  expect(loginRes.status()).toBe(200);

  const body = (await loginRes.json()) as {
    accessToken: string;
    expiresIn: number;
  };
  expect(body.expiresIn).toBe(600);

  const decoded = decodeJwt(body.accessToken);
  expect(decoded.claims.iss).toBe(`${API_URL}/${ctx.app.slug}`);
  expect(decoded.claims.sub).toMatch(
    /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i,
  );
  expect(decoded.claims.app_id).toBe(ctx.app.id);
  expect(decoded.claims.tenant_id).toBe(tenant.id);
  expect(decoded.claims.client_id).toBe(client.clientId);
  expect(Array.isArray(decoded.claims.roles)).toBe(true);
  expect(Array.isArray(decoded.claims.role_ids)).toBe(true);
  expect(decoded.header.kid).toBeTruthy();
});

test('EU-04 rejects registration when self-registration is disabled', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx, { selfRegistrationEnabled: false });
  const client = await createPublicClient(api, ctx);
  const email = uniqueEmail('eu-disabled');

  const regRes = await api.appRegister(ctx.app.slug, {
    clientId: client.clientId,
    tenantSlug: tenant.slug,
    email,
    password: DEFAULT_PASSWORD,
  });
  await expectProblem(regRes, 403, 'self_registration_disabled');
});

test('EU-05 assigns the default role on registration', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  await createRoleTemplate(api, ctx, 'EDITOR', []);
  const tenantA = await createTenant(api, ctx);
  const tenantB = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);

  const rolesA = await listRoles(api, ctx.owner.tokens.accessToken, ctx.app.id, tenantA.id);
  const editorRole = rolesA.find((r) => r.name === 'EDITOR');
  expect(editorRole).toBeTruthy();

  await updateTenantSettings(api, ctx, tenantA.id, {
    defaultRoleId: editorRole!.id,
  });

  const userA = await registerEndUser(api, ctx, tenantA, client);
  const userB = await registerEndUser(api, ctx, tenantB, client);

  const decodedA = decodeJwt(userA.tokens.accessToken);
  const decodedB = decodeJwt(userB.tokens.accessToken);

  expect(decodedA.claims.roles).toEqual(['EDITOR']);
  expect(decodedB.claims.roles).toEqual([]);
});

test('EU-06 does not reveal an existing end user on registration', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenantA = await createTenant(api, ctx);
  const tenantB = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);

  const userA = await registerEndUser(api, ctx, tenantA, client);

  const regRes = await api.appRegister(ctx.app.slug, {
    clientId: client.clientId,
    tenantSlug: tenantB.slug,
    email: userA.email,
    password: DEFAULT_PASSWORD,
  });
  expect(regRes.status()).toBe(202);

  const msgs = await waitForMessages(userA.email, MAIL_SUBJECTS.appAccountExists, 1);
  expect(msgs).toHaveLength(1);
});

test('EU-07 resets an end user password', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);
  const unregisteredEmail = uniqueEmail('unregistered');
  const newPassword = 'NewPassword12345';

  const forgot1Res = await api.appForgotPassword(ctx.app.slug, client.clientId, unregisteredEmail);
  expect(forgot1Res.status()).toBe(202);

  const forgot2Res = await api.appForgotPassword(ctx.app.slug, client.clientId, user.email);
  expect(forgot2Res.status()).toBe(202);

  const msgs = await waitForMessages(user.email, MAIL_SUBJECTS.appResetPassword, 1);
  const resetLink = extractTokenLink(await getMessage(msgs[0].ID));
  expect(resetLink).toMatch(new RegExp(`^${CONSOLE_URL}/${ctx.app.slug}/reset-password#token=`));

  await expectNoMessages(unregisteredEmail);

  await page.goto(resetLink);
  await page.getByLabel('New password', { exact: true }).fill(newPassword);
  await page.getByLabel('Confirm password', { exact: true }).fill(newPassword);
  await page.getByRole('button', { name: 'Reset password', exact: true }).click();

  await expect(statusWithTitle(page, 'Password updated')).toBeVisible();

  const refreshOldRes = await api.appRefresh(
    ctx.app.slug,
    client.clientId,
    user.tokens.refreshToken,
  );
  await expectProblem(refreshOldRes, 401, 'invalid_grant');

  const loginNewRes = await api.appLogin(ctx.app.slug, {
    clientId: client.clientId,
    email: user.email,
    password: newPassword,
  });
  expect(loginNewRes.status()).toBe(200);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'PASSWORD_CHANGED');
});

test('EU-08 publishes application and platform keys separately', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);

  const decoded = decodeJwt(user.tokens.accessToken);
  const userKid = decoded.header.kid;
  expect(userKid).toBeTruthy();

  const appJwksRes = await api.jwks(ctx.app.slug);
  expect(appJwksRes.status()).toBe(200);
  const appJwks = (await appJwksRes.json()) as { keys: Array<{ kid: string }> };
  expect(appJwks.keys.length).toBeGreaterThanOrEqual(1);
  expect(appJwks.keys.map((k) => k.kid)).toContain(userKid);

  const platJwksRes = await api.jwks('platform');
  expect(platJwksRes.status()).toBe(200);
  const platJwks = (await platJwksRes.json()) as { keys: Array<{ kid: string }> };
  expect(platJwks.keys.length).toBeGreaterThanOrEqual(1);
  expect(platJwks.keys.map((k) => k.kid)).not.toContain(userKid);
});
