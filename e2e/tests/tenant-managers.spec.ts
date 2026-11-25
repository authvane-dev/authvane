import { test, expect } from '../support/fixtures';
import {
  createOwnerWithApp,
  createTenant,
  createTenantManager,
  createPublicClient,
  registerEndUser,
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
  statusWithTitle,
  dialog,
} from '../support/browser';
import { uniqueEmail, uniqueName, uid } from '../support/ids';
import { expectProblem, expectOk, readJson, consoleClientId } from '../support/api';
import {
  MAIL_SUBJECTS,
  waitForMessages,
  getMessage,
  extractTokenLink,
  extractToken,
  expectNoMessages,
} from '../support/mailpit';
import { CONSOLE_URL, DEFAULT_PASSWORD } from '../support/env';

test('TM-01 assigns a tenant manager with a new email', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tmEmail = uniqueEmail('tm');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
  );

  await page.getByRole('button', { name: 'Add tenant manager', exact: true }).click();
  const modal = dialog(page, 'Add tenant manager');
  await modal.getByLabel(/^First name/).fill('Jane');
  await modal.getByLabel(/^Last name/).fill('Doe');
  await modal.getByLabel('Email', { exact: true }).fill(tmEmail);
  await modal.getByRole('button', { name: 'Add manager', exact: true }).click();

  await expectToast(page, 'Tenant Manager added.');

  const row = page.getByRole('row', { name: new RegExp(tmEmail) });
  await expect(row).toBeVisible();
  await expect(row.getByText('Invited', { exact: true })).toBeVisible();

  const messages = await waitForMessages(tmEmail, MAIL_SUBJECTS.appInvitation, 1);
  const message = await getMessage(messages[0].ID);
  const link = extractTokenLink(message);
  expect(link.startsWith(`${CONSOLE_URL}/${ctx.app.slug}/accept-invitation#token=`)).toBe(true);
});

test('TM-02 accepts a tenant manager invitation and signs in to the tenant console', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tmEmail = uniqueEmail('tm');

  await expectOk(
    await api.post(
      `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
      ctx.owner.tokens.accessToken,
      { email: tmEmail, firstName: 'Tenant', lastName: uid() },
    ),
  );

  const messages = await waitForMessages(tmEmail, MAIL_SUBJECTS.appInvitation, 1);
  const message = await getMessage(messages[0].ID);
  const inviteLink = extractTokenLink(message);

  await page.goto(inviteLink);
  await page.getByLabel('First name', { exact: true }).fill('Alice');
  await page.getByLabel('Last name', { exact: true }).fill('Smith');
  await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByLabel('Confirm password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByRole('button', { name: 'Activate account', exact: true }).click();

  await expect(statusWithTitle(page, 'Account activated')).toBeVisible();

  await signInTenantConsole(page, ctx.app.slug, tmEmail, DEFAULT_PASSWORD);
  await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/tenant/overview`));
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible();
  await expect(
    page.getByRole('complementary', { name: 'Sidebar' }).getByText(tenant.name, { exact: true }),
  ).toBeVisible();

  const appLoginRes = await api.appLogin(ctx.app.slug, {
    clientId: consoleClientId(ctx.app.slug),
    email: tmEmail,
    password: DEFAULT_PASSWORD,
  });
  await expectOk(appLoginRes);
  const tokens = (await appLoginRes.json()) as { accessToken: string };

  const meRes = await api.get('/api/v1/me', tokens.accessToken);
  const me = (await meRes.json()) as {
    isTenantManager: boolean;
    tenantId: string;
  };
  expect(me.isTenantManager).toBe(true);
  expect(me.tenantId).toBe(tenant.id);
});

test('TM-03 grants tenant manager access to an existing end user', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
  );

  await page.getByRole('button', { name: 'Add tenant manager', exact: true }).click();
  const modal = dialog(page, 'Add tenant manager');
  await modal.getByLabel('Email', { exact: true }).fill(endUser.email);
  await modal.getByRole('button', { name: 'Add manager', exact: true }).click();

  await expectToast(page, 'Tenant Manager added.');

  await waitForMessages(endUser.email, MAIL_SUBJECTS.appTenantManagerGranted, 1);
  await expectNoMessages(endUser.email, MAIL_SUBJECTS.appInvitation);

  await signInTenantConsole(page, ctx.app.slug, endUser.email, endUser.password);
  await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/tenant/overview`));
});

test('TM-04 rejects a tenant manager from another tenant', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const t1 = await createTenant(api, ctx);
  const t2 = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const endUser2 = await registerEndUser(api, ctx, t2, client);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants/${t1.id}/tenant-managers`,
  );

  await page.getByRole('button', { name: 'Add tenant manager', exact: true }).click();
  const modal = dialog(page, 'Add tenant manager');
  await modal.getByLabel('Email', { exact: true }).fill(endUser2.email);
  await modal.getByRole('button', { name: 'Add manager', exact: true }).click();

  const alert = alertWithTitle(page, "Couldn't add tenant manager");
  await expect(alert).toBeVisible();
  await expect(
    alert.getByText('This email address belongs to a user in another tenant.'),
  ).toBeVisible();

  const apiRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${t1.id}/tenant-managers`,
    ctx.owner.tokens.accessToken,
    { email: endUser2.email, firstName: 'User', lastName: uid() },
  );
  await expectProblem(apiRes, 409, 'email_in_other_tenant');
});

test('TM-05 rejects assigning the same tenant manager twice', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
  );

  await page.getByRole('button', { name: 'Add tenant manager', exact: true }).click();
  const modal = dialog(page, 'Add tenant manager');
  await modal.getByLabel('Email', { exact: true }).fill(tm.email);
  await modal.getByRole('button', { name: 'Add manager', exact: true }).click();

  const alert = alertWithTitle(page, "Couldn't add tenant manager");
  await expect(alert).toBeVisible();
  await expect(
    alert.getByText('The request conflicts with the current state of the resource.'),
  ).toBeVisible();

  const apiRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
    ctx.owner.tokens.accessToken,
    { email: tm.email, firstName: 'User', lastName: uid() },
  );
  await expectProblem(apiRes, 409, 'conflict');
});

test('TM-06 revokes tenant manager access', async ({ page, api, browser }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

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
      `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
    );

    const tmRow = page.getByRole('row', { name: new RegExp(tm.email) });
    const actionsButton = tmRow.getByRole('button', { name: /^Actions for / });
    await actionsButton.click();
    await page.getByRole('menuitem', { name: 'Revoke access', exact: true }).click();

    await confirmInDialog(page, 'Revoke tenant manager access', 'Revoke access');
    await expectToast(page, 'Tenant Manager role revoked.');
    await expect(page.getByRole('row', { name: new RegExp(tm.email) })).toHaveCount(0);

    await tmPage.reload();
    await expect(tmPage).toHaveURL(new RegExp(`/${ctx.app.slug}/login\\?error=forbidden`));
    const loginAlert = alertWithTitle(tmPage, "Couldn't sign you in");
    await expect(loginAlert).toBeVisible();
    await expect(
      loginAlert.getByText('Access forbidden: Tenant Manager privileges required.'),
    ).toBeVisible();

    const getUserRes = await api.get(
      `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users/${tm.userId}`,
      ctx.owner.tokens.accessToken,
    );
    const user = (await getUserRes.json()) as {
      status: string;
      roles: Array<{ name: string }>;
    };
    expect(user.status).toBe('ACTIVE');
    expect(user.roles.some((r) => r.name === 'TENANT_MANAGER')).toBe(false);

    await waitForAuditEvent(
      api,
      ctx.owner.tokens.accessToken,
      ctx.app.id,
      'TENANT_MANAGER_REVOKED',
    );
  } finally {
    await tmContext.close();
  }
});
