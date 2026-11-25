import { test, expect } from '../support/fixtures';
import {
  createOwnerWithApp,
  createTenant,
  createPublicClient,
  createTenantManager,
  registerEndUser,
  loginApp,
} from '../support/scenario';
import { consoleClientId } from '../support/api';
import { uniqueEmail } from '../support/ids';
import { decodeJwt } from '../support/jwt';
import { expectProblem } from '../support/api';

test('ISO-01 denies a tenant manager access to another tenant', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const t1 = await createTenant(api, ctx);
  const t2 = await createTenant(api, ctx);
  const tm1 = await createTenantManager(api, ctx, t1);

  const res = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${t2.id}/users`,
    tm1.tokens.accessToken,
  );
  await expectProblem(res, 403, 'forbidden');
});

test('ISO-02 denies a tenant manager access to another application', async ({ api }) => {
  const ctxA = await createOwnerWithApp(api);
  const ctxB = await createOwnerWithApp(api);
  const tenantA = await createTenant(api, ctxA);
  const tmA = await createTenantManager(api, ctxA, tenantA);

  const res = await api.get(`/api/v1/apps/${ctxB.app.id}/permissions`, tmA.tokens.accessToken);
  expect(res.status()).toBe(403);
});

test('ISO-03 rejects application tokens in another application', async ({ api }) => {
  const ctxA = await createOwnerWithApp(api);
  const ctxB = await createOwnerWithApp(api);
  const tenantA = await createTenant(api, ctxA);
  const tenantB = await createTenant(api, ctxB);
  const tmA = await createTenantManager(api, ctxA, tenantA);

  const step1Res = await api.get(
    `/api/v1/apps/${ctxB.app.id}/tenants/${tenantB.id}/users`,
    tmA.tokens.accessToken,
  );
  expect([401, 403]).toContain(step1Res.status());

  const step2Res = await api.appRefresh(
    ctxB.app.slug,
    consoleClientId(ctxB.app.slug),
    tmA.tokens.refreshToken,
  );
  await expectProblem(step2Res, 401, 'invalid_grant');
});

test('ISO-04 allows the management API only with the console client', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  const loginRes = await loginApp(api, ctx.app.slug, client.clientId, tm.email, tm.password);
  expect(loginRes.accessToken).toBeTruthy();

  const res = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users`,
    loginRes.accessToken,
  );
  expect([401, 403]).toContain(res.status());
});

test('ISO-05 scopes tenant access to the managers applications', async ({ api }) => {
  const ctxA = await createOwnerWithApp(api);
  const ctxB = await createOwnerWithApp(api);
  const tenantB = await createTenant(api, ctxB);

  const res1 = await api.get(
    `/api/v1/apps/${ctxA.app.id}/tenants/${tenantB.id}`,
    ctxA.owner.tokens.accessToken,
  );
  await expectProblem(res1, 404, 'not_found');

  const res2 = await api.get(
    `/api/v1/apps/${ctxB.app.id}/tenants/${tenantB.id}`,
    ctxA.owner.tokens.accessToken,
  );
  await expectProblem(res2, 403, 'forbidden');
});

test('ISO-06 keeps platform and application refresh tokens apart', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);

  const ownerRefreshToken = ctx.owner.tokens.refreshToken;
  const userRefreshToken = user.tokens.refreshToken;

  const appWithOwnerRes = await api.appRefresh(ctx.app.slug, client.clientId, ownerRefreshToken);
  expect(appWithOwnerRes.status()).toBe(401);

  const platWithUserRes = await api.platformRefresh(userRefreshToken);
  expect(platWithUserRes.status()).toBe(401);

  const ownerPlatRes = await api.platformRefresh(ownerRefreshToken);
  expect(ownerPlatRes.status()).toBe(200);

  const userAppRes = await api.appRefresh(ctx.app.slug, client.clientId, userRefreshToken);
  expect(userAppRes.status()).toBe(200);
});

test('ISO-07 keeps the same email independent across applications', async ({ api }) => {
  const ctxA = await createOwnerWithApp(api);
  const ctxB = await createOwnerWithApp(api);
  const tenantA = await createTenant(api, ctxA);
  const tenantB = await createTenant(api, ctxB);
  const clientA = await createPublicClient(api, ctxA);
  const clientB = await createPublicClient(api, ctxB);

  const sharedEmail = uniqueEmail('shared');
  const passwordA = 'PasswordA12345';
  const passwordB = 'PasswordB12345';

  const userA = await registerEndUser(api, ctxA, tenantA, clientA, sharedEmail, passwordA);
  const userB = await registerEndUser(api, ctxB, tenantB, clientB, sharedEmail, passwordB);

  const loginAWithA = await api.appLogin(ctxA.app.slug, {
    clientId: clientA.clientId,
    email: sharedEmail,
    password: passwordA,
  });
  expect(loginAWithA.status()).toBe(200);

  const loginAWithB = await api.appLogin(ctxA.app.slug, {
    clientId: clientA.clientId,
    email: sharedEmail,
    password: passwordB,
  });
  await expectProblem(loginAWithB, 401, 'invalid_credentials');

  const loginBWithB = await api.appLogin(ctxB.app.slug, {
    clientId: clientB.clientId,
    email: sharedEmail,
    password: passwordB,
  });
  expect(loginBWithB.status()).toBe(200);

  const loginBWithA = await api.appLogin(ctxB.app.slug, {
    clientId: clientB.clientId,
    email: sharedEmail,
    password: passwordA,
  });
  await expectProblem(loginBWithA, 401, 'invalid_credentials');

  const decodedA = decodeJwt(userA.tokens.accessToken);
  const decodedB = decodeJwt(userB.tokens.accessToken);

  expect(decodedA.claims.iss).not.toBe(decodedB.claims.iss);
  expect(decodedA.claims.sub).not.toBe(decodedB.claims.sub);
});
