import { test as base, expect } from '@playwright/test';
import { BrehonApi } from './api';

export const test = base.extend<{ api: BrehonApi }>({
  api: async ({ playwright }, use) => {
    const context = await playwright.request.newContext();
    await use(new BrehonApi(context));
    await context.dispose();
  },
});

export { expect };
