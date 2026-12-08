import { test, expect } from '../support/fixtures';
import { createOwnerWithApp } from '../support/scenario';
import {
  chooseRowAction,
  confirmInDialog,
  expectToast,
  openWithPlatformSession,
} from '../support/browser';

test('IDP-01 manages a Custom OIDC identity provider through create, edit, enable, disable, and delete', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/clients`,
  );

  await page.getByRole('link', { name: 'Identity providers', exact: true }).click();
  await expect(page).toHaveURL(new RegExp(`/admin/apps/${ctx.app.id}/identity-providers`));

  await page.getByRole('button', { name: 'Add provider', exact: true }).click();
  const addDialog = page.getByRole('dialog', { name: 'Add identity provider', exact: true });
  await expect(addDialog).toBeVisible();

  await addDialog.getByRole('button', { name: 'Custom OIDC', exact: true }).click();
  await expect(addDialog.getByLabel('Email verified claim', { exact: true })).toHaveValue(
    'email_verified',
  );

  await addDialog.getByLabel('Display name', { exact: true }).fill('Corp OIDC');
  await addDialog.getByLabel('Alias', { exact: true }).fill('corp-oidc');
  await addDialog.getByLabel('Issuer URL', { exact: true }).fill('https://idp.corp.example.com');
  await addDialog
    .getByLabel('Authorization endpoint', { exact: true })
    .fill('https://idp.corp.example.com/authorize');
  await addDialog
    .getByLabel('Token endpoint', { exact: true })
    .fill('https://idp.corp.example.com/token');
  await addDialog
    .getByLabel('JWKS URL', { exact: true })
    .fill('https://idp.corp.example.com/.well-known/jwks.json');
  await addDialog.getByLabel('Client ID', { exact: true }).fill('corp-client-id');
  await addDialog.getByLabel('Client secret', { exact: true }).fill('corp-e2e-secret-value');

  // Create disabled first
  const enabledSwitch = addDialog.getByRole('switch', { name: 'Enabled', exact: true });
  await enabledSwitch.uncheck();

  await addDialog.getByRole('button', { name: 'Add provider', exact: true }).click();
  await expectToast(page, 'Identity provider added.');

  const row = page.getByRole('row', { name: /Corp OIDC/ });
  await expect(row).toBeVisible();
  await expect(row.getByText('corp-oidc', { exact: true })).toBeVisible();
  await expect(row.getByText('Custom OIDC', { exact: true })).toBeVisible();
  await expect(row.getByText('Disabled', { exact: true })).toBeVisible();
  await expect(row.getByText('0', { exact: true })).toBeVisible();

  // Edit display name without replacing stored secret
  await chooseRowAction(page, 'Actions for Corp OIDC', 'Edit');
  const editDialog = page.getByRole('dialog', { name: 'Edit identity provider', exact: true });
  await expect(editDialog).toBeVisible();
  await expect(editDialog.getByText('Secret is set', { exact: true })).toBeVisible();
  await expect(page.locator('body')).not.toContainText('corp-e2e-secret-value');

  await editDialog.getByLabel('Display name', { exact: true }).fill('Corp SSO');
  await editDialog.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expectToast(page, 'Identity provider updated.');

  const updatedRow = page.getByRole('row', { name: /Corp SSO/ });
  await expect(updatedRow).toBeVisible();

  // Enable provider
  await chooseRowAction(page, 'Actions for Corp SSO', 'Enable');
  await confirmInDialog(page, 'Enable identity provider', 'Confirm');
  await expectToast(page, 'Identity provider enabled.');
  await expect(updatedRow.getByText('Enabled', { exact: true })).toBeVisible();

  // Disable provider
  await chooseRowAction(page, 'Actions for Corp SSO', 'Disable');
  await confirmInDialog(page, 'Disable identity provider', 'Confirm');
  await expectToast(page, 'Identity provider disabled.');
  await expect(updatedRow.getByText('Disabled', { exact: true })).toBeVisible();

  // Delete provider
  await chooseRowAction(page, 'Actions for Corp SSO', 'Delete');
  await confirmInDialog(page, 'Delete identity provider', 'Confirm');
  await expectToast(page, 'Identity provider deleted.');
  await expect(page.getByRole('row', { name: /Corp SSO/ })).toHaveCount(0);
});
