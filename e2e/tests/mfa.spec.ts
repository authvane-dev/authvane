import { test, expect } from '../support/fixtures';
import {
  confirmInDialog,
  expectToast,
  openWithAppSession,
  openWithPlatformSession,
  pageHeading,
  signInPlatform,
  signInTenantConsole,
  signOut,
} from '../support/browser';
import { API_URL, DEFAULT_PASSWORD } from '../support/env';
import {
  acceptAppInvitation,
  createOwnerWithApp,
  createPublicClient,
  createTenant,
  createTenantManager,
  registerEndUser,
} from '../support/scenario';
import { generateFreshTotp } from '../support/totp';
import { uid, uniqueEmail } from '../support/ids';

test.describe('Multi-factor authentication', () => {
  test('App Manager enables MFA, signs in with recovery code and TOTP, and disables MFA', async ({
    page,
    api,
  }) => {
    const { owner } = await createOwnerWithApp(api);

    await signInPlatform(page, owner.email, owner.password);
    await expect(pageHeading(page, 'Applications')).toBeVisible();

    // Open Account security from the account menu
    await page.getByRole('button', { name: 'Account menu', exact: true }).click();
    await page.getByRole('menuitem', { name: 'Account security', exact: true }).click();
    await expect(pageHeading(page, 'Account security')).toBeVisible();
    await expect(page.getByText('Two-step verification is off.')).toBeVisible();

    // Start setup
    await page.getByRole('button', { name: 'Turn on', exact: true }).click();
    const secretEl = page.getByTestId('mfa-setup-secret');
    await expect(secretEl).toBeVisible();
    await expect(page.getByAltText('Authenticator QR code')).toBeVisible();
    const secret = (await secretEl.textContent())!.trim();

    // Confirm setup with a fresh TOTP code
    const setupTotp = await generateFreshTotp(secret);
    await page.getByLabel('Verification code', { exact: true }).fill(setupTotp.code);
    await page.getByRole('button', { name: 'Verify and turn on', exact: true }).click();
    await expectToast(page, 'Two-step verification turned on');

    // Read recovery codes and continue
    const codesGrid = page.getByTestId('mfa-recovery-codes-grid');
    await expect(codesGrid).toBeVisible();
    const recoveryCodes = (await codesGrid.locator('> div').allTextContents()).map((c) => c.trim());
    expect(recoveryCodes).toHaveLength(10);

    await page.getByLabel('I saved these codes', { exact: true }).check();
    await page.getByRole('button', { name: 'Continue', exact: true }).click();
    await expect(page.getByText('Two-step verification is on.')).toBeVisible();
    await expect(page.getByText('Recovery codes: 10 left')).toBeVisible();

    // Sign out and sign in with a recovery code
    await signOut(page);
    await expect(page).toHaveURL(/\/platform\/login/);

    await signInPlatform(page, owner.email, owner.password);
    await page.getByRole('button', { name: 'Use a recovery code instead', exact: true }).click();
    await page.getByLabel('Recovery code', { exact: true }).fill(recoveryCodes[0]);
    await page.getByRole('button', { name: 'Verify', exact: true }).click();
    await expect(pageHeading(page, 'Applications')).toBeVisible();

    // Sign out and sign in with a fresh TOTP code (in a newer step than setup)
    await signOut(page);
    await expect(page).toHaveURL(/\/platform\/login/);

    await signInPlatform(page, owner.email, owner.password);
    const signInTotp = await generateFreshTotp(secret, { afterStep: setupTotp.step });
    await page.getByLabel('Verification code', { exact: true }).fill(signInTotp.code);
    await page.getByRole('button', { name: 'Verify', exact: true }).click();
    await expect(pageHeading(page, 'Applications')).toBeVisible();

    // Return to Account security and turn MFA off using a second recovery code
    await page.getByRole('button', { name: 'Account menu', exact: true }).click();
    await page.getByRole('menuitem', { name: 'Account security', exact: true }).click();
    await expect(page.getByText('Recovery codes: 9 left')).toBeVisible();

    await page.getByRole('button', { name: 'Turn off', exact: true }).click();
    await page.getByRole('button', { name: 'Use a recovery code instead', exact: true }).click();
    await page.getByLabel('Recovery code', { exact: true }).fill(recoveryCodes[1]);
    await page.getByRole('button', { name: 'Turn off', exact: true }).click();
    await expectToast(page, 'Two-step verification turned off');
    await expect(page.getByText('Two-step verification is off.')).toBeVisible();
  });

  test('App with policy REQUIRED sends a Tenant Manager through forced MFA setup', async ({
    page,
    api,
  }) => {
    const ctx = await createOwnerWithApp(api);
    const tenant = await createTenant(api, ctx);

    // Invite a Tenant Manager and accept the invitation (before MFA policy is REQUIRED)
    const tmEmail = uniqueEmail('tm-req');
    await api.post(
      `/api/v1/apps/${ctx.app.id}/tenants/${tenant.id}/tenant-managers`,
      ctx.owner.tokens.accessToken,
      { email: tmEmail, firstName: 'Forced', lastName: uid() },
    );
    await acceptAppInvitation(api, ctx.app.slug, tmEmail, DEFAULT_PASSWORD);

    // Set the app's MFA policy to REQUIRED via App Settings UI
    await openWithPlatformSession(
      page,
      ctx.owner.tokens.refreshToken,
      `/admin/apps/${ctx.app.id}/settings`,
    );
    await expect(page.getByRole('heading', { name: 'Multi-factor authentication' })).toBeVisible();
    await page.getByLabel('Required', { exact: false }).check();
    await page.getByRole('button', { name: 'Save policy', exact: true }).click();
    await confirmInDialog(page, 'Require two-step verification', 'Require');
    await expectToast(page, 'Multi-factor authentication policy saved.');

    // Sign in as the Tenant Manager on the tenant console -> forced setup
    await signInTenantConsole(page, ctx.app.slug, tmEmail, DEFAULT_PASSWORD);
    await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/mfa-setup`));
    await expect(pageHeading(page, 'Set up two-step verification')).toBeVisible();

    const secretEl = page.getByTestId('mfa-setup-secret');
    await expect(secretEl).toBeVisible();
    const secret = (await secretEl.textContent())!.trim();

    const totp = await generateFreshTotp(secret);
    await page.getByLabel('Verification code', { exact: true }).fill(totp.code);
    await page.getByRole('button', { name: 'Verify and continue', exact: true }).click();

    // Save recovery codes and continue into the tenant console
    await expect(page.getByTestId('mfa-recovery-codes-grid')).toBeVisible();
    await page.getByLabel('I saved these codes', { exact: true }).check();
    await page.getByRole('button', { name: 'Continue', exact: true }).click();

    await expect(page).toHaveURL(new RegExp(`/${ctx.app.slug}/tenant/overview`));
    await expect(pageHeading(page, 'Overview')).toBeVisible();
  });

  test('Tenant Manager resets a user MFA and the user signs in without a code', async ({
    page,
    api,
    request,
  }) => {
    const ctx = await createOwnerWithApp(api);
    const tenant = await createTenant(api, ctx);
    const client = await createPublicClient(api, ctx);
    const tm = await createTenantManager(api, ctx, tenant);
    const endUser = await registerEndUser(api, ctx, tenant, client);

    // Enable MFA for the end user via the self-service account MFA API
    const setupRes = await request.post(`${API_URL}/v1/${ctx.app.slug}/account/mfa/totp/setup`, {
      headers: { Authorization: `Bearer ${endUser.tokens.accessToken}` },
    });
    expect(setupRes.status()).toBe(200);
    const setupBody = (await setupRes.json()) as { secret: string };

    const totp = await generateFreshTotp(setupBody.secret);
    const confirmRes = await request.post(
      `${API_URL}/v1/${ctx.app.slug}/account/mfa/totp/confirm`,
      {
        headers: { Authorization: `Bearer ${endUser.tokens.accessToken}` },
        data: { code: totp.code },
      },
    );
    expect(confirmRes.status()).toBe(200);

    // Verify login now requires MFA (401 with code=mfa_required and mfaToken)
    const mfaLoginRes = await api.appLogin(ctx.app.slug, {
      clientId: client.clientId,
      email: endUser.email,
      password: endUser.password,
    });
    expect(mfaLoginRes.status()).toBe(401);
    const mfaLoginBody = (await mfaLoginRes.json()) as {
      code?: string;
      mfaToken?: string;
    };
    expect(mfaLoginBody.code).toBe('mfa_required');
    expect(mfaLoginBody.mfaToken).toBeTruthy();

    // Open Tenant Console as Tenant Manager and reset the end user's MFA
    await openWithAppSession(
      page,
      ctx.app.slug,
      tm.tokens.refreshToken,
      `/${ctx.app.slug}/tenant/users`,
    );
    await expect(pageHeading(page, 'Users & members')).toBeVisible();

    const userRow = page.getByRole('row', { name: new RegExp(endUser.email, 'i') });
    await expect(userRow).toBeVisible();
    await expect(userRow.getByText('MFA', { exact: true })).toBeVisible();

    // Open user details dialog and click Reset two-step verification
    await userRow.getByRole('button').first().click();
    await page.getByRole('button', { name: 'Reset two-step verification', exact: true }).click();
    await expectToast(page, 'Two-step verification reset.');

    // Close dialog and verify MFA badge is gone
    await page.keyboard.press('Escape');
    await expect(userRow.getByText('MFA', { exact: true })).toBeHidden();

    // End user can now sign in directly without an MFA code
    const directLoginRes = await api.appLogin(ctx.app.slug, {
      clientId: client.clientId,
      email: endUser.email,
      password: endUser.password,
    });
    expect(directLoginRes.status()).toBe(200);
    const directLoginBody = (await directLoginRes.json()) as {
      accessToken?: string;
    };
    expect(directLoginBody.accessToken).toBeTruthy();
  });
});
