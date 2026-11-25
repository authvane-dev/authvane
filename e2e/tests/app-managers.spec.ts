import { DEFAULT_PASSWORD } from '../support/env';
import { test, expect } from '../support/fixtures';
import { waitForAuditEventInDb } from '../support/db';
import {
  MAIL_SUBJECTS,
  expectNoMessages,
  extractLinks,
  extractToken,
  extractTokenLink,
  waitForLatestMessage,
} from '../support/mailpit';
import {
  createActiveManager,
  createOwnerWithApp,
  findManager,
  inviteManager,
  loginPlatform,
  waitForAuditEvent,
} from '../support/scenario';
import {
  alertWithTitle,
  chooseRowAction,
  confirmInDialog,
  expectToast,
  openWithPlatformSession,
  signInPlatform,
  statusWithTitle,
} from '../support/browser';
import { expectProblem } from '../support/api';
import { uid, uniqueEmail } from '../support/ids';

test('MGR-01 invites a new app manager', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const email = uniqueEmail('manager');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/managers`,
  );
  await page.getByRole('button', { name: 'Invite manager', exact: true }).click();

  const inviteDialog = page.getByRole('dialog', { name: 'Invite manager', exact: true });
  await inviteDialog.getByLabel('First name', { exact: true }).fill('Manager');
  await inviteDialog.getByLabel('Last name', { exact: true }).fill('Tester');
  await inviteDialog.getByLabel('Email', { exact: true }).fill(email);
  await inviteDialog.getByRole('button', { name: 'Send invitation', exact: true }).click();

  await expectToast(page, 'Invitation sent.');

  const row = page.getByRole('row', { name: new RegExp(email) });
  await expect(row.getByText('Invited', { exact: true })).toBeVisible();

  const msg = await waitForLatestMessage(email, MAIL_SUBJECTS.platformInvitation);
  const link = extractTokenLink(msg);
  expect(link.includes('/platform/accept-invitation#token=')).toBe(true);
});

test('MGR-02 accepts an app manager invitation', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const invite = await inviteManager(api, ctx);

  const msg = await waitForLatestMessage(invite.email, MAIL_SUBJECTS.platformInvitation);
  const link = extractTokenLink(msg);

  await page.goto(link);
  await page.getByLabel('First name', { exact: true }).fill(invite.firstName);
  await page.getByLabel('Last name', { exact: true }).fill(invite.lastName);
  await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByLabel('Confirm password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByRole('button', { name: 'Activate account', exact: true }).click();

  await expect(statusWithTitle(page, 'Account activated')).toBeVisible();

  await signInPlatform(page, invite.email, DEFAULT_PASSWORD);
  await expect(page).toHaveURL(/\/admin\/apps$/);

  const row = page.getByRole('row', { name: new RegExp(ctx.app.slug) });
  await expect(row.getByText('Manager', { exact: true })).toBeVisible();

  const manager = await findManager(api, ctx.owner.tokens.accessToken, ctx.app.id, invite.email);
  expect(manager.status).toBe('ACTIVE');

  await waitForAuditEventInDb('APP_MANAGER_INVITATION_ACCEPTED', manager.appManagerId);
});

test('MGR-03 adds an existing app manager to another application', async ({ page, api }) => {
  const ctxA = await createOwnerWithApp(api);
  const ctxB = await createOwnerWithApp(api);

  await openWithPlatformSession(
    page,
    ctxA.owner.tokens.refreshToken,
    `/admin/apps/${ctxA.app.id}/managers`,
  );
  await page.getByRole('button', { name: 'Invite manager', exact: true }).click();

  const inviteDialog = page.getByRole('dialog', { name: 'Invite manager', exact: true });
  await inviteDialog.getByLabel('First name', { exact: true }).fill('Manager');
  await inviteDialog.getByLabel('Last name', { exact: true }).fill('Existing');
  await inviteDialog.getByLabel('Email', { exact: true }).fill(ctxB.owner.email);
  await inviteDialog.getByRole('button', { name: 'Send invitation', exact: true }).click();

  const msg = await waitForLatestMessage(ctxB.owner.email, MAIL_SUBJECTS.platformAddedToApp);
  const links = extractLinks(msg);
  expect(links.some((l) => l.includes(`/admin/apps/${ctxA.app.id}`))).toBe(true);

  await expectNoMessages(ctxB.owner.email, MAIL_SUBJECTS.platformInvitation);

  const appsRes = await api.get('/api/v1/apps?size=100', ctxB.owner.tokens.accessToken);
  const appsBody = (await appsRes.json()) as { content: Array<{ id: string }> };
  expect(appsBody.content.some((a) => a.id === ctxA.app.id)).toBe(true);

  const loginRes = await loginPlatform(api, ctxB.owner.email, ctxB.owner.password);
  expect(loginRes.accessToken).toBeTruthy();
});

test('MGR-04 rejects inviting an existing member', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const member = await createActiveManager(api, ctx);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/managers`,
  );
  await page.getByRole('button', { name: 'Invite manager', exact: true }).click();

  const inviteDialog = page.getByRole('dialog', { name: 'Invite manager', exact: true });
  await inviteDialog.getByLabel('First name', { exact: true }).fill('Duplicate');
  await inviteDialog.getByLabel('Last name', { exact: true }).fill('Member');
  await inviteDialog.getByLabel('Email', { exact: true }).fill(member.email);
  await inviteDialog.getByRole('button', { name: 'Send invitation', exact: true }).click();

  const alert = alertWithTitle(page, "Couldn't send the invitation");
  await expect(alert).toBeVisible();
  await expect(alert).toContainText('This person is already a member of the application.');

  const apiRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/managers`,
    ctx.owner.tokens.accessToken,
    {
      email: member.email,
      firstName: 'Duplicate',
      lastName: 'Member',
    },
  );
  await expectProblem(apiRes, 409, 'already_member');
});

test('MGR-05 rejects an invitation link that was already used', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const invite = await inviteManager(api, ctx);

  const msg = await waitForLatestMessage(invite.email, MAIL_SUBJECTS.platformInvitation);
  const link = extractTokenLink(msg);
  const token = extractToken(link);

  await api.platformAcceptInvitation({
    token,
    password: DEFAULT_PASSWORD,
    firstName: invite.firstName,
    lastName: invite.lastName,
  });

  await page.goto(link);
  await page.getByLabel('First name', { exact: true }).fill(invite.firstName);
  await page.getByLabel('Last name', { exact: true }).fill(invite.lastName);
  await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByLabel('Confirm password', { exact: true }).fill(DEFAULT_PASSWORD);
  await page.getByRole('button', { name: 'Activate account', exact: true }).click();

  const alert = alertWithTitle(page, "Couldn't accept the invitation");
  await expect(alert).toBeVisible();
  await expect(alert).toContainText(
    'This link is invalid or has expired. Please request a new one.',
  );
});

test('MGR-06 does not let the primary owner remove themselves', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/managers`,
  );
  const ownerRow = page.getByRole('row', { name: new RegExp(ctx.owner.email) });
  await expect(ownerRow.getByRole('button', { name: /^Actions for/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Leave application', exact: true })).toHaveCount(0);

  const delRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/managers/${ctx.owner.managerId}`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(delRes, 409, 'owner_cannot_leave');
});

test('MGR-07 lets a regular manager leave but not remove others', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const managerA = await createActiveManager(api, ctx);
  const managerB = await createActiveManager(api, ctx);

  await openWithPlatformSession(
    page,
    managerA.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/managers`,
  );

  await expect(page.getByRole('button', { name: /^Actions for/ })).toHaveCount(0);

  const delRes = await api.delete(
    `/api/v1/apps/${ctx.app.id}/managers/${managerB.managerId}`,
    managerA.tokens.accessToken,
  );
  await expectProblem(delRes, 403, 'forbidden');

  await page.getByRole('button', { name: 'Leave application', exact: true }).click();
  await confirmInDialog(page, 'Leave application', 'Leave application');

  await expectToast(page, 'You left the application.');
  await expect(page).toHaveURL(/\/admin\/apps$/);

  const appsRes = await api.get('/api/v1/apps?size=100', managerA.tokens.accessToken);
  const appsBody = (await appsRes.json()) as { content: Array<{ id: string }> };
  expect(appsBody.content.some((a) => a.id === ctx.app.id)).toBe(false);

  const accessRes = await api.get(`/api/v1/apps/${ctx.app.id}`, managerA.tokens.accessToken);
  await expectProblem(accessRes, 403, 'forbidden');
});

test('MGR-08 removes a manager with immediate effect', async ({ page, api, browser }) => {
  const ctx = await createOwnerWithApp(api);
  const managerB = await createActiveManager(api, ctx);

  const contextB = await browser.newContext();
  const pageB = await contextB.newPage();

  try {
    await openWithPlatformSession(
      pageB,
      managerB.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/clients`,
    );
    await expect(pageB.getByRole('row', { name: /Authvane Console/ })).toBeVisible();

    await openWithPlatformSession(
      page,
      ctx.owner.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/managers`,
    );
    await chooseRowAction(
      page,
      `Actions for ${managerB.firstName} ${managerB.lastName}`,
      'Remove manager',
    );
    await confirmInDialog(page, 'Remove manager', 'Remove manager');

    await expectToast(page, 'Manager removed.');
    await expect(page.getByRole('row', { name: new RegExp(managerB.email) })).toHaveCount(0);

    const nav = pageB.getByLabel('Application sections', { exact: true });
    await nav.getByRole('link', { name: 'Tenants' }).click();

    await expectToast(pageB, 'You do not have permission to perform this action.');
    await expect(pageB.getByText("Couldn't load tenants")).toBeVisible();

    const accessRes = await api.get(`/api/v1/apps/${ctx.app.id}`, managerB.tokens.accessToken);
    await expectProblem(accessRes, 403, 'forbidden');

    await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'APP_MANAGER_REMOVED');
  } finally {
    await contextB.close();
  }
});

test('MGR-09 transfers primary ownership', async ({ page, api, browser }) => {
  const ctx = await createOwnerWithApp(api);
  const managerB = await createActiveManager(api, ctx);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/managers`,
  );
  await chooseRowAction(
    page,
    `Actions for ${managerB.firstName} ${managerB.lastName}`,
    'Transfer ownership',
  );
  await confirmInDialog(page, 'Transfer ownership', 'Transfer ownership', ctx.app.slug);

  await expectToast(page, 'Ownership transferred.');

  const rowB = page.getByRole('row', { name: new RegExp(managerB.email) });
  await expect(rowB.getByText('Primary owner', { exact: true })).toBeVisible();

  const rowOwner = page.getByRole('row', { name: new RegExp(ctx.owner.email) });
  await expect(rowOwner.getByText('Manager', { exact: true })).toBeVisible();
  await expect(rowOwner.getByRole('button', { name: /^Actions for/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Leave application', exact: true })).toBeVisible();

  const contextB = await browser.newContext();
  const pageB = await contextB.newPage();

  try {
    await openWithPlatformSession(
      pageB,
      managerB.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/managers`,
    );
    const rowOldOwner = pageB.getByRole('row', { name: new RegExp(ctx.owner.email) });
    await expect(rowOldOwner.getByRole('button', { name: /^Actions for/ })).toBeVisible();
    await expect(pageB.getByRole('button', { name: 'Leave application', exact: true })).toHaveCount(
      0,
    );

    const msg = await waitForLatestMessage(
      managerB.email,
      MAIL_SUBJECTS.platformOwnershipTransferred,
    );
    expect(msg.Subject).toContain(MAIL_SUBJECTS.platformOwnershipTransferred);

    await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'OWNERSHIP_TRANSFERRED');
  } finally {
    await contextB.close();
  }
});

test('MGR-10 does not transfer ownership to an invited manager', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const invite = await inviteManager(api, ctx);
  const manager = await findManager(api, ctx.owner.tokens.accessToken, ctx.app.id, invite.email);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/managers`,
  );
  await page
    .getByRole('button', {
      name: `Actions for ${invite.firstName} ${invite.lastName}`,
      exact: true,
    })
    .click();

  await expect(page.getByRole('menuitem', { name: 'Remove manager', exact: true })).toBeVisible();
  await expect(page.getByRole('menuitem', { name: 'Transfer ownership', exact: true })).toHaveCount(
    0,
  );

  const transferRes = await api.post(
    `/api/v1/apps/${ctx.app.id}/managers/${manager.appManagerId}/transfer-ownership`,
    ctx.owner.tokens.accessToken,
  );
  await expectProblem(transferRes, 409, 'invalid_ownership_target');
});
