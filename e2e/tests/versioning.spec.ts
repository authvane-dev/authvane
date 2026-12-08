import { test, expect } from '../support/fixtures';
import { signInPlatform } from '../support/browser';
import {
  createOwnerWithApp,
  createTenant,
  createPublicClient,
  createConfidentialClient,
  registerEndUser,
} from '../support/scenario';
import { API_URL, DEFAULT_PASSWORD } from '../support/env';
import { uid } from '../support/ids';
import { decodeJwt } from '../support/jwt';

test('VER-01 rejects unversioned authentication and service paths', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const client = await createConfidentialClient(api, ctx);

  const res1 = await api.send('POST', '/platform/auth/login', {
    data: { email: ctx.owner.email, password: ctx.owner.password },
  });
  expect(res1.status()).toBeGreaterThanOrEqual(400);

  const res2 = await api.send('POST', `/${ctx.app.slug}/auth/token`, {
    data: {
      grantType: 'password',
      clientId: client.clientId,
      email: ctx.owner.email,
      password: ctx.owner.password,
    },
  });
  expect(res2.status()).toBeGreaterThanOrEqual(400);

  const authHeader =
    'Basic ' + Buffer.from(`${client.clientId}:${client.secret}`).toString('base64');
  const res3 = await api.send('PUT', `/${ctx.app.slug}/service/permissions`, {
    headers: { Authorization: authHeader },
    data: { permissions: [] },
  });
  expect(res3.status()).toBeGreaterThanOrEqual(400);

  const interceptedRequests: string[] = [];
  page.on('request', (req) => {
    if (req.url().startsWith(API_URL)) {
      interceptedRequests.push(req.url());
    }
  });

  await signInPlatform(page, ctx.owner.email, ctx.owner.password);

  const loginCalls = interceptedRequests.filter((url) => url.includes('/v1/platform/auth/login'));
  expect(loginCalls.length).toBeGreaterThanOrEqual(1);

  const unversionedCalls = interceptedRequests.filter(
    (url) => url.includes('/platform/auth/') && !url.includes('/v1/platform/auth/'),
  );
  expect(unversionedCalls).toHaveLength(0);
});

test('VER-02 rejects version prefixes as application slugs', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);

  const resV1 = await api.post('/api/v1/apps', ctx.owner.tokens.accessToken, {
    name: 'Version 1 App',
    slug: 'v1',
  });
  expect(resV1.status()).toBe(400);
  const bodyV1 = (await resV1.json()) as { code: string };
  expect(bodyV1.code).toBe('invalid_slug');

  const resV2 = await api.post('/api/v1/apps', ctx.owner.tokens.accessToken, {
    name: 'Version 2 App',
    slug: 'v2',
  });
  expect(resV2.status()).toBe(400);
  const bodyV2 = (await resV2.json()) as { code: string };
  expect(bodyV2.code).toBe('invalid_slug');

  const resV10 = await api.post('/api/v1/apps', ctx.owner.tokens.accessToken, {
    name: 'Version 10 App',
    slug: 'V10',
  });
  expect(resV10.status()).toBe(400);
  const bodyV10 = (await resV10.json()) as { code: string };
  expect(['invalid_slug', 'validation_failed']).toContain(bodyV10.code);

  const validSlug = `v1app${uid()}`;
  const resValid = await api.post('/api/v1/apps', ctx.owner.tokens.accessToken, {
    name: 'Valid V1 App',
    slug: validSlug,
  });
  expect(resValid.status()).toBe(201);
});

test('VER-03 keeps JWKS and issuer paths unversioned', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);

  const appJwks = await api.jwks(ctx.app.slug);
  expect(appJwks.status()).toBe(200);

  const platJwks = await api.jwks('platform');
  expect(platJwks.status()).toBe(200);

  const userClaims = decodeJwt(user.tokens.accessToken).claims;
  const ownerClaims = decodeJwt(ctx.owner.tokens.accessToken).claims;

  expect(userClaims.iss).toBe(`${API_URL}/${ctx.app.slug}`);
  expect(userClaims.iss).not.toContain('/v1');
  expect(ownerClaims.iss).not.toContain('/v1');
});
