import { test, expect } from '../support/fixtures';
import {
  createOwnerWithApp,
  createTenant,
  createTenantManager,
  createPublicClient,
  registerEndUser,
  createRole,
  inviteEndUser,
  createRoleTemplate,
  listRoles,
  waitForAuditEvent,
} from '../support/scenario';
import {
  openWithPlatformSession,
  openWithAppSession,
  signInTenantConsole,
  chooseRowAction,
  confirmInDialog,
  expectToast,
  alertWithTitle,
  dialog,
} from '../support/browser';
import { uniqueName, uniqueSlug } from '../support/ids';
import { expectProblem, expectOk } from '../support/api';

test('TEN-01 creates a tenant with the built-in tenant manager role', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenantName = uniqueName('Tenant');
  const tenantSlug = uniqueSlug('t');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants`,
  );

  await page.getByRole('button', { name: 'Create tenant', exact: true }).first().click();
  const modal = dialog(page, 'Create tenant');
  await modal.getByLabel('Tenant name *', { exact: true }).fill(tenantName);
  await modal.getByLabel('Slug *', { exact: true }).fill(tenantSlug);
  await modal.getByRole('button', { name: 'Create tenant', exact: true }).click();

  const row = page.getByRole('row', { name: new RegExp(tenantName) });
  await expect(row).toBeVisible();
  await expect(row.getByText('Active', { exact: true })).toBeVisible();

  const tenantsRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants`,
    ctx.owner.tokens.accessToken,
  );
  const tenantsBody = (await tenantsRes.json()) as {
    content: Array<{ id: string; name: string; slug: string }>;
  };
  const createdTenant = tenantsBody.content.find((t) => t.slug === tenantSlug);
  expect(createdTenant).toBeTruthy();

  const detailRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${createdTenant!.id}`,
    ctx.owner.tokens.accessToken,
  );
  const detail = (await detailRes.json()) as {
    status: string;
    selfRegistrationEnabled: boolean;
  };
  expect(detail.status).toBe('ACTIVE');
  expect(detail.selfRegistrationEnabled).toBe(true);

  await row.getByRole('link', { name: tenantName }).click();
  await page
    .getByRole('navigation', { name: 'Tenant sections' })
    .getByRole('link', { name: 'Roles' })
    .click();

  const roleRow = page.getByRole('row', { name: /TENANT_MANAGER/ });
  await expect(roleRow).toBeVisible();
  await expect(roleRow.getByText('Built-in', { exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'Actions for TENANT_MANAGER', exact: true }).click();
  await expect(page.getByRole('menuitem', { name: 'Delete' })).toHaveCount(0);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'TENANT_CREATED');
});

test('TEN-02 keeps tenant slugs unique per application', async ({ page, api }) => {
  const ctxA = await createOwnerWithApp(api);
  const ctxB = await createOwnerWithApp(api);
  const tenantA = await createTenant(api, ctxA);

  await openWithPlatformSession(
    page,
    ctxA.owner.tokens.refreshToken,
    `/admin/apps/${ctxA.app.id}/tenants`,
  );

  await page.getByRole('button', { name: 'Create tenant', exact: true }).first().click();
  const modal = dialog(page, 'Create tenant');
  await modal.getByLabel('Tenant name *', { exact: true }).fill(uniqueName('TenantDup'));
  await modal.getByLabel('Slug *', { exact: true }).fill(tenantA.slug);
  await modal.getByRole('button', { name: 'Create tenant', exact: true }).click();

  await expect(modal).toBeVisible();
  await expect(
    modal.getByText('This slug is already taken. Please choose another one.'),
  ).toBeVisible();

  const conflictRes = await api.post(
    `/api/v1/apps/${ctxA.app.id}/tenants`,
    ctxA.owner.tokens.accessToken,
    { name: uniqueName('Conflict'), slug: tenantA.slug },
  );
  await expectProblem(conflictRes, 409, 'slug_taken');

  const tenantB = await createTenant(api, ctxB, { slug: tenantA.slug });
  expect(tenantB.slug).toBe(tenantA.slug);
});

test('TEN-04 disables and enables a tenant', async ({ page, api, context, browser }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  const tmContext = await browser.newContext();
  const tmPage = await tmContext.newPage();

  try {
    await openWithAppSession(
      tmPage,
      ctx.app.slug,
      tm.tokens.refreshToken,
      `/${ctx.app.slug}/tenant/users`,
    );
    await expect(tmPage.getByRole('heading', { name: 'Users & members' })).toBeVisible();

    await openWithPlatformSession(
      page,
      ctx.owner.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/settings`,
    );

    await page.getByRole('button', { name: 'Disable tenant', exact: true }).click();
    await confirmInDialog(page, 'Disable tenant', 'Disable tenant');
    await expectToast(page, 'Tenant disabled.');

    await tmPage.reload();
    await expect(tmPage).toHaveURL(new RegExp(`/${ctx.app.slug}/login`));

    const refreshRes = await api.appRefresh(
      ctx.app.slug,
      client.clientId,
      endUser.tokens.refreshToken,
    );
    await expectProblem(refreshRes, 401, 'invalid_grant');

    await signInTenantConsole(tmPage, ctx.app.slug, tm.email, tm.password);
    const tmAlert = alertWithTitle(tmPage, "Couldn't sign you in");
    await expect(tmAlert).toBeVisible();
    await expect(
      tmAlert.getByText('This account has been disabled. Please contact your administrator.'),
    ).toBeVisible();

    const loginRes = await api.appLogin(ctx.app.slug, {
      clientId: client.clientId,
      email: endUser.email,
      password: endUser.password,
    });
    await expectProblem(loginRes, 403, 'account_disabled');

    await page.getByRole('button', { name: 'Enable tenant', exact: true }).click();
    await confirmInDialog(page, 'Enable tenant', 'Enable tenant');
    await expectToast(page, 'Tenant enabled.');

    await signInTenantConsole(tmPage, ctx.app.slug, tm.email, tm.password);
    await expect(tmPage).toHaveURL(new RegExp(`/${ctx.app.slug}/tenant/overview`));

    const loginAfterRes = await api.appLogin(ctx.app.slug, {
      clientId: client.clientId,
      email: endUser.email,
      password: endUser.password,
    });
    await expectOk(loginAfterRes);

    await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'TENANT_DISABLED');
    await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'TENANT_ENABLED');
  } finally {
    await tmContext.close();
  }
});

test('TEN-05 deletes a tenant only after it is disabled', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  await createRole(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id, 'CUSTOM_ROLE');
  await inviteEndUser(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id);

  const deleteActiveRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(deleteActiveRes, 409, 'tenant_must_be_inactive');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/settings`,
  );

  const deleteBtn = page.getByRole('button', { name: 'Delete tenant', exact: true });
  await expect(deleteBtn).toBeDisabled();
  await expect(page.getByText('Disable the tenant before deleting it.')).toBeVisible();

  await page.getByRole('button', { name: 'Disable tenant', exact: true }).click();
  await confirmInDialog(page, 'Disable tenant', 'Disable tenant');
  await expectToast(page, 'Tenant disabled.');

  await deleteBtn.click();
  await confirmInDialog(page, 'Delete tenant', 'Delete tenant', tenant.slug);
  await expectToast(page, 'Tenant deleted.');

  const getTenantRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}`,
    ctx.owner.tokens.accessToken,
  );
  expect(getTenantRes.status()).toBe(404);

  const getUsersRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users`,
    ctx.owner.tokens.accessToken,
  );
  expect(getUsersRes.status()).toBe(404);
});

test('TEN-06 updates tenant settings and rejects the tenant manager role as default', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  await createRoleTemplate(api, ctx, 'EDITOR', []);
  const tenant = await createTenant(api, ctx);
  const roles = await listRoles(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id);
  const tmRole = roles.find((r) => r.name === 'TENANT_MANAGER');
  expect(tmRole).toBeTruthy();

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/settings`,
  );

  // Wait for initial tenant data to load into the form before interacting
  await expect(page.getByLabel('Tenant name', { exact: true })).toHaveValue(tenant.name);

  const selfRegCheckbox = page.getByRole('checkbox', { name: 'Allow self-registration' });
  await selfRegCheckbox.uncheck();

  const defaultRoleSelect = page.getByLabel('Default role for new users', { exact: true });
  await defaultRoleSelect.selectOption({ label: 'EDITOR' });

  await page.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expectToast(page, 'Tenant settings saved.');

  await page.reload();

  await expect(selfRegCheckbox).not.toBeChecked();
  await expect(defaultRoleSelect).toHaveValue(roles.find((r) => r.name === 'EDITOR')?.id || '');

  const tmOption = page
    .getByLabel('Default role for new users', { exact: true })
    .getByRole('option', { name: 'TENANT_MANAGER' });
  await expect(tmOption).toHaveCount(0);

  const patchRes = await api.patch(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/settings`,
    ctx.owner.tokens.accessToken,
    { defaultRoleId: tmRole!.id },
  );
  await expectProblem(patchRes, 400, 'invalid_default_role');
});
