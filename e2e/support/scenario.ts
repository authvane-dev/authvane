import { expect } from '@playwright/test';
import { PagedResponse, TokenPair, BrehonApi, consoleClientId, expectOk, readJson } from './api';
import { DEFAULT_PASSWORD, PUBLIC_CLIENT_ORIGIN } from './env';
import { uid, uniqueEmail, uniqueName, uniqueSlug } from './ids';
import { decodeJwt } from './jwt';
import {
  MAIL_SUBJECTS,
  extractToken,
  extractTokenLink,
  getMessage,
  searchMessages,
  waitForLatestMessage,
  waitForMessages,
} from './mailpit';

export interface AppManagerAccount {
  managerId: string;
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  tokens: TokenPair;
}

export interface AppRef {
  id: string;
  slug: string;
  name: string;
}

export interface OwnerContext {
  owner: AppManagerAccount;
  app: AppRef;
}

export interface TenantRef {
  id: string;
  slug: string;
  name: string;
}

export interface ClientRef {
  id: string;
  clientId: string;
  name: string;
  secret: string;
}

export interface UserAccount {
  userId: string;
  email: string;
  password: string;
  clientId: string;
  tokens: TokenPair;
}

export interface PermissionRef {
  id: string;
  name: string;
}

export interface RoleRef {
  id: string;
  name: string;
}

export interface AuditEvent {
  id: string;
  appId: string | null;
  tenantId: string | null;
  actor: string;
  eventType: string;
  targetType: string | null;
  targetId: string | null;
  details: Record<string, unknown>;
  createdAt: string;
}

interface ManagerItem {
  id: string;
  appManagerId: string;
  email: string;
  status: string;
  primaryOwner: boolean;
}

export interface PendingPlatformAccount {
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  appName: string;
  appSlug: string;
}

export async function signupPlatformAccount(
  api: BrehonApi,
  options: Partial<PendingPlatformAccount> = {},
): Promise<PendingPlatformAccount> {
  const account: PendingPlatformAccount = {
    email: options.email ?? uniqueEmail('owner'),
    password: options.password ?? DEFAULT_PASSWORD,
    firstName: options.firstName ?? 'Owner',
    lastName: options.lastName ?? uid(),
    appName: options.appName ?? uniqueName('App'),
    appSlug: options.appSlug ?? uniqueSlug(),
  };
  await expectOk(await api.platformSignup(account));
  return account;
}

export async function verifyPlatformAccount(api: BrehonApi, email: string): Promise<void> {
  const message = await waitForLatestMessage(email, MAIL_SUBJECTS.platformVerifyEmail);
  await expectOk(await api.platformVerifyEmail(extractToken(extractTokenLink(message))));
}

export async function loginPlatform(
  api: BrehonApi,
  email: string,
  password: string,
): Promise<TokenPair> {
  return readJson<TokenPair>(await api.platformLogin(email, password));
}

export async function findManager(
  api: BrehonApi,
  token: string,
  appId: string,
  email: string,
): Promise<ManagerItem> {
  const page = await readJson<PagedResponse<ManagerItem>>(
    await api.get(`/api/v1/apps/${appId}/managers`, token, { size: 100 }),
  );
  const manager = page.content.find((item) => item.email.toLowerCase() === email.toLowerCase());
  expect(manager, `Manager ${email} in app ${appId}`).toBeTruthy();
  return manager!;
}

export async function createOwnerWithApp(
  api: BrehonApi,
  options: Partial<PendingPlatformAccount> = {},
): Promise<OwnerContext> {
  const account = await signupPlatformAccount(api, options);
  await verifyPlatformAccount(api, account.email);
  const tokens = await loginPlatform(api, account.email, account.password);
  const apps = await readJson<PagedResponse<AppRef>>(
    await api.get('/api/v1/apps', tokens.accessToken, { size: 100 }),
  );
  const app = apps.content.find((item) => item.slug === account.appSlug);
  expect(app, `App ${account.appSlug}`).toBeTruthy();
  const manager = await findManager(api, tokens.accessToken, app!.id, account.email);
  return {
    owner: {
      managerId: manager.appManagerId,
      email: account.email,
      password: account.password,
      firstName: account.firstName,
      lastName: account.lastName,
      tokens,
    },
    app: { id: app!.id, slug: app!.slug, name: app!.name },
  };
}

export async function createAppForOwner(api: BrehonApi, ctx: OwnerContext): Promise<AppRef> {
  return readJson<AppRef>(
    await api.post('/api/v1/apps', ctx.owner.tokens.accessToken, {
      name: uniqueName('App'),
      slug: uniqueSlug(),
    }),
  );
}

export async function inviteManager(
  api: BrehonApi,
  ctx: OwnerContext,
  email: string = uniqueEmail('manager'),
): Promise<{ email: string; firstName: string; lastName: string }> {
  const invite = { email, firstName: 'Manager', lastName: uid() };
  await expectOk(
    await api.post(`/api/v1/apps/${ctx.app.id}/managers`, ctx.owner.tokens.accessToken, invite),
  );
  return invite;
}

export async function createActiveManager(
  api: BrehonApi,
  ctx: OwnerContext,
): Promise<AppManagerAccount> {
  const invite = await inviteManager(api, ctx);
  const message = await waitForLatestMessage(invite.email, MAIL_SUBJECTS.platformInvitation);
  await expectOk(
    await api.platformAcceptInvitation({
      token: extractToken(extractTokenLink(message)),
      password: DEFAULT_PASSWORD,
      firstName: invite.firstName,
      lastName: invite.lastName,
    }),
  );
  const tokens = await loginPlatform(api, invite.email, DEFAULT_PASSWORD);
  const manager = await findManager(api, tokens.accessToken, ctx.app.id, invite.email);
  return { ...invite, managerId: manager.appManagerId, password: DEFAULT_PASSWORD, tokens };
}

export async function createTenant(
  api: BrehonApi,
  ctx: OwnerContext,
  options: { slug?: string; name?: string; selfRegistrationEnabled?: boolean } = {},
): Promise<TenantRef> {
  return readJson<TenantRef>(
    await api.post(`/api/v1/apps/${ctx.app.id}/tenants`, ctx.owner.tokens.accessToken, {
      slug: options.slug ?? uniqueSlug('t'),
      name: options.name ?? uniqueName('Tenant'),
      selfRegistrationEnabled: options.selfRegistrationEnabled ?? true,
    }),
  );
}

export async function createConfidentialClient(
  api: BrehonApi,
  ctx: OwnerContext,
  name: string = uniqueName('Service'),
): Promise<ClientRef> {
  const created = await readJson<{
    id: string;
    clientId: string;
    name: string;
    clientSecret: string;
  }>(
    await api.post(`/api/v1/apps/${ctx.app.id}/clients`, ctx.owner.tokens.accessToken, {
      name,
      clientType: 'CONFIDENTIAL',
    }),
  );
  return {
    id: created.id,
    clientId: created.clientId,
    name: created.name,
    secret: created.clientSecret,
  };
}

export async function createPublicClient(
  api: BrehonApi,
  ctx: OwnerContext,
  allowedOrigins: string[] = [PUBLIC_CLIENT_ORIGIN],
): Promise<ClientRef> {
  const created = await readJson<{ id: string; clientId: string; name: string }>(
    await api.post(`/api/v1/apps/${ctx.app.id}/clients`, ctx.owner.tokens.accessToken, {
      name: uniqueName('Web'),
      clientType: 'PUBLIC',
      allowedOrigins,
    }),
  );
  return { id: created.id, clientId: created.clientId, name: created.name, secret: '' };
}

export async function createPermission(
  api: BrehonApi,
  ctx: OwnerContext,
  name: string = `e2e:${uid()}`,
  groupName = 'E2E',
): Promise<PermissionRef> {
  return readJson<PermissionRef>(
    await api.post(`/api/v1/apps/${ctx.app.id}/permissions`, ctx.owner.tokens.accessToken, {
      name,
      groupName,
      description: `Permission ${name}`,
    }),
  );
}

export async function createRoleTemplate(
  api: BrehonApi,
  ctx: OwnerContext,
  name: string,
  permissionIds: string[],
): Promise<RoleRef> {
  return readJson<RoleRef>(
    await api.post(`/api/v1/apps/${ctx.app.id}/role-templates`, ctx.owner.tokens.accessToken, {
      name,
      permissionIds,
    }),
  );
}

export async function createRole(
  api: BrehonApi,
  token: string,
  appId: string,
  tenantId: string,
  name: string = `ROLE_${uid().toUpperCase()}`,
  permissionIds: string[] = [],
): Promise<RoleRef> {
  return readJson<RoleRef>(
    await api.post(`/api/v1/apps/${appId}/tenants/${tenantId}/roles`, token, {
      name,
      permissionIds,
    }),
  );
}

export async function listRoles(
  api: BrehonApi,
  token: string,
  appId: string,
  tenantId: string,
): Promise<RoleRef[]> {
  const page = await readJson<PagedResponse<RoleRef>>(
    await api.get(`/api/v1/apps/${appId}/tenants/${tenantId}/roles`, token, { size: 100 }),
  );
  return page.content;
}

export async function grantRolePermission(
  api: BrehonApi,
  token: string,
  appId: string,
  tenantId: string,
  roleId: string,
  permissionId: string,
): Promise<void> {
  await expectOk(
    await api.post(
      `/api/v1/apps/${appId}/tenants/${tenantId}/roles/${roleId}/permissions/${permissionId}`,
      token,
    ),
  );
}

export async function assignRole(
  api: BrehonApi,
  token: string,
  appId: string,
  tenantId: string,
  userId: string,
  roleId: string,
): Promise<void> {
  await expectOk(
    await api.post(
      `/api/v1/apps/${appId}/tenants/${tenantId}/users/${userId}/roles/${roleId}`,
      token,
    ),
  );
}

export async function updateTenantSettings(
  api: BrehonApi,
  ctx: OwnerContext,
  tenantId: string,
  settings: { selfRegistrationEnabled?: boolean; defaultRoleId?: string | null },
): Promise<void> {
  await expectOk(
    await api.patch(
      `/api/v1/apps/${ctx.app.id}/tenants/${tenantId}/settings`,
      ctx.owner.tokens.accessToken,
      settings,
    ),
  );
}

export async function loginApp(
  api: BrehonApi,
  appSlug: string,
  clientId: string,
  email: string,
  password: string,
): Promise<TokenPair> {
  return readJson<TokenPair>(await api.appLogin(appSlug, { clientId, email, password }));
}

export async function acceptAppInvitation(
  api: BrehonApi,
  appSlug: string,
  email: string,
  password: string = DEFAULT_PASSWORD,
): Promise<void> {
  const message = await waitForLatestMessage(email, MAIL_SUBJECTS.appInvitation);
  await expectOk(
    await api.appAcceptInvitation(appSlug, {
      token: extractToken(extractTokenLink(message)),
      password,
      firstName: 'Invited',
      lastName: uid(),
    }),
  );
}

export async function createTenantManager(
  api: BrehonApi,
  ctx: OwnerContext,
  tenant: TenantRef,
): Promise<UserAccount> {
  const email = uniqueEmail('tm');
  const created = await readJson<{ userId: string }>(
    await api.post(
      `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
      ctx.owner.tokens.accessToken,
      { email, firstName: 'Tenant', lastName: uid() },
    ),
  );
  await acceptAppInvitation(api, ctx.app.slug, email);
  const clientId = consoleClientId(ctx.app.slug);
  const tokens = await loginApp(api, ctx.app.slug, clientId, email, DEFAULT_PASSWORD);
  return { userId: created.userId, email, password: DEFAULT_PASSWORD, clientId, tokens };
}

export async function registerEndUser(
  api: BrehonApi,
  ctx: OwnerContext,
  tenant: TenantRef,
  client: ClientRef,
  email: string = uniqueEmail('eu'),
  password: string = DEFAULT_PASSWORD,
): Promise<UserAccount> {
  const previous = (await searchMessages(email, MAIL_SUBJECTS.appVerifyEmail)).length;
  await expectOk(
    await api.appRegister(ctx.app.slug, {
      clientId: client.clientId,
      tenantSlug: tenant.slug,
      email,
      password,
      firstName: 'End',
      lastName: uid(),
    }),
  );
  const messages = await waitForMessages(email, MAIL_SUBJECTS.appVerifyEmail, previous + 1);
  const message = await getMessage(messages[messages.length - 1].ID);
  await expectOk(await api.appVerifyEmail(ctx.app.slug, extractToken(extractTokenLink(message))));
  const tokens = await loginApp(api, ctx.app.slug, client.clientId, email, password);
  return {
    userId: decodeJwt(tokens.accessToken).claims.sub,
    email,
    password,
    clientId: client.clientId,
    tokens,
  };
}

export async function inviteEndUser(
  api: BrehonApi,
  token: string,
  appId: string,
  tenantId: string,
  roleIds: string[] = [],
  email: string = uniqueEmail('user'),
): Promise<{ userId: string; email: string }> {
  const created = await readJson<{ id: string }>(
    await api.post(`/api/v1/apps/${appId}/tenants/${tenantId}/users`, token, {
      email,
      firstName: 'User',
      lastName: uid(),
      roleIds,
    }),
  );
  return { userId: created.id, email };
}

export async function listAuditEvents(
  api: BrehonApi,
  token: string,
  appId: string,
  params: { eventType?: string; tenantId?: string } = {},
): Promise<AuditEvent[]> {
  const page = await readJson<PagedResponse<AuditEvent>>(
    await api.get(`/api/v1/apps/${appId}/audit-events`, token, { ...params, size: 100 }),
  );
  return page.content;
}

export async function waitForAuditEvent(
  api: BrehonApi,
  token: string,
  appId: string,
  eventType: string,
  targetId?: string,
): Promise<AuditEvent> {
  let found: AuditEvent | undefined;
  await expect
    .poll(
      async () => {
        const events = await listAuditEvents(api, token, appId, { eventType });
        found = events.find((event) => (targetId ? event.targetId === targetId : true));
        return Boolean(found);
      },
      { timeout: 15_000, message: `Waiting for audit event ${eventType}` },
    )
    .toBe(true);
  return found!;
}
