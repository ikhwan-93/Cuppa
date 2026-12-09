import { expect, test } from '@playwright/test';
import { backupJson, VALID_CUSTOM_RECIPE } from './helpers';

test.describe('settings', () => {
  test('there is no theme setting and no theme attribute', async ({ page }) => {
    await page.goto('/settings');

    // The settings screen still renders.
    await expect(page.getByRole('heading', { name: 'Settings' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Sound' })).toBeVisible();
    await expect(page.getByRole('radio', { name: 'On' })).toBeVisible();
    await expect(page.getByRole('radio', { name: 'Off' })).toBeVisible();

    // The app has one appearance, so there is no Appearance/theme control. These
    // name the removed options directly, so a reintroduced theme picker fails here
    // even though the sound group still offers an "Off" radio.
    await expect(page.getByRole('radio', { name: 'Light' })).toHaveCount(0);
    await expect(page.getByRole('radio', { name: 'Dark' })).toHaveCount(0);
    await expect(page.getByRole('radio', { name: 'System' })).toHaveCount(0);
    await expect(page.getByRole('heading', { name: /appearance/i })).toHaveCount(0);
    await expect(page.getByRole('group', { name: /appearance|theme/i })).toHaveCount(0);
    await expect(page.getByText(/Currently showing the (light|dark) theme/)).toHaveCount(0);
    await expect(page.getByText(/theme/i)).toHaveCount(0);

    // Sound is the only radio group left, so every radio on the page is named
    // `sound` and no radio belongs to a theme group.
    const radioNames = await page
      .locator('input[type="radio"]')
      .evaluateAll((inputs) => inputs.map((input) => (input as HTMLInputElement).name));
    expect(radioNames).toHaveLength(2);
    expect([...new Set(radioNames)]).toEqual(['sound']);
    await expect(page.locator('input[type="radio"][name="theme"]')).toHaveCount(0);

    // Nothing themes the document either: no attribute and no scheme override.
    await expect(page.locator('html')).not.toHaveAttribute('data-theme');
    expect(await page.locator('html').getAttribute('data-theme')).toBeNull();
  });

  test('sound setting persists', async ({ page }) => {
    await page.goto('/settings');
    await page.getByRole('radio', { name: 'Off' }).check();
    await page.reload();
    await expect(page.getByRole('radio', { name: 'Off' })).toBeChecked();

    await page.getByRole('button', { name: 'Test sound' }).click();
    await expect(page.getByText(/Played a test cue/)).toBeVisible();
  });

  test('export downloads a canonical backup file', async ({ page }) => {
    await page.goto('/settings');
    const downloadPromise = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Export backup' }).click();
    const download = await downloadPromise;
    expect(download.suggestedFilename()).toMatch(/^cuppa-backup-\d{4}-\d{2}-\d{2}\.json$/);

    const stream = await download.createReadStream();
    expect(stream).not.toBeNull();
    const chunks: Buffer[] = [];
    if (stream !== null) {
      for await (const chunk of stream) chunks.push(Buffer.from(chunk));
    }
    const parsed = JSON.parse(Buffer.concat(chunks).toString('utf8')) as {
      format: string;
      schemaVersion: number;
      recipes: unknown[];
      favoriteIds: unknown[];
    };
    expect(parsed.format).toBe('cuppa-backup');
    expect(parsed.schemaVersion).toBe(1);
    expect(parsed.recipes).toEqual([]);
    expect(parsed.favoriteIds).toEqual([]);
  });

  test('a malformed import is refused with a message and no writes', async ({ page }) => {
    await page.goto('/settings');
    await page.locator('input[type="file"]').setInputFiles({
      name: 'broken.json',
      mimeType: 'application/json',
      buffer: Buffer.from('{"format":', 'utf8'),
    });

    await expect(page.getByText('That file is not valid JSON, so nothing was imported.')).toBeVisible();
    await expect(page.getByRole('dialog')).toHaveCount(0);

    await page.locator('input[type="file"]').setInputFiles({
      name: 'wrong.json',
      mimeType: 'application/json',
      buffer: Buffer.from(JSON.stringify({ format: 'something-else' }), 'utf8'),
    });
    await expect(page.getByText('That file is not a Cuppa backup, so nothing was imported.')).toBeVisible();
  });

  test('a valid import previews counts and commits on confirmation', async ({ page }) => {
    await page.goto('/settings');
    await page.locator('input[type="file"]').setInputFiles({
      name: 'cuppa-backup-2026-02-01.json',
      mimeType: 'application/json',
      buffer: Buffer.from(backupJson(), 'utf8'),
    });

    const dialog = page.locator('dialog[open]');
    await expect(dialog.getByRole('heading', { name: 'Import this backup?' })).toBeVisible();
    await expect(dialog.getByText('Recipes added')).toBeVisible();
    await expect(dialog.locator('dd', { hasText: '1' }).first()).toBeVisible();

    await dialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await page.goto('/my-recipes');
    await expect(page.getByText('No custom recipes yet')).toBeVisible();

    await page.goto('/settings');
    await page.locator('input[type="file"]').setInputFiles({
      name: 'cuppa-backup-2026-02-01.json',
      mimeType: 'application/json',
      buffer: Buffer.from(backupJson(), 'utf8'),
    });
    await page.locator('dialog[open]').getByRole('button', { name: 'Import', exact: true }).click();
    await expect(page.getByText('Import complete.')).toBeVisible();

    await page.goto('/my-recipes');
    await expect(page.getByRole('heading', { level: 3, name: VALID_CUSTOM_RECIPE.title })).toBeVisible();

    // Importing the same file twice is idempotent.
    await page.goto('/settings');
    await page.locator('input[type="file"]').setInputFiles({
      name: 'cuppa-backup-2026-02-01.json',
      mimeType: 'application/json',
      buffer: Buffer.from(backupJson(), 'utf8'),
    });
    const second = page.locator('dialog[open]');
    await expect(second.getByText('Local version kept')).toBeVisible();
    await second.getByRole('button', { name: 'Cancel' }).click();
    await page.goto('/my-recipes');
    await expect(page.getByRole('heading', { level: 3, name: VALID_CUSTOM_RECIPE.title })).toHaveCount(1);
  });

  test('corrupt saved data is preserved and can be downloaded or reset', async ({ page }) => {
    await page.addInitScript(() => {
      window.localStorage.setItem('cuppa.library.v1', '{"revision":');
    });
    await page.goto('/settings');

    await expect(page.getByText("Couldn't load your saved data.").first()).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Unreadable saved data' })).toBeVisible();

    const downloadPromise = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Download unreadable data' }).click();
    const download = await downloadPromise;
    expect(download.suggestedFilename()).toBe('cuppa-unreadable-data.txt');

    await page.getByRole('button', { name: 'Reset local data' }).first().click();
    const dialog = page.locator('dialog[open]');
    await expect(dialog.getByRole('heading', { name: 'Reset local data?' })).toBeVisible();
    await dialog.getByRole('button', { name: 'Reset local data' }).click();
    await expect(page.getByText('Local data was reset.')).toBeVisible();

    await page.goto('/my-recipes');
    await expect(page.getByText('No custom recipes yet')).toBeVisible();
  });

  test('import is disabled when storage cannot be locked', async ({ page }) => {
    await page.addInitScript(() => {
      Object.defineProperty(navigator, 'locks', { configurable: true, get: () => undefined });
    });
    await page.goto('/settings');
    await expect(page.getByRole('button', { name: 'Import backup' })).toBeDisabled();
    await expect(page.getByRole('button', { name: 'Export backup' })).toBeEnabled();
    await expect(page.getByText(/Import is disabled because this browser cannot lock storage/)).toBeVisible();
  });

  test('a build without account values says so instead of offering sign-in', async ({ page }) => {
    const requests: string[] = [];
    page.on('request', (request) => {
      const url = request.url();
      if (url.includes('/auth/v1/') || url.includes('/rest/v1/')) requests.push(url);
    });
    await page.goto('/settings');
    await expect(page.getByRole('heading', { name: 'Account' })).toBeVisible();
    await expect(page.getByText('Accounts are not configured in this build.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Sign in' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Create account' })).toHaveCount(0);
    // Nothing reached the account server, on load or when Settings opened.
    expect(requests).toEqual([]);
  });
});
