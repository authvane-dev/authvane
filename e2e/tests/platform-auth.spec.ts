import { CONSOLE_URL, DEFAULT_PASSWORD, PLATFORM_REFRESH_KEY } from '../support/env';
import { test, expect } from '../support/fixtures';
import {
  MAIL_SUBJECTS,
  expectNoMessages,
  extractLinks,
  extractToken,
  extractTokenLink,
  getMessage,
  waitForLatestMessage,
  waitForMessages,
} from '../support/mailpit';
import {
  createOwnerWithApp,
  findManager,
  listAuditEvents,
  loginPlatform,
  signupPlatformAccount,
} from '../support/scenario';
import {
  alertWithTitle,
  openWithPlatformSession,
  pageHeading,
  readStoredRefreshToken,
  signInPlatform,
  signOut,
  statusWithTitle,
} from '../support/browser';
import { expirePlatformToken } from '../support/db';
import { expectOk, expectProblem } from '../support/api';
import { uniqueEmail, uniqueName, uniqueSlug } from '../support/ids';

test('PLAT-01 registers a new app manager and the first application', async ({ page }) => {
  const email = uniqueEmail('owner');
  const appSlug = uniqueSlug();

  await test.step('Step 1: fill and submit signup form', async () => {
    await page.goto('/platform/signup');
    await page.getByLabel('First name', { exact: true }).fill('Owner');
    await page.getByLabel('Last name', { exact: true }).fill('Tester');
    await page.getByLabel('Email', { exact: true }).fill(email);
    await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
    await page.getByLabel('Application name', { exact: true }).fill(uniqueName('App'));
    const slugInput = page.getByLabel('Application slug', { exact: true });
    await slugInput.clear();
    await slugInput.fill(appSlug);
    await page.getByRole('button', { name: 'Create account', exact: true }).click();
  });

  await test.step('Step 2: verify status box and email arrival', async () => {
    const statusBox = statusWithTitle(page, 'Check your email');
    await expect(statusBox).toBeVisible();
    await expect(statusBox).toContainText(email);

    const message = await waitForLatestMessage(email, MAIL_SUBJECTS.platformVerifyEmail);
    const link = extractTokenLink(message);
    expect(link.startsWith(`${CONSOLE_URL}/platform/verify-email#token=`)).toBe(true);
  });
});

test('PLAT-02 blocks sign-in for an unverified account', async ({ page, api }) => {
  const account = await signupPlatformAccount(api);

  await test.step('Step 1: try sign-in with correct credentials', async () => {
    await signInPlatform(page, account.email, account.password);
    await expect(statusWithTitle(page, 'Account not verified')).toBeVisible();
    expect(new URL(page.url()).pathname).toBe('/platform/login');
  });

  await test.step('Step 2: try sign-in with wrong password', async () => {
    await page.getByLabel('Password', { exact: true }).fill('WrongPassword123');
    await page.getByRole('button', { name: 'Sign in', exact: true }).click();
    const alert = alertWithTitle(page, "Couldn't sign you in");
    await expect(alert).toBeVisible();
    await expect(alert).toContainText('The email or password is incorrect.');
  });

  await test.step('Step 3: verify API error codes', async () => {
    await expectProblem(
      await api.platformLogin(account.email, account.password),
      403,
      'account_not_verified',
    );
    await expectProblem(
      await api.platformLogin(account.email, 'WrongPassword123'),
      401,
      'invalid_credentials',
    );
  });
});

test('PLAT-03 verifies the email and signs in for the first time', async ({ page, api }) => {
  const account = await signupPlatformAccount(api);
  const message = await waitForLatestMessage(account.email, MAIL_SUBJECTS.platformVerifyEmail);
  const link = extractTokenLink(message);
  expect(link.startsWith(`${CONSOLE_URL}/platform/verify-email#token=`)).toBe(true);

  await test.step('Step 1: open the verification link', async () => {
    await page.goto(link);
    await expect(statusWithTitle(page, 'Email verified')).toBeVisible();
  });

  await test.step('Step 2: sign in', async () => {
    await signInPlatform(page, account.email, account.password);
    await expect(page).toHaveURL(/\/admin\/apps$/);
    await expect(pageHeading(page, 'Applications')).toBeVisible();
    const row = page.getByRole('row', { name: new RegExp(account.appSlug) });
    await expect(row.getByText('Primary owner', { exact: true })).toBeVisible();
  });
});

test('PLAT-04 rejects a verification link that was already used', async ({ page, api }) => {
  const account = await signupPlatformAccount(api);
  const message = await waitForLatestMessage(account.email, MAIL_SUBJECTS.platformVerifyEmail);
  const link = extractTokenLink(message);
  const token = extractToken(link);
  await expectOk(await api.platformVerifyEmail(token));

  await test.step('Step 1: open the link in browser again', async () => {
    await page.goto(link);
    const alert = alertWithTitle(page, 'Verification failed');
    await expect(alert).toBeVisible();
    await expect(alert).toContainText(
      'This link is invalid or has expired. Please request a new one.',
    );
  });

  await test.step('Step 2: verify API rejects used token', async () => {
    await expectProblem(await api.platformVerifyEmail(token), 400, 'invalid_token');
  });

  await test.step('Step 3: verify account is still valid', async () => {
    await expectOk(await api.platformLogin(account.email, account.password));
  });
});

test('PLAT-05 does not reveal an existing account on signup', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const newSlug = uniqueSlug();

  await test.step('Step 1: attempt signup with existing email and new slug', async () => {
    await page.goto('/platform/signup');
    await page.getByLabel('First name', { exact: true }).fill('Duplicate');
    await page.getByLabel('Last name', { exact: true }).fill('User');
    await page.getByLabel('Email', { exact: true }).fill(ctx.owner.email);
    await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
    await page.getByLabel('Application name', { exact: true }).fill(uniqueName('App'));
    const slugInput = page.getByLabel('Application slug', { exact: true });
    await slugInput.clear();
    await slugInput.fill(newSlug);
    await page.getByRole('button', { name: 'Create account', exact: true }).click();
  });

  await test.step('Step 2: verify check your email status and account exists email', async () => {
    await expect(statusWithTitle(page, 'Check your email')).toBeVisible();

    const message = await waitForLatestMessage(
      ctx.owner.email,
      MAIL_SUBJECTS.platformAccountExists,
    );
    const links = extractLinks(message);
    expect(links.some((l) => l.includes('/platform/login'))).toBe(true);
    expect(links.some((l) => l.includes('password'))).toBe(true);
  });

  await test.step('Step 3: verify new app was not created', async () => {
    const res = await api.get('/api/v1/apps?size=100', ctx.owner.tokens.accessToken);
    const body = (await res.json()) as { content: Array<{ slug: string }> };
    expect(body.content.some((a) => a.slug === newSlug)).toBe(false);
    expect(body.content.some((a) => a.slug === ctx.app.slug)).toBe(true);
  });
});

test('PLAT-06 rejects a slug that is already taken', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const newEmail = uniqueEmail('owner');

  await test.step('Step 1: submit form with taken slug', async () => {
    await page.goto('/platform/signup');
    await page.getByLabel('First name', { exact: true }).fill('New');
    await page.getByLabel('Last name', { exact: true }).fill('Owner');
    await page.getByLabel('Email', { exact: true }).fill(newEmail);
    await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
    await page.getByLabel('Application name', { exact: true }).fill(uniqueName('App'));
    const slugInput = page.getByLabel('Application slug', { exact: true });
    await slugInput.clear();
    await slugInput.fill(ctx.app.slug);
    await page.getByRole('button', { name: 'Create account', exact: true }).click();

    const alert = alertWithTitle(page, 'Signup failed');
    await expect(alert).toBeVisible();
    await expect(alert).toContainText('This slug is already taken. Please choose another one.');
  });

  await test.step('Step 2: verify API rejects with 409 slug_taken', async () => {
    const res = await api.platformSignup({
      email: uniqueEmail('owner'),
      password: DEFAULT_PASSWORD,
      firstName: 'New',
      lastName: 'Owner',
      appName: 'App Name',
      appSlug: ctx.app.slug,
    });
    await expectProblem(res, 409, 'slug_taken');
  });
});

test('PLAT-07 rejects invalid and reserved slugs', async ({ page, api }) => {
  const invalidSlugs = [
    'ab',
    'Acme',
    '-acme',
    'acme-',
    'platform',
    'admin',
    'api',
    'swagger-ui',
    'actuator',
  ];

  await test.step('Step 1: verify API rejects invalid and reserved slugs', async () => {
    for (const slug of invalidSlugs) {
      const res = await api.platformSignup({
        email: uniqueEmail('owner'),
        password: DEFAULT_PASSWORD,
        firstName: 'Owner',
        lastName: 'Tester',
        appName: 'Test App',
        appSlug: slug,
      });
      const problem = await expectProblem(res, 400);
      expect(
        ['invalid_slug', 'validation_failed'].includes(problem.code),
        `Slug ${slug} got code ${problem.code}`,
      ).toBe(true);
    }
  });

  await test.step('Step 2: UI rejection with reserved slug', async () => {
    await page.goto('/platform/signup');
    await page.getByLabel('First name', { exact: true }).fill('Owner');
    await page.getByLabel('Last name', { exact: true }).fill('Tester');
    await page.getByLabel('Email', { exact: true }).fill(uniqueEmail('owner'));
    await page.getByLabel('Password', { exact: true }).fill(DEFAULT_PASSWORD);
    await page.getByLabel('Application name', { exact: true }).fill('Test App');
    const slugInput = page.getByLabel('Application slug', { exact: true });
    await slugInput.clear();
    await slugInput.fill('admin');
    await page.getByRole('button', { name: 'Create account', exact: true }).click();

    await expect(alertWithTitle(page, 'Signup failed')).toBeVisible();
    expect(new URL(page.url()).pathname).toBe('/platform/signup');
  });
});

test('PLAT-08 enforces the password length rule', async ({ api }) => {
  const makePassword = (n: number) => 'Pw1' + 'x'.repeat(n - 3);

  const res11 = await api.platformSignup({
    email: uniqueEmail('owner'),
    password: makePassword(11),
    firstName: 'Owner',
    lastName: 'Tester',
    appName: 'Test App',
    appSlug: uniqueSlug(),
  });
  await expectProblem(res11, 400, 'validation_failed');

  const res129 = await api.platformSignup({
    email: uniqueEmail('owner'),
    password: makePassword(129),
    firstName: 'Owner',
    lastName: 'Tester',
    appName: 'Test App',
    appSlug: uniqueSlug(),
  });
  await expectProblem(res129, 400, 'validation_failed');

  const res12 = await api.platformSignup({
    email: uniqueEmail('owner'),
    password: makePassword(12),
    firstName: 'Owner',
    lastName: 'Tester',
    appName: 'Test App',
    appSlug: uniqueSlug(),
  });
  await expectOk(res12);
});

test('PLAT-09 returns the same error for a wrong password and an unknown email', async ({
  api,
}) => {
  const ctx = await createOwnerWithApp(api);

  const wrongPasswordTimes: number[] = [];
  const unknownEmailTimes: number[] = [];

  for (let i = 0; i < 5; i++) {
    const t0 = Date.now();
    const resWrong = await api.platformLogin(ctx.owner.email, 'WrongPassword123');
    wrongPasswordTimes.push(Date.now() - t0);
    await expectProblem(resWrong, 401, 'invalid_credentials');

    const t1 = Date.now();
    const resUnknown = await api.platformLogin(uniqueEmail('nobody'), 'WrongPassword123');
    unknownEmailTimes.push(Date.now() - t1);
    await expectProblem(resUnknown, 401, 'invalid_credentials');
  }

  const median = (arr: number[]) => {
    const s = [...arr].sort((a, b) => a - b);
    return s[Math.floor(s.length / 2)];
  };

  const medWrong = median(wrongPasswordTimes);
  const medUnknown = median(unknownEmailTimes);
  const ratio = Math.max(medWrong, medUnknown) / Math.max(1, Math.min(medWrong, medUnknown));
  expect(ratio).toBeLessThan(2);
});

test('PLAT-10 signs in with a differently cased email', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);

  await signInPlatform(page, ctx.owner.email.toUpperCase(), ctx.owner.password);
  await expect(page).toHaveURL(/\/admin\/apps$/);
  await expect(pageHeading(page, 'Applications')).toBeVisible();
});

test('PLAT-11 signs out and revokes the refresh token', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);

  await signInPlatform(page, ctx.owner.email, ctx.owner.password);
  await expect(pageHeading(page, 'Applications')).toBeVisible();

  const token = await readStoredRefreshToken(page, PLATFORM_REFRESH_KEY);
  expect(token).toBeTruthy();

  await signOut(page);
  await expect(page).toHaveURL(/\/platform\/login/);
  expect(new URL(page.url()).pathname).toBe('/platform/login');

  await page.goBack();
  await expect(page).toHaveURL(/\/platform\/login/);
  expect(new URL(page.url()).pathname).toBe('/platform/login');
  await expect(pageHeading(page, 'Sign in')).toBeVisible();

  const tokenAfter = await readStoredRefreshToken(page, PLATFORM_REFRESH_KEY);
  expect(tokenAfter).toBeNull();

  const refreshRes = await api.platformRefresh(token!);
  await expectProblem(refreshRes, 401, 'invalid_grant');
});

test('PLAT-12 does not reveal whether an account exists on forgot password', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);
  const unknownEmail = uniqueEmail('nobody');

  await test.step('Step 1: submit forgot password for non-existent email', async () => {
    await page.goto('/platform/forgot-password');
    await page.getByLabel('Email', { exact: true }).fill(unknownEmail);
    await page.getByRole('button', { name: 'Send reset link', exact: true }).click();
    const statusBox = statusWithTitle(page, 'Check your inbox');
    await expect(statusBox).toBeVisible();
    await expect(statusBox).toContainText(unknownEmail);
  });

  await test.step('Step 2: submit forgot password for registered email', async () => {
    await page.goto('/platform/forgot-password');
    await page.getByLabel('Email', { exact: true }).fill(ctx.owner.email);
    await page.getByRole('button', { name: 'Send reset link', exact: true }).click();
    const statusBox = statusWithTitle(page, 'Check your inbox');
    await expect(statusBox).toBeVisible();
    await expect(statusBox).toContainText(ctx.owner.email);
  });

  await test.step('Step 3: verify email arrival and lack of email for unknown user', async () => {
    const message = await waitForLatestMessage(
      ctx.owner.email,
      MAIL_SUBJECTS.platformResetPassword,
    );
    const link = extractTokenLink(message);
    expect(link.startsWith(`${CONSOLE_URL}/platform/reset-password#token=`)).toBe(true);

    await expectNoMessages(unknownEmail);
  });
});

test('PLAT-13 ends other sessions after a password reset', async ({ api, browser }) => {
  const ctx = await createOwnerWithApp(api);
  const sessionA = await loginPlatform(api, ctx.owner.email, ctx.owner.password);
  const sessionB = await loginPlatform(api, ctx.owner.email, ctx.owner.password);

  const contextA = await browser.newContext();
  const contextB = await browser.newContext();
  const pageA = await contextA.newPage();
  const pageB = await contextB.newPage();

  try {
    await openWithPlatformSession(pageA, sessionA.refreshToken, '/admin/apps');
    await expect(pageHeading(pageA, 'Applications')).toBeVisible();

    await openWithPlatformSession(pageB, sessionB.refreshToken, '/admin/apps');
    await expect(pageHeading(pageB, 'Applications')).toBeVisible();

    await api.platformForgotPassword(ctx.owner.email);
    const message = await waitForLatestMessage(
      ctx.owner.email,
      MAIL_SUBJECTS.platformResetPassword,
    );
    const link = extractTokenLink(message);

    await pageA.goto(link);
    await pageA.getByLabel('New password', { exact: true }).fill('NewPassword12345');
    await pageA.getByLabel('Confirm password', { exact: true }).fill('NewPassword12345');
    await pageA.getByRole('button', { name: 'Reset password', exact: true }).click();
    await expect(statusWithTitle(pageA, 'Password updated')).toBeVisible();

    await pageB.reload();
    await expect(pageB).toHaveURL(/\/platform\/login/);

    await expectProblem(
      await api.platformLogin(ctx.owner.email, ctx.owner.password),
      401,
      'invalid_credentials',
    );
    await expectOk(await api.platformLogin(ctx.owner.email, 'NewPassword12345'));

    const events = await listAuditEvents(api, sessionA.accessToken, ctx.app.id, {
      eventType: 'PASSWORD_CHANGED',
    });
    expect(events).toHaveLength(0);
  } finally {
    await contextA.close();
    await contextB.close();
  }
});

test('PLAT-14 rejects used and expired reset links', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);

  await api.platformForgotPassword(ctx.owner.email);
  const msg1 = await waitForLatestMessage(ctx.owner.email, MAIL_SUBJECTS.platformResetPassword);
  const link1 = extractTokenLink(msg1);
  const token1 = extractToken(link1);

  await expectOk(await api.platformResetPassword(token1, 'NewPassword12345'));

  await page.goto(link1);
  await page.getByLabel('New password', { exact: true }).fill('OtherPassword12345');
  await page.getByLabel('Confirm password', { exact: true }).fill('OtherPassword12345');
  await page.getByRole('button', { name: 'Reset password', exact: true }).click();
  const alert1 = alertWithTitle(page, "Couldn't reset your password");
  await expect(alert1).toBeVisible();
  await expect(alert1).toContainText(
    'This link is invalid or has expired. Please request a new one.',
  );

  await api.platformForgotPassword(ctx.owner.email);
  const msgs = await waitForMessages(ctx.owner.email, MAIL_SUBJECTS.platformResetPassword, 2);
  const msg2 = await getMessage(msgs[1].ID);
  const link2 = extractTokenLink(msg2);

  await expirePlatformToken(ctx.owner.email, 'PASSWORD_RESET');

  await page.goto('about:blank');
  await page.goto(link2);
  await page.getByLabel('New password', { exact: true }).fill('OtherPassword12345');
  await page.getByLabel('Confirm password', { exact: true }).fill('OtherPassword12345');
  await page.getByRole('button', { name: 'Reset password', exact: true }).click();
  const alert2 = alertWithTitle(page, "Couldn't reset your password");
  await expect(alert2).toBeVisible();
  await expect(alert2).toContainText(
    'This link is invalid or has expired. Please request a new one.',
  );

  await expectProblem(
    await api.platformLogin(ctx.owner.email, 'OtherPassword12345'),
    401,
    'invalid_credentials',
  );
  await expectOk(await api.platformLogin(ctx.owner.email, 'NewPassword12345'));
});

test('PLAT-15 invalidates an older reset link when a new one is requested', async ({
  page,
  api,
}) => {
  const ctx = await createOwnerWithApp(api);

  await api.platformForgotPassword(ctx.owner.email);
  await api.platformForgotPassword(ctx.owner.email);

  const msgs = await waitForMessages(ctx.owner.email, MAIL_SUBJECTS.platformResetPassword, 2);
  const link1 = extractTokenLink(await getMessage(msgs[0].ID));
  const link2 = extractTokenLink(await getMessage(msgs[1].ID));

  await page.goto(link1);
  await page.getByLabel('New password', { exact: true }).fill('NewPassword12345');
  await page.getByLabel('Confirm password', { exact: true }).fill('NewPassword12345');
  await page.getByRole('button', { name: 'Reset password', exact: true }).click();
  await expect(alertWithTitle(page, "Couldn't reset your password")).toBeVisible();

  await page.goto('about:blank');
  await page.goto(link2);
  await page.getByLabel('New password', { exact: true }).fill('NewPassword12345');
  await page.getByLabel('Confirm password', { exact: true }).fill('NewPassword12345');
  await page.getByRole('button', { name: 'Reset password', exact: true }).click();
  await expect(statusWithTitle(page, 'Password updated')).toBeVisible();

  await expectOk(await api.platformLogin(ctx.owner.email, 'NewPassword12345'));
});

test('PLAT-16 returns to the deep link after sign-in', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const deepPath = `/admin/apps/${ctx.app.id}/clients`;

  await page.goto(deepPath);
  await expect(page).toHaveURL(/\/platform\/login\?returnUrl=/);
  expect(new URL(page.url()).pathname).toBe('/platform/login');
  expect(new URL(page.url()).searchParams.get('returnUrl')).toBe(deepPath);

  await page.getByLabel('Email', { exact: true }).fill(ctx.owner.email);
  await page.getByLabel('Password', { exact: true }).fill(ctx.owner.password);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();

  await expect(page).toHaveURL(new RegExp(deepPath));
  await expect(page.getByRole('heading', { name: 'Clients', exact: true })).toBeVisible();
});
