import { createRemoteJWKSet, jwtVerify } from 'jose';
import { test, expect } from '../support/fixtures';
import { API_URL, DEFAULT_PASSWORD, PUBLIC_CLIENT_ORIGIN } from '../support/env';
import {
  createOwnerWithApp,
  createTenant,
  createPublicClient,
  registerEndUser,
} from '../support/scenario';

interface OidcDiscoveryDoc {
  issuer: string;
  jwks_uri: string;
  userinfo_endpoint: string;
  token_endpoint: string;
  scopes_supported: string[];
  claims_supported: string[];
  subject_types_supported: string[];
  id_token_signing_alg_values_supported: string[];
  authorization_endpoint?: string;
  response_types_supported?: string[];
}

interface OidcTokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  refreshExpiresIn: number;
  idToken?: string;
  scope?: string;
}

test('OIDC-01 discovers JWKS from openid-configuration and verifies access token with jose', async ({
  api,
  request,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);

  const discRes = await request.get(`${API_URL}/${ctx.app.slug}/.well-known/openid-configuration`);
  expect(discRes.status()).toBe(200);
  expect(discRes.headers()['cache-control']).toContain('public');

  const doc = (await discRes.json()) as OidcDiscoveryDoc;
  expect(doc.issuer).toBe(`${API_URL}/${ctx.app.slug}`);
  expect(doc.jwks_uri).toBe(`${API_URL}/${ctx.app.slug}/.well-known/jwks.json`);
  expect(doc.userinfo_endpoint).toBe(`${API_URL}/v1/${ctx.app.slug}/account/userinfo`);
  expect(doc.token_endpoint).toBe(`${API_URL}/v1/${ctx.app.slug}/auth/token`);
  expect(doc.scopes_supported).toEqual(['openid', 'email', 'profile']);
  expect(doc.subject_types_supported).toEqual(['public']);
  expect(doc.id_token_signing_alg_values_supported).toEqual(['RS256']);
  expect(doc.authorization_endpoint).toBeUndefined();
  expect(doc.response_types_supported).toBeUndefined();

  const jwks = createRemoteJWKSet(new URL(doc.jwks_uri));
  const { payload } = await jwtVerify(user.tokens.accessToken, jwks, {
    issuer: doc.issuer,
    algorithms: ['RS256'],
    typ: 'at+jwt',
  });

  expect(payload.sub).toBe(user.userId);
  expect(payload['tenant_id']).toBe(tenant.id);
  expect(payload['client_id']).toBe(client.clientId);
  expect(payload['scope']).toBeUndefined();
});

test('OIDC-02 issues verifiable ID token and matching UserInfo claims for openid email profile', async ({
  api,
  request,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const user = await registerEndUser(api, ctx, tenant, client);

  const discRes = await request.get(`${API_URL}/${ctx.app.slug}/.well-known/openid-configuration`);
  expect(discRes.status()).toBe(200);
  const doc = (await discRes.json()) as OidcDiscoveryDoc;
  const jwks = createRemoteJWKSet(new URL(doc.jwks_uri));

  const nonce = `e2e-nonce-${Date.now()}`;
  const tokenRes = await request.post(doc.token_endpoint, {
    headers: {
      'Content-Type': 'application/json',
      Origin: PUBLIC_CLIENT_ORIGIN,
    },
    data: {
      grantType: 'password',
      clientId: client.clientId,
      email: user.email,
      password: DEFAULT_PASSWORD,
      scope: 'openid email profile',
      nonce,
    },
  });
  expect(tokenRes.status()).toBe(200);
  const tokens = (await tokenRes.json()) as OidcTokenResponse;
  expect(tokens.idToken).toBeTruthy();
  expect(tokens.scope).toBe('openid email profile');

  // Verify ID token with typ: JWT
  const { payload: idClaims } = await jwtVerify(tokens.idToken!, jwks, {
    issuer: doc.issuer,
    audience: client.clientId,
    algorithms: ['RS256'],
    typ: 'JWT',
  });
  expect(idClaims.sub).toBe(user.userId);
  expect(idClaims['tenant_id']).toBe(tenant.id);
  expect(idClaims['nonce']).toBe(nonce);
  expect(idClaims['email']).toBe(user.email);
  expect(idClaims['email_verified']).toBe(true);
  expect(idClaims['auth_time']).toBeTruthy();

  // ID token must fail access-token verification (typ: at+jwt)
  await expect(
    jwtVerify(tokens.idToken!, jwks, {
      issuer: doc.issuer,
      algorithms: ['RS256'],
      typ: 'at+jwt',
    }),
  ).rejects.toThrow();

  // UserInfo returns the same claims
  const userInfoRes = await request.get(doc.userinfo_endpoint, {
    headers: {
      Authorization: `Bearer ${tokens.accessToken}`,
    },
  });
  expect(userInfoRes.status()).toBe(200);
  const userInfo = (await userInfoRes.json()) as Record<string, unknown>;
  expect(userInfo['sub']).toBe(user.userId);
  expect(userInfo['tenant_id']).toBe(tenant.id);
  expect(userInfo['email']).toBe(user.email);
  expect(userInfo['email_verified']).toBe(true);
  expect(userInfo['name']).toBe(idClaims['name']);

  // Refresh preserves auth_time and omits nonce
  const refreshRes = await request.post(doc.token_endpoint, {
    headers: {
      'Content-Type': 'application/json',
      Origin: PUBLIC_CLIENT_ORIGIN,
    },
    data: {
      grantType: 'refresh_token',
      clientId: client.clientId,
      refreshToken: tokens.refreshToken,
    },
  });
  expect(refreshRes.status()).toBe(200);
  const refreshed = (await refreshRes.json()) as OidcTokenResponse;
  expect(refreshed.idToken).toBeTruthy();
  const { payload: refreshedIdClaims } = await jwtVerify(refreshed.idToken!, jwks, {
    issuer: doc.issuer,
    audience: client.clientId,
    algorithms: ['RS256'],
    typ: 'JWT',
  });
  expect(refreshedIdClaims['auth_time']).toBe(idClaims['auth_time']);
  expect(refreshedIdClaims['nonce']).toBeUndefined();
});
