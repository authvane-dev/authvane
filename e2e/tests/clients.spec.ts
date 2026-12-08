import { PUBLIC_CLIENT_ORIGIN } from '../support/env';
import { test, expect } from '../support/fixtures';
import {
  createConfidentialClient,
  createOwnerWithApp,
  createPublicClient,
  createTenant,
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
import { uniqueName } from '../support/ids';

test('CLI-01 shows a confidential client secret only once', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const clientName = uniqueName('Service');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );
  await page.getByRole('button', { name: 'Register client', exact: true }).click();

  const registerDialog = page.getByRole('dialog', { name: 'Register client', exact: true });
  await registerDialog.getByLabel('Client name', { exact: true }).fill(clientName);
  await registerDialog.getByLabel('Client type', { exact: true }).selectOption('CONFIDENTIAL');
  await registerDialog.getByRole('button', { name: 'Register client', exact: true }).click();

  const secretDialog = page.getByRole('dialog', { name: 'Client secret', exact: true });
  const secretInput = secretDialog.getByLabel('Client secret', { exact: true });
  const secret = await secretInput.inputValue();
  expect(secret.length).toBeGreaterThanOrEqual(20);

  await secretDialog.getByRole('button', { name: 'Done', exact: true }).click();
  await expect(secretDialog).toHaveCount(0);

  await expect(page.locator('body')).not.toContainText(secret);

  await chooseRowAction(page, `Actions for ${clientName}`, 'Edit');
  const editDialog = page.getByRole('dialog', { name: 'Edit client', exact: true });
  await expect(editDialog).toBeVisible();
  await expect(page.locator('body')).not.toContainText(secret);
  await editDialog.getByRole('button', { name: 'Cancel', exact: true }).click();

  const clientsRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/clients?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const clientsBody = (await clientsRes.json()) as {
    content: Array<{ id: string; name: string; clientId: string }>;
  };
  const created = clientsBody.content.find((c) => c.name === clientName);
  expect(created).toBeTruthy();

  const syncRes = await api.syncPermissions(
    ctx.app.slug,
    { clientId: created!.clientId, secret },
    [],
  );
  await expectOk(syncRes);
});

test('CLI-02 registers a public client and validates allowed origins', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const clientName = uniqueName('Public Web');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );
  await page.getByRole('button', { name: 'Register client', exact: true }).click();

  const registerDialog = page.getByRole('dialog', { name: 'Register client', exact: true });
  await registerDialog.getByLabel('Client name', { exact: true }).fill(clientName);
  await registerDialog.getByLabel('Client type', { exact: true }).selectOption('PUBLIC');
  await registerDialog.getByLabel('Allowed origins', { exact: true }).fill(PUBLIC_CLIENT_ORIGIN);
  await registerDialog.getByRole('button', { name: 'Register client', exact: true }).click();

  await expect(page.getByRole('dialog', { name: 'Client secret', exact: true })).toHaveCount(0);

  const row = page.getByRole('row', { name: new RegExp(clientName) });
  await expect(row.getByText('Public', { exact: true })).toBeVisible();
  await expect(row.getByText(`Origin: ${PUBLIC_CLIENT_ORIGIN}`)).toBeVisible();

  const invalidOrigins = ['https://x.com/path', '*', 'http://x.com/'];
  for (const origin of invalidOrigins) {
    const res = await api.post(`/api/v1/apps/${ctx.app.id}/clients`, ctx.owner.tokens.accessToken, {
      name: uniqueName('Invalid Origin'),
      clientType: 'PUBLIC',
      allowedOrigins: [origin],
    });
    await expectProblem(res, 400, 'validation_failed');
  }
});

test('CLI-03 protects the built-in console client', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const clientsRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/clients?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const clientsBody = (await clientsRes.json()) as {
    content: Array<{ id: string; builtIn: boolean; name: string }>;
  };
  const builtInClient = clientsBody.content.find((c) => c.builtIn);
  expect(builtInClient).toBeTruthy();

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );
  await expect(page.getByRole('row', { name: /Authvane Console/ })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Actions for Authvane Console' })).toHaveCount(0);

  // Updating allowed origins on built-in client -> 409 built_in_client
  const patchRes = await api.patch(
    `/api/v1/apps/${ctx.app.id}/clients/${builtInClient!.id}`,
    ctx.owner.tokens.accessToken,
    { allowedOrigins: ['http://localhost:9999'] },
  );
  await expectProblem(patchRes, 409, 'built_in_client');

  const disableRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/clients/${builtInClient!.id}/disable`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(disableRes, 409, 'built_in_client');

  const deleteRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/clients/${builtInClient!.id}`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(deleteRes, 409, 'built_in_client');
});

test('CLI-04 rotates a client secret', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const client = await createConfidentialClient(api, ctx);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );
  await chooseRowAction(page, `Actions for ${client.name}`, 'Rotate secret');
  await confirmInDialog(page, 'Rotate client secret', 'Confirm');

  await expectToast(page, 'Client secret rotated.');

  const secretDialog = page.getByRole('dialog', { name: 'Client secret', exact: true });
  const secretInput = secretDialog.getByLabel('Client secret', { exact: true });
  const newSecret = await secretInput.inputValue();
  expect(newSecret).not.toBe(client.secret);
  await secretDialog.getByRole('button', { name: 'Done', exact: true }).click();

  const oldSyncRes = await api.syncPermissions(
    ctx.app.slug,
    { clientId: client.clientId, secret: client.secret },
    [],
  );
  expect(oldSyncRes.status()).toBe(401);

  const newSyncRes = await api.syncPermissions(
    ctx.app.slug,
    { clientId: client.clientId, secret: newSecret },
    [],
  );
  await expectOk(newSyncRes);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'CLIENT_SECRET_ROTATED');
});

test('CLI-06 revokes sessions when a client is disabled', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );
  await chooseRowAction(page, `Actions for ${client.name}`, 'Disable');
  await confirmInDialog(page, 'Disable client', 'Confirm');

  const row = page.getByRole('row', { name: new RegExp(client.name) });
  await expect(row.getByText('Disabled', { exact: true })).toBeVisible();

  const refreshRes = await api.appRefresh(
    ctx.app.slug,
    client.clientId,
    endUser.tokens.refreshToken,
  );
  await expectProblem(refreshRes, 401, 'invalid_client');

  const loginRes = await api.appLogin(ctx.app.slug, {
    clientId: client.clientId,
    email: endUser.email,
    password: endUser.password,
  });
  await expectProblem(loginRes, 401, 'invalid_client');

  await chooseRowAction(page, `Actions for ${client.name}`, 'Enable');
  await confirmInDialog(page, 'Enable client', 'Confirm');

  await expect(row.getByText('Enabled', { exact: true })).toBeVisible();

  const loginAfterRes = await api.appLogin(ctx.app.slug, {
    clientId: client.clientId,
    email: endUser.email,
    password: endUser.password,
  });
  await expectOk(loginAfterRes);
});

test('CLI-07 deletes a client and its sessions', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );
  await chooseRowAction(page, `Actions for ${client.name}`, 'Delete');
  await confirmInDialog(page, 'Delete client', 'Confirm');

  await expectToast(page, 'Client deleted.');
  await expect(page.getByRole('row', { name: new RegExp(client.name) })).toHaveCount(0);

  const refreshRes = await api.appRefresh(
    ctx.app.slug,
    client.clientId,
    endUser.tokens.refreshToken,
  );
  expect(refreshRes.status()).toBe(401);
});

test('CLI-08 checks the Origin header for a public client', async ({ api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx, [PUBLIC_CLIENT_ORIGIN]);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  const okRes = await api.appLogin(
    ctx.app.slug,
    {
      clientId: client.clientId,
      email: endUser.email,
      password: endUser.password,
    },
    PUBLIC_CLIENT_ORIGIN,
  );
  await expectOk(okRes);

  const evilRes = await api.appLogin(
    ctx.app.slug,
    {
      clientId: client.clientId,
      email: endUser.email,
      password: endUser.password,
    },
    'http://evil.local',
  );
  expect(evilRes.status()).toBe(403);

  const noOriginRes = await api.appLogin(
    ctx.app.slug,
    {
      clientId: client.clientId,
      email: endUser.email,
      password: endUser.password,
    },
    undefined,
  );
  await expectOk(noOriginRes);
});

test('CLI-09 configures and updates allowed redirect URIs on a client', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const clientName = uniqueName('Federated SPA');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );
  await page.getByRole('button', { name: 'Register client', exact: true }).click();

  const registerDialog = page.getByRole('dialog', { name: 'Register client', exact: true });
  await registerDialog.getByLabel('Client name', { exact: true }).fill(clientName);
  await registerDialog.getByLabel('Client type', { exact: true }).selectOption('PUBLIC');
  await registerDialog.getByLabel('Allowed origins', { exact: true }).fill(PUBLIC_CLIENT_ORIGIN);
  await registerDialog
    .getByLabel('Allowed redirect URIs', { exact: true })
    .fill('http://localhost:4201/auth/callback\nhttps://app.example.com/auth/callback');
  await registerDialog.getByRole('button', { name: 'Register client', exact: true }).click();
  await expectToast(page, 'Client created.');

  // Edit client and update redirect URIs
  await chooseRowAction(page, `Actions for ${clientName}`, 'Edit');
  const editDialog = page.getByRole('dialog', { name: 'Edit client', exact: true });
  await expect(editDialog.getByLabel('Allowed redirect URIs', { exact: true })).toHaveValue(
    'http://localhost:4201/auth/callback\nhttps://app.example.com/auth/callback',
  );
  await editDialog
    .getByLabel('Allowed redirect URIs', { exact: true })
    .fill('http://localhost:4201/auth/callback');
  await editDialog.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expectToast(page, 'Client updated.');

  const clientsRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/clients?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const body = (await clientsRes.json()) as {
    content: Array<{ name: string; allowedRedirectUris?: string[] }>;
  };
  const updated = body.content.find((c) => c.name === clientName);
  expect(updated?.allowedRedirectUris).toEqual(['http://localhost:4201/auth/callback']);
});
