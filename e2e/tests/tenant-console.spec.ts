import { test, expect } from '../support/fixtures';
import {
  createOwnerWithApp,
  createTenant,
  createTenantManager,
  createPublicClient,
  createConfidentialClient,
  registerEndUser,
  createRoleTemplate,
  createRole,
  inviteEndUser,
  acceptAppInvitation,
  createPermission,
  listRoles,
  waitForAuditEvent,
} from '../support/scenario';
import {
  openWithAppSession,
  openWithPlatformSession,
  signInTenantConsole,
  chooseRowAction,
  confirmInDialog,
  expectToast,
  alertWithTitle,
  statusWithTitle,
  readStoredRefreshToken,
  signOut,
  dialog,
} from '../support/browser';
import { uniqueEmail, uniqueSlug } from '../support/ids';
import { expectProblem, expectOk, consoleClientId } from '../support/api';
import {
  MAIL_SUBJECTS,
  waitForMessages,
  getMessage,
  extractTokenLink,
  extractToken,
} from '../support/mailpit';
import {
  APP_REFRESH_KEY_PREFIX,
  DEFAULT_PASSWORD,
  PUBLIC_CLIENT_ORIGIN,
} from '../support/env';

test('TMC-01 shows clear errors on tenant console sign-in', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  await signInTenantConsole(page, uniqueSlug('missing'), tm.email, tm.password);
  const notFoundAlert = alertWithTitle(page, "Couldn't sign you in");
  await expect(notFoundAlert).toBeVisible();
  await expect(notFoundAlert.getByText('The requested resource was not found.')).toBeVisible();

  await signInTenantConsole(page, ctx.app.slug, tm.email, 'WrongPassword123');
  const badPwAlert = alertWithTitle(page, "Couldn't sign you in");
  await expect(badPwAlert).toBeVisible();
  await expect(badPwAlert.getByText('The email or password is incorrect.')).toBeVisible();

  await signInTenantConsole(page, ctx.app.slug, uniqueEmail('nobody'), tm.password);
  const badEmailAlert = alertWithTitle(page, "Couldn't sign you in");
  await expect(badEmailAlert).toBeVisible();
  await expect(badEmailAlert.getByText('The email or password is incorrect.')).toBeVisible();
});

test('TMC-02 keeps an end user out of the tenant console', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  await signInTenantConsole(page, ctx.app.slug, endUser.email, endUser.password);

  await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/login`));
  const alert = alertWithTitle(page, "Couldn't sign you in");
  await expect(alert).toBeVisible();
  await expect(
    alert.getByText('You do not have permission to access this management console.'),
  ).toBeVisible();

  const token = await readStoredRefreshToken(page, APP_REFRESH_KEY_PREFIX + ctx.app.slug);
  expect(token).toBeNull();
});

test('TMC-03 invites a user with a role', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  await createRoleTemplate(api, ctx, 'EDITOR', []);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const userEmail = uniqueEmail('user');

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  await page.getByRole('button', { name: 'Invite user', exact: true }).click();
  const inviteModal = dialog(page, 'Invite user');
  await inviteModal.getByLabel('First name', { exact: true }).fill('Bob');
  await inviteModal.getByLabel('Last name', { exact: true }).fill('User');
  await inviteModal.getByLabel('Email', { exact: true }).fill(userEmail);
  await inviteModal.getByRole('checkbox', { name: /^EDITOR/ }).check();
  await inviteModal.getByRole('button', { name: 'Send invitation', exact: true }).click();

  await expectToast(page, 'User invitation sent successfully.');

  const row = page.getByRole('row', { name: new RegExp(userEmail) });
  await expect(row).toBeVisible();
  await expect(row.getByText('Invited', { exact: true })).toBeVisible();

  const messages = await waitForMessages(userEmail, MAIL_SUBJECTS.appInvitation, 1);
  const message = await getMessage(messages[0].ID);
  const link = extractTokenLink(message);

  await page.goto(link);
  await page.getByLabel('First name', { exact: true }).fill('Bob');
  await page.getByLabel('Last name', { exact: true }).fill('User');
  await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByLabel('Confirm password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByRole('button', { name: 'Activate account', exact: true }).click();

  await expect(statusWithTitle(page, 'Account activated')).toBeVisible();

  await page.goto(`/${ctx.app.slug}/tenant/users`);
  const activeRow = page.getByRole('row', { name: new RegExp(userEmail) });
  await expect(activeRow).toBeVisible();
  await expect(activeRow.getByText('Active', { exact: true })).toBeVisible();

  const usersRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users`,
    ctx.owner.tokens.accessToken,
  );
  const usersBody = (await usersRes.json()) as {
    content: Array<{ id: string; email: string; roles: Array<{ name: string }> }>;
  };
  const invitedUser = usersBody.content.find((u) => u.email === userEmail);
  expect(invitedUser).toBeTruthy();
  expect(invitedUser!.roles.map((r) => r.name)).toEqual(['EDITOR']);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'USER_INVITED');
  await waitForAuditEvent(
    api,
    ctx.owner.tokens.accessToken,
    ctx.app.id,
    'USER_INVITATION_ACCEPTED',
  );
});

test('TMC-04 resends an invitation and invalidates the old link', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const user = await inviteEndUser(api, tm.tokens.accessToken, ctx.app.id, tenant.id);

  const initialMessages = await waitForMessages(user.email, MAIL_SUBJECTS.appInvitation, 1);
  const initialMsg = await getMessage(initialMessages[0].ID);
  const firstToken = extractToken(extractTokenLink(initialMsg));

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  const row = page.getByRole('row', { name: new RegExp(user.email) });
  await row.getByRole('button', { name: /^Manage / }).click();

  const manageModal = dialog(page, 'Manage user');
  await manageModal.getByRole('button', { name: 'Resend invitation', exact: true }).click();
  await expectToast(page, 'Invitation resent successfully.');

  const messages = await waitForMessages(user.email, MAIL_SUBJECTS.appInvitation, 2);
  const secondMsgItem = messages.find((m) => m.ID !== initialMessages[0].ID);
  expect(secondMsgItem).toBeTruthy();
  const secondLink = extractTokenLink(await getMessage(secondMsgItem!.ID));

  const acceptOldRes = await api.appAcceptInvitation(ctx.app.slug, {
    token: firstToken,
    password: DEFAULT_PASSWORD,
    firstName: 'Old',
    lastName: 'Token',
  });
  await expectProblem(acceptOldRes, 400, 'invalid_token');

  await page.goto(secondLink);
  await page.getByLabel('First name', { exact: true }).fill('Fresh');
  await page.getByLabel('Last name', { exact: true }).fill('User');
  await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByLabel('Confirm password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByRole('button', { name: 'Activate account', exact: true }).click();

  await expect(statusWithTitle(page, 'Account activated')).toBeVisible();
});

test('TMC-05 does not let a tenant manager grant the tenant manager role on invite', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const roles = await listRoles(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id);
  const tmRole = roles.find((r) => r.name === 'TENANT_MANAGER');
  expect(tmRole).toBeTruthy();

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  await page.getByRole('button', { name: 'Invite user', exact: true }).click();
  const modal = dialog(page, 'Invite user');
  await expect(modal.getByRole('checkbox', { name: /^TENANT_MANAGER/ })).toHaveCount(0);

  const apiRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users`,
    tm.tokens.accessToken,
    {
      email: uniqueEmail('restricted'),
      firstName: 'Restricted',
      lastName: 'User',
      roleIds: [tmRole!.id],
    },
  );
  await expectProblem(apiRes, 403, 'tenant_manager_role_restricted');
});

test('TMC-06 assigns and revokes roles', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  await createRoleTemplate(api, ctx, 'EDITOR', []);
  const tenant = await createTenant(api, ctx);
  const tmA = await createTenantManager(api, ctx, tenant);
  const tmB = await createTenantManager(api, ctx, tenant);
  const user = await inviteEndUser(api, tmA.tokens.accessToken, ctx.app.id, tenant.id);
  await acceptAppInvitation(api, ctx.app.slug, user.email);

  const roles = await listRoles(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id);
  const tmRole = roles.find((r) => r.name === 'TENANT_MANAGER');
  expect(tmRole).toBeTruthy();

  await openWithAppSession(
    page,
    ctx.app.slug,
    tmA.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  const row = page.getByRole('row', { name: new RegExp(user.email) });
  await row.getByRole('button', { name: /^Manage / }).click();

  const manageModal = dialog(page, 'Manage user');
  const editorCheckbox = manageModal.getByRole('checkbox', { name: /^EDITOR/ });
  await editorCheckbox.check();

  await expect
    .poll(async () => {
      const res = await api.get(
        `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users/${user.userId}`,
        ctx.owner.tokens.accessToken,
      );
      const body = (await res.json()) as { roles: Array<{ name: string }> };
      return body.roles.map((r) => r.name);
    })
    .toContain('EDITOR');

  await editorCheckbox.uncheck();

  await expect
    .poll(async () => {
      const res = await api.get(
        `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users/${user.userId}`,
        ctx.owner.tokens.accessToken,
      );
      const body = (await res.json()) as { roles: Array<{ name: string }> };
      return body.roles.map((r) => r.name);
    })
    .not.toContain('EDITOR');

  const revokeTmRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users/${tmB.userId}/roles/${tmRole!.id}`,
    tmA.tokens.accessToken,
  );
  await expectProblem(revokeTmRes, 403, 'tenant_manager_role_restricted');

  const assignTmRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users/${user.userId}/roles/${tmRole!.id}`,
    tmA.tokens.accessToken,
  );
  await expectProblem(assignTmRes, 403, 'tenant_manager_role_restricted');

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'ROLE_ASSIGNED');
  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'ROLE_REVOKED');
});

test('TMC-07 does not let a tenant manager disable or delete another tenant manager', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tmA = await createTenantManager(api, ctx, tenant);
  const tmB = await createTenantManager(api, ctx, tenant);

  await openWithAppSession(
    page,
    ctx.app.slug,
    tmA.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  const row = page.getByRole('row', { name: new RegExp(tmB.email) });
  await row.getByRole('button', { name: /^Manage / }).click();

  const manageModal = dialog(page, 'Manage user');
  await expect(manageModal.getByText('Managed by the application owner')).toBeVisible();
  await expect(manageModal.getByRole('button', { name: 'Disable user' })).toHaveCount(0);
  await expect(manageModal.getByRole('button', { name: 'Delete user' })).toHaveCount(0);

  const disableRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users/${tmB.userId}/disable`,
    tmA.tokens.accessToken,
  );
  expect(disableRes.status()).toBe(403);
  const disableBody = (await disableRes.json()) as { detail: string };
  expect(disableBody.detail).toContain('Only App Manager');

  const deleteRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/users/${tmB.userId}`,
    tmA.tokens.accessToken,
  );
  expect(deleteRes.status()).toBe(403);
  const deleteBody = (await deleteRes.json()) as { detail: string };
  expect(deleteBody.detail).toContain('Only App Manager');
});

test('TMC-08 disables and enables an end user', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  const row = page.getByRole('row', { name: new RegExp(endUser.email) });
  await row.getByRole('button', { name: /^Manage / }).click();

  const manageModal = dialog(page, 'Manage user');
  await manageModal.getByRole('button', { name: 'Disable user', exact: true }).click();
  await expectToast(page, 'User disabled successfully.');

  const refreshRes = await api.appRefresh(
    ctx.app.slug,
    client.clientId,
    endUser.tokens.refreshToken,
  );
  await expectProblem(refreshRes, 401, 'invalid_grant');

  const loginRes = await api.appLogin(ctx.app.slug, {
    clientId: client.clientId,
    email: endUser.email,
    password: endUser.password,
  });
  await expectProblem(loginRes, 403, 'account_disabled');

  await manageModal.getByRole('button', { name: 'Enable user', exact: true }).click();
  await expectToast(page, 'User enabled successfully.');

  const loginAfterRes = await api.appLogin(ctx.app.slug, {
    clientId: client.clientId,
    email: endUser.email,
    password: endUser.password,
  });
  await expectOk(loginAfterRes);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'USER_DISABLED');
  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'USER_ENABLED');
});

test('TMC-09 deletes an end user and allows re-inviting the email', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  const row = page.getByRole('row', { name: new RegExp(endUser.email) });
  await row.getByRole('button', { name: /^Manage / }).click();

  const manageModal = dialog(page, 'Manage user');
  await manageModal.getByRole('button', { name: 'Delete user', exact: true }).click();
  await confirmInDialog(page, 'Delete user', 'Delete user', endUser.email);
  await expectToast(page, 'User deleted successfully.');

  await expect(page.getByRole('row', { name: new RegExp(endUser.email) })).toHaveCount(0);

  const refreshRes = await api.appRefresh(
    ctx.app.slug,
    client.clientId,
    endUser.tokens.refreshToken,
  );
  await expectProblem(refreshRes, 401, 'invalid_grant');

  await page.getByRole('button', { name: 'Invite user', exact: true }).click();
  const inviteModal = dialog(page, 'Invite user');
  await inviteModal.getByLabel('First name', { exact: true }).fill('Reinvited');
  await inviteModal.getByLabel('Last name', { exact: true }).fill('User');
  await inviteModal.getByLabel('Email', { exact: true }).fill(endUser.email);
  await inviteModal.getByRole('button', { name: 'Send invitation', exact: true }).click();

  const reinvitedRow = page.getByRole('row', { name: new RegExp(endUser.email) });
  await expect(reinvitedRow).toBeVisible();
  await expect(reinvitedRow.getByText('Invited', { exact: true })).toBeVisible();
});

test('TMC-10 manages roles and protects the built-in role', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const roles = await listRoles(api, ctx.owner.tokens.accessToken, ctx.app.id, tenant.id);
  const tmRole = roles.find((r) => r.name === 'TENANT_MANAGER');
  expect(tmRole).toBeTruthy();

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/roles`,
  );

  await page.getByRole('button', { name: 'Create role', exact: true }).click();
  const createModal = dialog(page, 'Create role');
  await createModal.getByLabel('Role name', { exact: true }).fill('SUPPORT');
  await createModal.getByRole('button', { name: 'Create role', exact: true }).click();

  const supportRow = page.getByRole('row', { name: /SUPPORT/ });
  await expect(supportRow).toBeVisible();

  await chooseRowAction(page, 'Actions for SUPPORT', 'Edit');
  const editModal = dialog(page, 'Edit role');
  await editModal.getByLabel('Role name', { exact: true }).fill('SUPPORT_TEAM');
  await editModal.getByLabel('Description', { exact: true }).fill('Support staff');
  await editModal.getByRole('button', { name: 'Save changes', exact: true }).click();

  const teamRow = page.getByRole('row', { name: /SUPPORT_TEAM/ });
  await expect(teamRow).toBeVisible();
  await expect(teamRow.getByText('Support staff')).toBeVisible();

  await chooseRowAction(page, 'Actions for SUPPORT_TEAM', 'Delete');
  await confirmInDialog(page, 'Delete role', 'Delete role');
  await expect(page.getByRole('row', { name: /SUPPORT_TEAM/ })).toHaveCount(0);

  await page.getByRole('button', { name: 'Create role', exact: true }).click();
  const dupModal = dialog(page, 'Create role');
  await dupModal.getByLabel('Role name', { exact: true }).fill('TENANT_MANAGER');
  await dupModal.getByRole('button', { name: 'Create role', exact: true }).click();

  const alert = alertWithTitle(page, "Couldn't create role");
  await expect(alert).toBeVisible();
  await expect(alert.getByText(/reserved/i)).toBeVisible();
  await dupModal.getByRole('button', { name: 'Cancel', exact: true }).click();

  const apiCreateRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/roles`,
    tm.tokens.accessToken,
    { name: 'TENANT_MANAGER' },
  );
  await expectProblem(apiCreateRes, 400, 'reserved_role_name');

  const patchBuiltInRes = await api.patch(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/roles/${tmRole!.id}`,
    tm.tokens.accessToken,
    { name: 'RENAMED' },
  );
  await expectProblem(patchBuiltInRes, 409, 'built_in_role');

  const deleteBuiltInRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/roles/${tmRole!.id}`,
    tm.tokens.accessToken,
  );
  await expectProblem(deleteBuiltInRes, 409, 'built_in_role');

  await page.getByRole('button', { name: 'Actions for TENANT_MANAGER', exact: true }).click();
  await expect(page.getByRole('menuitem', { name: 'Delete' })).toHaveCount(0);
});

test('TMC-11 grants and revokes role permissions', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const client = await createConfidentialClient(api, ctx);
  await createPermission(api, ctx, 'invoice:read', 'Invoices');

  await api.syncPermissions(ctx.app.slug, { clientId: client.clientId, secret: client.secret }, [
    { name: 'code:old', group: 'Legacy' },
  ]);
  await api.syncPermissions(ctx.app.slug, { clientId: client.clientId, secret: client.secret }, []);

  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);
  const billingRole = await createRole(
    api,
    tm.tokens.accessToken,
    ctx.app.id,
    tenant.id,
    'BILLING',
  );

  const catalogRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/permissions`,
    ctx.owner.tokens.accessToken,
  );
  const catalogBody = (await catalogRes.json()) as {
    content: Array<{ id: string; name: string }>;
  };
  const codeOldPerm = catalogBody.content.find((p) => p.name === 'code:old');
  expect(codeOldPerm).toBeTruthy();

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/roles`,
  );

  await chooseRowAction(page, 'Actions for BILLING', 'Edit permissions');
  const permModal = dialog(page, 'Edit permissions');

  const invoiceCheckbox = permModal
    .locator('div')
    .filter({ hasText: /^invoice:read/ })
    .locator('input[type="checkbox"]');
  await invoiceCheckbox.check();

  await expect
    .poll(async () => {
      const res = await api.get(
        `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/roles/${billingRole.id}`,
        ctx.owner.tokens.accessToken,
      );
      const body = (await res.json()) as { permissions: Array<{ name: string }> };
      return body.permissions.map((p) => p.name);
    })
    .toContain('invoice:read');

  await invoiceCheckbox.uncheck();
  await permModal.getByRole('button', { name: 'Done', exact: true }).click();

  await expect
    .poll(async () => {
      const res = await api.get(
        `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/roles/${billingRole.id}`,
        ctx.owner.tokens.accessToken,
      );
      const body = (await res.json()) as { permissions: Array<{ name: string }> };
      return body.permissions.map((p) => p.name);
    })
    .not.toContain('invoice:read');

  await chooseRowAction(page, 'Actions for BILLING', 'Edit permissions');
  const permModal2 = dialog(page, 'Edit permissions');
  await expect(permModal2.getByText('code:old')).toHaveCount(0);
  await permModal2.getByRole('button', { name: 'Done', exact: true }).click();

  await expect(page.getByRole('button', { name: 'Create permission' })).toHaveCount(0);

  const assignDepRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/roles/${billingRole.id}/permissions/${codeOldPerm!.id}`,
    tm.tokens.accessToken,
  );
  await expectProblem(assignDepRes, 400, 'invalid_permission');

  const createPermRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/permissions`,
    tm.tokens.accessToken,
    { name: 'tm:perm', groupName: 'E2E' },
  );
  expect(createPermRes.status()).toBe(403);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'PERMISSION_GRANTED');
  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'PERMISSION_REVOKED');
});

test('TMC-12 lets a tenant manager change tenant settings', async ({ page, api, browser }) => {
  const ctx = await createOwnerWithApp(api);
  await createRoleTemplate(api, ctx, 'EDITOR', []);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/settings`,
  );

  const selfRegCheckbox = page.getByRole('checkbox', { name: 'Allow self-registration' });
  await selfRegCheckbox.uncheck();

  const defaultRoleSelect = page.getByLabel('Default role for new users', { exact: true });
  await defaultRoleSelect.selectOption({ label: 'EDITOR' });

  await page.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expectToast(page, 'Tenant settings updated successfully.');

  const tenantRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}`,
    ctx.owner.tokens.accessToken,
  );
  const tenantBody = (await tenantRes.json()) as {
    selfRegistrationEnabled: boolean;
    defaultRoleName: string;
  };
  expect(tenantBody.selfRegistrationEnabled).toBe(false);
  expect(tenantBody.defaultRoleName).toBe('EDITOR');

  const ownerContext = await browser.newContext();
  const ownerPage = await ownerContext.newPage();
  try {
    await openWithPlatformSession(
      ownerPage,
      ctx.owner.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/tenants/${tenant.id}/settings`,
    );

    await expect(ownerPage.getByLabel('Tenant name', { exact: true })).toHaveValue(tenant.name);
    await expect(
      ownerPage.getByRole('checkbox', { name: 'Allow self-registration' }),
    ).not.toBeChecked();
    await expect(ownerPage.getByLabel('Default role for new users', { exact: true })).toHaveText(
      /EDITOR/,
    );
  } finally {
    await ownerContext.close();
  }
});

test('TMC-13 rejects inviting an email from another tenant', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const t1 = await createTenant(api, ctx);
  const t2 = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const endUser2 = await registerEndUser(api, ctx, t2, client);
  const tm1 = await createTenantManager(api, ctx, t1);

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm1.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  await page.getByRole('button', { name: 'Invite user', exact: true }).click();
  const modal = dialog(page, 'Invite user');
  await modal.getByLabel('First name', { exact: true }).fill('Other');
  await modal.getByLabel('Last name', { exact: true }).fill('Tenant');
  await modal.getByLabel('Email', { exact: true }).fill(endUser2.email);
  await modal.getByRole('button', { name: 'Send invitation', exact: true }).click();

  const alert = alertWithTitle(page, "Couldn't send the invitation");
  await expect(alert).toBeVisible();
  await expect(
    alert.getByText('This email address is already registered in the application.'),
  ).toBeVisible();

  const apiRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/tenants/${t1.id}/users`,
    tm1.tokens.accessToken,
    { email: endUser2.email, firstName: 'Other', lastName: 'Tenant' },
  );
  await expectProblem(apiRes, 409, 'email_already_registered');
});

test('TMC-14 signs out of the tenant console', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const tm = await createTenantManager(api, ctx, tenant);

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/overview`,
  );
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible();

  await signOut(page);
  await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/login`));

  await page.goBack();
  await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/login`));
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();

  const token = await readStoredRefreshToken(page, APP_REFRESH_KEY_PREFIX + ctx.app.slug);
  expect(token).toBeNull();
});

test('TMC-15 shows Locked badge and unlocks a locked user from the tenant console', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const tenant = await createTenant(api, ctx);
  const client = await createPublicClient(api, ctx);
  const endUser = await registerEndUser(api, ctx, tenant, client);
  const tm = await createTenantManager(api, ctx, tenant);

  for (let i = 0; i < 10; i++) {
    const failed = await api.appLogin(
      ctx.app.slug,
      { clientId: client.clientId, email: endUser.email, password: `WrongPass${i}!` },
      PUBLIC_CLIENT_ORIGIN,
    );
    await expectProblem(failed, 401, 'invalid_credentials');
  }

  await openWithAppSession(
    page,
    ctx.app.slug,
    tm.tokens.refreshToken,
    `/${ctx.app.slug}/tenant/users`,
  );

  const row = page.getByRole('row', { name: new RegExp(endUser.email) });
  await expect(row.getByText('Locked', { exact: true })).toBeVisible();

  await row.getByRole('button', { name: /^Manage / }).click();
  const modal = dialog(page, 'Manage user');
  await expect(modal.getByText('Locked', { exact: true })).toBeVisible();
  await modal.getByRole('button', { name: 'Unlock account', exact: true }).click();
  await expectToast(page, 'Account unlocked.');

  await expect(modal.getByText('Locked', { exact: true })).toHaveCount(0);

  const loginAfterUnlock = await api.appLogin(
    ctx.app.slug,
    { clientId: client.clientId, email: endUser.email, password: endUser.password },
    PUBLIC_CLIENT_ORIGIN,
  );
  await expectOk(loginAfterUnlock);
});
