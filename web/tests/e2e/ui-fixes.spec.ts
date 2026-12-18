import { expect, test } from '@playwright/test';

/**
 * Verifies the two behavioural UI fixes:
 * 1. Cancel on a dirty draft prompts instead of discarding silently.
 * 2. A keyboard-focused element is no longer scrolled underneath the nav pill.
 */
test('cancel on a dirty draft prompts before discarding', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 800 });
  await page.goto('/my-recipes/new');
  await expect(page.getByRole('heading', { level: 1, name: 'Add recipe' })).toBeVisible();

  await page.getByLabel('Title').fill('Half-written recipe');
  await page.getByRole('button', { name: 'Cancel' }).click();

  // The guard must intercept, not navigate.
  await expect(page.getByRole('dialog')).toBeVisible();
  await expect(page).toHaveURL(/\/my-recipes\/new/);

  await page.getByRole('button', { name: 'Keep editing' }).click();
  await expect(page.getByLabel('Title')).toHaveValue('Half-written recipe');
});

test('a clean draft cancels without a prompt', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 800 });
  await page.goto('/my-recipes/new');
  await expect(page.getByRole('heading', { level: 1, name: 'Add recipe' })).toBeVisible();

  await page.getByRole('button', { name: 'Cancel' }).click();
  await expect(page).toHaveURL(/\/my-recipes$/);
});

test('a focused element is not left underneath the nav pill', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 700 });
  await page.goto('/');
  await page.waitForLoadState('networkidle');

  // Tab through the page and stop at each focusable; the browser scrolls the
  // focused element into view, and scroll-padding-bottom must keep it clear.
  let worstOverlap = 0;
  for (let i = 0; i < 45; i += 1) {
    await page.keyboard.press('Tab');
    const overlap = await page.evaluate(() => {
      const nav = document.querySelector('nav[aria-label="Primary"]');
      const active = document.activeElement;
      if (!nav || !(active instanceof HTMLElement)) return 0;
      if (nav.contains(active)) return 0;
      const pill = nav.getBoundingClientRect();
      const r = active.getBoundingClientRect();
      if (r.height === 0) return 0;
      const x = Math.min(r.right, pill.right) - Math.max(r.left, pill.left);
      const y = Math.min(r.bottom, pill.bottom) - Math.max(r.top, pill.top);
      return x > 1 && y > 1 ? y : 0;
    });
    if (overlap > worstOverlap) worstOverlap = overlap;
  }
  expect(worstOverlap).toBe(0);
});
