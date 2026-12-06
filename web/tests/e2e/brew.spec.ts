import { expect, test, type Page } from '@playwright/test';

/** Visible copy inside the page body; the shell's live region repeats some of it. */
function shown(page: Page, text: string): ReturnType<Page['getByText']> {
  return page.locator('#main').getByText(text, { exact: true });
}

async function openReadySession(page: Page, slug: string): Promise<void> {
  await page.goto(`/recipes/${slug}`);
  await page.getByRole('button', { name: 'Start guided brew' }).click();
  await expect(page).toHaveURL(/\/brew$/);
  await expect(page.getByRole('button', { name: 'Start', exact: true })).toBeVisible();
}

test.describe('brew', () => {
  test('a deep link with no snapshot shows the empty state', async ({ page }) => {
    await page.goto('/brew');
    await expect(page.getByRole('heading', { level: 1, name: 'No active brew' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Explore recipes' })).toBeVisible();
  });

  test('pour-over session runs, pauses, resumes and finishes', async ({ page }) => {
    await openReadySession(page, 'hoffmann-ultimate-v60');
    await expect(shown(page, 'Ready')).toBeVisible();

    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(shown(page, 'Running')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();

    await page.getByRole('button', { name: 'Pause' }).click();
    await expect(shown(page, 'Paused')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Resume' })).toBeVisible();

    await page.getByRole('button', { name: 'Resume' }).click();
    await expect(shown(page, 'Running')).toBeVisible();

    await page.getByRole('button', { name: 'Finish brew' }).click();
    await expect(shown(page, 'Check drawdown.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Back to recipe' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Start over' })).toBeVisible();
  });

  test('the clock advances while running', async ({ page }) => {
    await openReadySession(page, 'hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(shown(page, '00:01')).toBeVisible({ timeout: 5000 });
  });

  test('resetting a running session requires confirmation', async ({ page }) => {
    await openReadySession(page, 'hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await page.getByRole('button', { name: 'Reset', exact: true }).click();

    const dialog = page.locator('dialog[open]');
    await expect(dialog.getByRole('heading', { name: 'Reset this brew?' })).toBeVisible();
    await dialog.getByRole('button', { name: 'Keep brewing' }).click();
    await expect(shown(page, 'Running')).toBeVisible();

    await page.getByRole('button', { name: 'Reset', exact: true }).click();
    await page.locator('dialog[open]').getByRole('button', { name: 'Reset brew' }).click();
    await expect(page.getByRole('heading', { level: 1, name: 'No active brew' })).toBeVisible();
  });

  test('espresso shows the yield target and the stop-shot action', async ({ page }) => {
    await openReadySession(page, 'cortado');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(shown(page, 'Stop at target weight')).toBeVisible();
    await page.getByRole('button', { name: 'Stop shot' }).click();
    await expect(page.locator('#main').getByText(/Time check — stop at target weight/)).toBeVisible();
  });

  test('start over returns to the ready state for the same recipe', async ({ page }) => {
    await openReadySession(page, 'hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await page.getByRole('button', { name: 'Finish brew' }).click();
    await page.getByRole('button', { name: 'Start over' }).click();
    await expect(page.getByRole('button', { name: 'Start', exact: true })).toBeVisible();
    await expect(page.getByRole('heading', { level: 1, name: 'Hoffmann Ultimate V60' })).toBeVisible();
  });

  test('a reload restores the running session in the owning tab', async ({ page }) => {
    await openReadySession(page, 'hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(shown(page, 'Running')).toBeVisible();

    await page.reload();
    await expect(page.getByRole('heading', { level: 1, name: 'Hoffmann Ultimate V60' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    await expect(shown(page, 'Session restored from this browser.')).toBeVisible();
  });

  test('a second tab observes the session read-only', async ({ page, context }) => {
    await openReadySession(page, 'hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(shown(page, 'Running')).toBeVisible();

    const observer = await context.newPage();
    await observer.goto('/brew');
    await expect(observer.locator('#main').getByText(/This brew is owned by another tab/)).toBeVisible();
    await expect(observer.getByRole('button', { name: 'Pause' })).toHaveCount(0);
    await expect(observer.getByRole('button', { name: 'Start', exact: true })).toHaveCount(0);
    await observer.close();
  });

  test('starting another recipe offers return or discard', async ({ page }) => {
    await openReadySession(page, 'hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start', exact: true }).click();

    await page.goto('/recipes/cortado');
    await page.getByRole('button', { name: 'Start guided brew' }).click();
    const dialog = page.locator('dialog[open]');
    await expect(dialog.getByRole('heading', { name: 'A brew is already in progress' })).toBeVisible();
    await dialog.getByRole('button', { name: 'Return to brew' }).click();
    await expect(page).toHaveURL(/\/brew$/);
    await expect(page.getByRole('heading', { level: 1, name: 'Hoffmann Ultimate V60' })).toBeVisible();
  });

  test('the header offers a return action only while a session is active', async ({ page }) => {
    await page.goto('/');
    await expect(page.getByRole('link', { name: /Return to brew/ })).toHaveCount(0);

    await openReadySession(page, 'hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await page.goto('/');
    await expect(page.getByRole('link', { name: /Return to brew/ })).toBeVisible();
  });
});
