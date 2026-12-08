import { expect, test } from '@playwright/test';

/**
 * A manual, opt-in check: it reaches the real Supabase project, so it only runs
 * when the server was built with the two account values and credentials are
 * supplied in the environment. Nothing here is a CI gate.
 *
 *   NEXT_PUBLIC_SUPABASE_URL=... NEXT_PUBLIC_SUPABASE_ANON_KEY=... \
 *   CUPPA_TEST_EMAIL=... CUPPA_TEST_PASSWORD=... npx playwright test sync-live
 */
const email = process.env.CUPPA_TEST_EMAIL ?? '';
const password = process.env.CUPPA_TEST_PASSWORD ?? '';
const configured = (process.env.NEXT_PUBLIC_SUPABASE_URL ?? '').length > 0;

test.skip(email === '' || password === '' || !configured, 'live account check needs credentials in the environment');

test('live signed-in cycle against the test account', async ({ page }) => {
  await page.goto('/settings');
  await expect(page.getByRole('heading', { name: 'Account' })).toBeVisible();

  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();

  // The merge is silent and the line is non-blocking; it resolves to "in step".
  await expect(page.getByText(/in step with the account/)).toBeVisible({ timeout: 20000 });
  await expect(page.getByText(/Signed in as/)).toBeVisible();

  // Sign out keeps the device library and says so in one sentence.
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByText(/Your recipes stay on this device/)).toBeVisible();
});
