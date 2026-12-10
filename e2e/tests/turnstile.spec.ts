import { test, expect } from '../support/fixtures';
import { expectProblem, consoleClientId } from '../support/api';
import { collectCspViolations } from '../support/browser';
import { CONSOLE_URL } from '../support/env';

const TURNSTILE_ENABLED =
  process.env.E2E_TURNSTILE_ENABLED === 'true' ||
  process.env.AUTHVANE_TURNSTILE_SITE_KEY === '1x00000000000000000000AA';

test.describe('Cloudflare Turnstile (requires stack started with Cloudflare test keys)', () => {
  test.skip(
    !TURNSTILE_ENABLED,
    'Skipping Turnstile E2E suite because stack is not running with Cloudflare test keys',
  );

  test('TS-01 rejects platform login without a token with 400 turnstile_failed', async ({ api }) => {
    const res = await api.platformLogin('nobody@e2e.test', 'Password12345');
    await expectProblem(res, 400, 'turnstile_failed');
  });

  test('TS-02 renders Turnstile widget on platform login without CSP violations', async ({
    page,
  }) => {
    const violations = collectCspViolations(page);
    await page.goto(`${CONSOLE_URL}/platform/login`);

    const submitBtn = page.getByRole('button', { name: 'Sign in', exact: true });
    await page.getByLabel('Email', { exact: true }).fill('test@e2e.test');
    await page.getByLabel('Password', { exact: true }).fill('Password12345');

    // Wait for Cloudflare test widget to produce a token and enable submit
    await expect(submitBtn).toBeEnabled({ timeout: 20_000 });
    expect(violations).toEqual([]);
  });

  test('TS-03 rejects app token password grant for console client without a token', async ({
    api,
  }) => {
    const res = await api.appLogin('any-app', {
      clientId: consoleClientId('any-app'),
      email: 'nobody@e2e.test',
      password: 'Password12345',
    });
    await expectProblem(res, 400, 'turnstile_failed');
  });
});
