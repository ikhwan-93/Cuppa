import { expect, test, type Page } from '@playwright/test';
import { watchConsole } from './helpers';

/**
 * The screen wake lock is best-effort and silent, so these tests assert the
 * requests the app makes, not the hardware. A real device confirming that the
 * screen stays lit stays in the report's Remaining section.
 */

interface WakeLog {
  requests: string[];
  releases: number;
}

declare global {
  interface Window {
    __wakeLog?: WakeLog;
  }
}

async function installFakeWakeLock(page: Page, options: { refuse?: boolean } = {}): Promise<void> {
  await page.addInitScript((refuse: boolean) => {
    const log: WakeLog = { requests: [], releases: 0 };
    window.__wakeLog = log;
    const sentinel = {
      released: false,
      release(): Promise<void> {
        log.releases += 1;
        sentinel.released = true;
        return Promise.resolve();
      },
      addEventListener(): void {
        /* the app only uses this to notice a browser-side release */
      },
    };
    Object.defineProperty(navigator, 'wakeLock', {
      configurable: true,
      value: {
        request(type: string): Promise<typeof sentinel> {
          log.requests.push(type);
          return refuse ? Promise.reject(new Error('refused')) : Promise.resolve(sentinel);
        },
      },
    });
  }, options.refuse ?? false);
}

function logOf(page: Page): Promise<WakeLog> {
  return page.evaluate(() => window.__wakeLog ?? { requests: [], releases: 0 });
}

async function openReadySession(page: Page): Promise<void> {
  await page.goto('/recipes/hoffmann-ultimate-v60');
  await page.getByRole('button', { name: 'Start guided brew' }).click();
  await expect(page).toHaveURL(/\/brew$/);
  await expect(page.getByRole('button', { name: 'Start', exact: true })).toBeVisible();
}

test.describe('screen wake lock', () => {
  test('an empty brew screen never asks for the screen', async ({ page }) => {
    await installFakeWakeLock(page);
    await page.goto('/brew');
    await expect(page.getByRole('heading', { level: 1, name: 'No active brew' })).toBeVisible();
    expect((await logOf(page)).requests).toEqual([]);
  });

  test('a ready session does not ask for the screen until Start', async ({ page }) => {
    await installFakeWakeLock(page);
    await openReadySession(page);
    expect((await logOf(page)).requests).toEqual([]);
  });

  test('a running brew holds the screen and finishing releases it', async ({ page }) => {
    await installFakeWakeLock(page);
    await openReadySession(page);
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    await expect.poll(async () => (await logOf(page)).requests.length).toBe(1);

    await page.getByRole('button', { name: 'Pause' }).click();
    await expect(page.getByRole('button', { name: 'Resume' })).toBeVisible();
    expect((await logOf(page)).requests).toEqual(['screen']);

    await page.getByRole('button', { name: 'Finish brew' }).click();
    await expect(page.getByRole('button', { name: 'Back to recipe' })).toBeVisible();
    await expect.poll(async () => (await logOf(page)).releases).toBe(1);
  });

  test('resetting a running brew releases the screen', async ({ page }) => {
    await installFakeWakeLock(page);
    await openReadySession(page);
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    await expect.poll(async () => (await logOf(page)).requests.length).toBe(1);

    await page.getByRole('button', { name: 'Reset', exact: true }).click();
    await page.locator('dialog[open]').getByRole('button', { name: 'Reset brew' }).click();
    await expect(page.getByRole('heading', { level: 1, name: 'No active brew' })).toBeVisible();
    await expect.poll(async () => (await logOf(page)).releases).toBe(1);
  });

  test('a tab that only observes the brew does not ask for the screen', async ({ page, context }) => {
    await installFakeWakeLock(page);
    await openReadySession(page);
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();

    const observer = await context.newPage();
    await installFakeWakeLock(observer);
    await observer.goto('/brew');
    await expect(observer.getByRole('button', { name: 'Pause' })).toHaveCount(0);
    expect((await logOf(observer)).requests).toEqual([]);
  });

  test('a refused lock is silent and leaves the brew working', async ({ page }) => {
    const problems = watchConsole(page);
    await installFakeWakeLock(page, { refuse: true });
    await openReadySession(page);
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Finish brew' })).toBeVisible();
    await expect(page.locator('body')).not.toContainText(/wake|awake|dimming/i);
    expect(problems).toEqual([]);
  });
});
