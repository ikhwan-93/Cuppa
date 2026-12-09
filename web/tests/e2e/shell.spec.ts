import { expect, test } from '@playwright/test';
import { blockStorage, hydrationProblems, uncaughtProblems, watchConsole } from './helpers';

const ROUTES = ['/', '/recipes/hoffmann-ultimate-v60', '/my-recipes', '/brew', '/settings'] as const;

test.describe('shell', () => {
  test('primary navigation, wordmark and one h1 per route', async ({ page }) => {
    for (const route of ROUTES) {
      await page.goto(route);
      await expect(page.getByRole('navigation', { name: 'Primary' })).toBeVisible();
      await expect(page.getByRole('link', { name: 'Explore', exact: true })).toBeVisible();
      await expect(page.getByRole('link', { name: 'My recipes', exact: true })).toBeVisible();
      await expect(page.getByRole('link', { name: 'Settings', exact: true })).toBeVisible();
      await expect(page.locator('h1')).toHaveCount(1);
    }
  });

  test('skip link moves focus to main', async ({ page, browserName }) => {
    await page.goto('/');
    const skip = page.getByRole('link', { name: 'Skip to main content' });
    if (browserName === 'webkit') {
      // Safari keeps links out of the Tab order unless the visitor enables full
      // keyboard access, and that setting is not reachable from a test. The link
      // is focused directly so the mechanism itself is still verified.
      await skip.focus();
    } else {
      await page.keyboard.press('Tab');
    }
    await expect(skip).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page.locator('#main')).toBeFocused();
  });

  test('no hydration mismatch or uncaught error on any route', async ({ page }) => {
    for (const route of ROUTES) {
      const problems = watchConsole(page);
      await page.goto(route);
      await page.waitForLoadState('networkidle');
      expect(hydrationProblems(problems), `hydration on ${route}`).toEqual([]);
      expect(uncaughtProblems(problems), `uncaught on ${route}`).toEqual([]);
    }
  });

  test('browsing issues no background prefetch requests', async ({ page }) => {
    // Next's viewport prefetching is switched off app-wide (see AppLink): a
    // cancelled prefetch is reported as an uncaught error by WebKit. This
    // guards the decision against a silent return.
    const prefetches: string[] = [];
    page.on('request', (request) => {
      if (request.url().includes('_rsc=')) prefetches.push(request.url());
    });
    await page.goto('/');
    await page.waitForLoadState('networkidle');
    expect(prefetches).toEqual([]);
  });

  test('blocked storage still renders seeded recipes with an honest warning', async ({ page }) => {
    await blockStorage(page);
    const problems = watchConsole(page);
    await page.goto('/');
    await expect(page.getByText(/This browser is blocking storage/)).toBeVisible();
    await expect(page.getByRole('heading', { level: 3, name: 'Hoffmann Ultimate V60' })).toBeVisible();
    await expect(page.getByRole('link', { name: /Hoffmann Ultimate V60/ }).first()).toBeVisible();
    expect(hydrationProblems(problems)).toEqual([]);
    expect(uncaughtProblems(problems)).toEqual([]);
  });

  test('no horizontal overflow between 320 and 1440', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    for (const width of [320, 375, 600, 960, 1280, 1440]) {
      await page.setViewportSize({ width, height: 900 });
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow, `overflow at ${width}px`).toBeLessThanOrEqual(0);
    }
  });

  test('a stored theme is tolerated and changes nothing', async ({ page }) => {
    const problems = watchConsole(page);
    await page.addInitScript(() => {
      window.localStorage.setItem('cuppa.settings.v1', JSON.stringify({ theme: 'dark', sound: true }));
    });
    await page.goto('/');

    // The stored `theme` is read and discarded, so the app still renders and the
    // document is never themed.
    await expect(page.getByRole('heading', { level: 3, name: 'Hoffmann Ultimate V60' })).toBeVisible();
    await expect(page.locator('html')).not.toHaveAttribute('data-theme');
    expect(await page.locator('html').getAttribute('data-theme')).toBeNull();
    expect(await page.locator('html').evaluate((html) => getComputedStyle(html).colorScheme)).toBe('normal');
    expect(hydrationProblems(problems)).toEqual([]);
    expect(uncaughtProblems(problems)).toEqual([]);

    // The rest of the stored record is still honoured: sound came through.
    await page.goto('/settings');
    await expect(page.getByRole('radio', { name: 'On' })).toBeChecked();
    await expect(page.getByRole('radio', { name: 'Dark' })).toHaveCount(0);
  });

  test('reduced motion removes dialog animation', async ({ page }) => {
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.goto('/my-recipes');
    await page.getByRole('link', { name: 'Add recipe' }).first().click();
    const dialog = page.locator('dialog[open]');
    await expect(dialog).toBeVisible();
    const duration = await dialog.evaluate((element) => getComputedStyle(element).animationDuration);
    expect(['0s', '0.001s', '1ms']).toContain(duration);
  });

  test('unknown recipe slug returns the not-found shell', async ({ page }) => {
    const response = await page.goto('/recipes/not-a-real-slug');
    expect(response?.status()).toBe(404);
    await expect(page.getByRole('heading', { name: 'Page not found' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Back to Explore' })).toBeVisible();
  });
});
