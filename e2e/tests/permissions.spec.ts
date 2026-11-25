import { test, expect } from '../support/fixtures';
import {
  assignRole,
  createConfidentialClient,
  createOwnerWithApp,
  createPermission,
  createPublicClient,
  createRole,
  createRoleTemplate,
  createTenant,
  grantRolePermission,
  registerEndUser,
  waitForAuditEvent,
} from '../support/scenario';
import {
  chooseRowAction,
  confirmInDialog,
  expectToast,
  openWithPlatformSession,
} from '../support/browser';
import { expectOk, expectProblem } from '../support/api';
import { decodeJwt } from '../support/jwt';
import { uid } from '../support/ids';

test('PERM-01 creates a manual permission', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/permissions`,
  );
  await page.getByRole('button', { name: 'Create permission', exact: true }).click();

  const createDialog = page.getByRole('dialog', { name: 'Create permission', exact: true });
  await createDialog.getByLabel('Permission name', { exact: true }).fill('invoice:read');
  await createDialog.getByLabel('Group name', { exact: true }).fill('Invoices');
  await createDialog.getByLabel('Description', { exact: true }).fill('Read invoices');
  await createDialog.getByRole('button', { name: 'Create permission', exact: true }).click();

  await expect(page.getByRole('row', { name: /invoice:read/ })).toBeVisible();
  await expect(page.getByText('Invoices').first()).toBeVisible();
  await expect(
    page.getByRole('button', { name: 'Actions for invoice:read', exact: true }),
  ).toBeVisible();

  const listRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/permissions?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const listBody = (await listRes.json()) as {
    content: Array<{ name: string; source: string; status: string }>;
  };
  const perm = listBody.content.find((p) => p.name === 'invoice:read');
  expect(perm).toBeTruthy();
  expect(perm!.source).toBe('MANUAL');
  expect(perm!.status).toBe('ACTIVE');

  for (const invalidName of ['Invoice:Read', 'invoice read']) {
    const res = await api.post(
      `/api/v1/apps/${ctx.app.id}/permissions`,
      ctx.owner.tokens.accessToken,
      {
        name: invalidName,
        groupName: 'Invoices',
      },
    );
    await expectProblem(res, 400, 'validation_failed');
  }
});

test('PERM-02 rejects a duplicate permission name', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  await createPermission(api, ctx, 'invoice:read', 'Invoices');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/permissions`,
  );
  await page.getByRole('button', { name: 'Create permission', exact: true }).click();

  const createDialog = page.getByRole('dialog', { name: 'Create permission', exact: true });
  await createDialog.getByLabel('Permission name', { exact: true }).fill('invoice:read');
  await createDialog.getByLabel('Group name', { exact: true }).fill('Invoices');
  await createDialog.getByRole('button', { name: 'Create permission', exact: true }).click();

  await expect(createDialog).toBeVisible();
  await expect(
    createDialog.getByText('The request conflicts with the current state of the resource.'),
  ).toBeVisible();

  const apiRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/permissions`,
    ctx.owner.tokens.accessToken,
    {
      name: 'invoice:read',
      groupName: 'Invoices',
    },
  );
  await expectProblem(apiRes, 409, 'conflict');
});

test('PERM-03 updates and deletes a manual permission', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const perm = await createPermission(api, ctx, `perm:${uid()}`, 'GroupA');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/permissions`,
  );
  await chooseRowAction(page, `Actions for ${perm.name}`, 'Edit');

  const editDialog = page.getByRole('dialog', { name: 'Edit permission', exact: true });
  await editDialog.getByLabel('Description', { exact: true }).fill('Updated description');
  await editDialog.getByRole('button', { name: 'Save changes', exact: true }).click();

  const row = page.getByRole('row', { name: new RegExp(perm.name) });
  await expect(row.getByText('Updated description')).toBeVisible();

  await chooseRowAction(page, `Actions for ${perm.name}`, 'Delete');
  await confirmInDialog(page, 'Delete permission', 'Delete');

  await expectToast(page, 'Permission deleted successfully.');
  await expect(page.getByRole('row', { name: new RegExp(perm.name) })).toHaveCount(0);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'PERMISSION_UPDATED');
  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'PERMISSION_DELETED');
});

test('PERM-04 does not delete a permission that is in use', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const perm1 = await createPermission(api, ctx, `inuse1:${uid()}`, 'Group');
  const perm2 = await createPermission(api, ctx, `inuse2:${uid()}`, 'Group');
  const tenant = await createTenant(api, ctx);

  await createRole(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id, 'EDITOR', [perm1.id]);
  await createRoleTemplate(api, ctx, 'VIEWER', [perm2.id]);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/permissions`,
  );
  await chooseRowAction(page, `Actions for ${perm1.name}`, 'Delete');
  await confirmInDialog(page, 'Delete permission', 'Delete');

  await expect(
    page.getByText(
      'This permission is assigned to roles or role templates. Remove it from them first.',
    ),
  ).toBeVisible();
  await expect(page.getByRole('row', { name: new RegExp(perm1.name) })).toBeVisible();

  const del1Res = await api.delete(
    `/api/v1/apps/${ctx.app.id}/permissions/${perm1.id}`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(del1Res, 409, 'permission_in_use');

  const del2Res = await api.delete(
    `/api/v1/apps/${ctx.app.id}/permissions/${perm2.id}`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(del2Res, 409, 'permission_in_use');
});

test('PERM-05 syncs code-managed permissions from a service', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const client = await createConfidentialClient(api, ctx);

  const syncRes = await api.syncPermissions(
    ctx.app.slug,
    { clientId: client.clientId, secret: client.secret },
    [
      { name: 'invoice:read', group: 'Invoices', description: 'Read invoices' },
      { name: 'invoice:delete', group: 'Invoices' },
    ],
  );
  await expectOk(syncRes);
  const syncBody = (await syncRes.json()) as { created: number };
  expect(syncBody.created).toBe(2);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/permissions`,
  );
  const rowRead = page.getByRole('row', { name: /invoice:read/ });
  const rowDelete = page.getByRole('row', { name: /invoice:delete/ });
  await expect(rowRead).toBeVisible();
  await expect(rowDelete).toBeVisible();

  await expect(rowRead.getByLabel('Managed by code')).toBeVisible();
  await expect(rowRead.getByRole('button', { name: 'Actions for invoice:read' })).toHaveCount(0);

  const listRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/permissions?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const listBody = (await listRes.json()) as {
    content: Array<{ id: string; name: string; source: string }>;
  };
  const permRead = listBody.content.find((p) => p.name === 'invoice:read');
  const permDelete = listBody.content.find((p) => p.name === 'invoice:delete');
  expect(permRead?.source).toBe('CODE');
  expect(permDelete?.source).toBe('CODE');

  const patchRes = await api.patch(
    `/api/v1/apps/${ctx.app.id}/permissions/${permRead!.id}`,
    ctx.owner.tokens.accessToken,
    { description: 'Changed' },
  );
  await expectProblem(patchRes, 409, 'permission_read_only');

  const delRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/permissions/${permRead!.id}`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(delRes, 409, 'permission_read_only');
});

test('PERM-06 keeps sync idempotent and deprecates missing permissions', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const client = await createConfidentialClient(api, ctx);

  await api.syncPermissions(ctx.app.slug, { clientId: client.clientId, secret: client.secret }, [
    { name: 'invoice:read', group: 'Invoices', description: 'Read invoices' },
    { name: 'invoice:delete', group: 'Invoices' },
  ]);

  // Step 1: Resend identical items
  const sync1Res = await api.syncPermissions(
    ctx.app.slug,
    { clientId: client.clientId, secret: client.secret },
    [
      { name: 'invoice:read', group: 'Invoices', description: 'Read invoices' },
      { name: 'invoice:delete', group: 'Invoices' },
    ],
  );
  const body1 = (await sync1Res.json()) as { created: number; updated: number; deprecated: number };
  expect(body1.created).toBe(0);
  expect(body1.updated).toBe(0);
  expect(body1.deprecated).toBe(0);

  // Step 2: Update description of invoice:read
  const sync2Res = await api.syncPermissions(
    ctx.app.slug,
    { clientId: client.clientId, secret: client.secret },
    [
      { name: 'invoice:read', group: 'Invoices', description: 'Read all invoices' },
      { name: 'invoice:delete', group: 'Invoices' },
    ],
  );
  const body2 = (await sync2Res.json()) as { updated: number };
  expect(body2.updated).toBe(1);

  const list2Res = await api.get(
    `/api/v1/apps/${ctx.app.id}/permissions?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const list2 = (await list2Res.json()) as {
    content: Array<{ name: string; description: string; status: string }>;
  };
  const readPerm2 = list2.content.find((p) => p.name === 'invoice:read');
  expect(readPerm2?.description).toBe('Read all invoices');

  // Step 3: Omit invoice:delete
  const sync3Res = await api.syncPermissions(
    ctx.app.slug,
    { clientId: client.clientId, secret: client.secret },
    [{ name: 'invoice:read', group: 'Invoices', description: 'Read all invoices' }],
  );
  const body3 = (await sync3Res.json()) as { deprecated: number };
  expect(body3.deprecated).toBe(1);

  const list3Res = await api.get(
    `/api/v1/apps/${ctx.app.id}/permissions?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const list3 = (await list3Res.json()) as {
    content: Array<{ name: string; status: string }>;
  };
  const delPerm3 = list3.content.find((p) => p.name === 'invoice:delete');
  expect(delPerm3?.status).toBe('DEPRECATED');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/permissions`,
  );
  const rowDelete = page.getByRole('row', { name: /invoice:delete/ });
  await expect(rowDelete.getByText('Deprecated', { exact: true })).toBeVisible();

  // Step 4: Resend both
  await api.syncPermissions(ctx.app.slug, { clientId: client.clientId, secret: client.secret }, [
    { name: 'invoice:read', group: 'Invoices', description: 'Read all invoices' },
    { name: 'invoice:delete', group: 'Invoices' },
  ]);

  const list4Res = await api.get(
    `/api/v1/apps/${ctx.app.id}/permissions?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const list4 = (await list4Res.json()) as {
    content: Array<{ name: string; status: string }>;
  };
  const delPerm4 = list4.content.find((p) => p.name === 'invoice:delete');
  expect(delPerm4?.status).toBe('ACTIVE');
});

test('PERM-07 keeps a permission name owned by a single client', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const clientA = await createConfidentialClient(api, ctx);
  const clientB = await createConfidentialClient(api, ctx);
  await createPermission(api, ctx, 'manual:perm');

  await api.syncPermissions(ctx.app.slug, { clientId: clientA.clientId, secret: clientA.secret }, [
    { name: 'invoice:read', group: 'Invoices' },
  ]);

  const res1 = await api.syncPermissions(
    ctx.app.slug,
    { clientId: clientB.clientId, secret: clientB.secret },
    [{ name: 'invoice:read', group: 'Invoices' }],
  );
  await expectProblem(res1, 409, 'permission_owned_by_other_client');

  const res2 = await api.syncPermissions(
    ctx.app.slug,
    { clientId: clientB.clientId, secret: clientB.secret },
    [{ name: 'manual:perm', group: 'E2E' }],
  );
  await expectProblem(res2, 409, 'permission_owned_by_other_client');
});

test('PERM-08 resolves role permissions from role_ids in the access token', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const publicClient = await createPublicClient(api, ctx);
  const confClient = await createConfidentialClient(api, ctx);
  const perm = await createPermission(api, ctx, 'invoice:read', 'Invoices');

  const role1 = await createRole(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    `ROLE_R1_${uid()}`,
    [perm.id],
  );
  const role2 = await createRole(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    `ROLE_R2_${uid()}`,
    [],
  );

  const endUser = await registerEndUser(api, ctx, tenant, publicClient);
  await assignRole(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    endUser.userId,
    role1.id,
  );
  await assignRole(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    endUser.userId,
    role2.id,
  );

  const loginRes = await api.appLogin(ctx.app.slug, {
    clientId: publicClient.clientId,
    email: endUser.email,
    password: endUser.password,
  });
  const tokens = (await loginRes.json()) as { accessToken: string };
  const claims = decodeJwt(tokens.accessToken).claims;

  expect(claims.roles).toContain(role1.name);
  expect(claims.roles).toContain(role2.name);

  expect(claims.role_ids).toEqual([...(claims.role_ids ?? [])].sort());
  expect(claims.role_ids).toContain(role1.id);
  expect(claims.role_ids).toContain(role2.id);

  const rpRes = await api.rolePermissions(
    ctx.app.slug,
    { clientId: confClient.clientId, secret: confClient.secret },
    claims.role_ids ?? [],
  );
  await expectOk(rpRes);
  const rpBody = (await rpRes.json()) as Record<string, string[]>;
  expect(rpBody[role1.id]).toEqual(['invoice:read']);
  expect(rpBody[role2.id]).toEqual([]);
});

test('PERM-09 authenticates service API calls', async ({ api }) => {
  const ctxA = await createOwnerWithApp(api);
  const clientA = await createConfidentialClient(api, ctxA);
  const publicClientA = await createPublicClient(api, ctxA);

  const ctxB = await createOwnerWithApp(api);
  const clientB = await createConfidentialClient(api, ctxB);

  // 1. undefined credentials
  const res1 = await api.syncPermissions(ctxA.app.slug, undefined, []);
  expect(res1.status()).toBe(401);

  // 2. A client + wrong secret
  const res2 = await api.syncPermissions(
    ctxA.app.slug,
    { clientId: clientA.clientId, secret: 'wrong-secret' },
    [],
  );
  expect(res2.status()).toBe(401);

  // 3. A public client + any secret
  const res3 = await api.syncPermissions(
    ctxA.app.slug,
    { clientId: publicClientA.clientId, secret: 'any-secret' },
    [],
  );
  expect(res3.status()).toBe(401);

  // 4. B confidential client + valid B secret against app A
  const res4 = await api.syncPermissions(
    ctxA.app.slug,
    { clientId: clientB.clientId, secret: clientB.secret },
    [],
  );
  expect(res4.status()).toBe(401);
});

test('ROLE-01 serves role permissions with cache headers', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createConfidentialClient(api, ctx);
  const perm1 = await createPermission(api, ctx, `p1:${uid()}`, 'Group');
  const perm2 = await createPermission(api, ctx, `p2:${uid()}`, 'Group');

  const role1 = await createRole(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    `R1_${uid()}`,
    [perm1.id],
  );
  const role2 = await createRole(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    `R2_${uid()}`,
    [],
  );

  const creds = { clientId: client.clientId, secret: client.secret };

  // Step 1: Initial call
  const res1 = await api.rolePermissions(ctx.app.slug, creds, [role1.id, role2.id]);
  expect(res1.status()).toBe(200);
  const etag1 = res1.headers()['etag'];
  expect(etag1).toBeTruthy();
  const cacheControl = res1.headers()['cache-control'];
  expect(cacheControl).toContain('private');
  expect(cacheControl).toContain('max-age=60');

  // Step 2: Call with If-None-Match
  const res2 = await api.rolePermissions(ctx.app.slug, creds, [role1.id, role2.id], etag1);
  expect(res2.status()).toBe(304);
  const body2 = await res2.text();
  expect(body2).toBe('');

  // Step 3: Grant perm2 to role1, repeat with old ETag
  await grantRolePermission(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    role1.id,
    perm2.id,
  );
  const res3 = await api.rolePermissions(ctx.app.slug, creds, [role1.id, role2.id], etag1);
  expect(res3.status()).toBe(200);
  const etag3 = res3.headers()['etag'];
  expect(etag3).toBeTruthy();
  expect(etag3).not.toBe(etag1);

  // Step 4: Reverse role order without ETag
  const res4 = await api.rolePermissions(ctx.app.slug, creds, [role2.id, role1.id]);
  expect(res4.status()).toBe(200);
  const etag4 = res4.headers()['etag'];
  expect(etag4).toBe(etag3);
});
