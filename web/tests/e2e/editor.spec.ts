import { expect, test, type Page } from '@playwright/test';

async function fillMinimumPourOver(page: Page, title: string): Promise<void> {
  await page.getByLabel('Title', { exact: true }).fill(title);
  await page.getByLabel('Summary', { exact: true }).fill('A short test summary.');
  await page.getByLabel('Coffee dose (g)', { exact: true }).fill('20');
  await page.getByLabel('Hot water (g)', { exact: true }).fill('300');
  await page.getByLabel('Label', { exact: true }).fill('Bloom');
  await page.getByLabel('Instruction', { exact: true }).fill('Wet the bed evenly.');
  await page.getByLabel('Cumulative hot water (g)', { exact: true }).fill('300');
  await page.getByLabel('Preparation step 1', { exact: true }).fill('Rinse the filter.');
  await page.getByLabel('Assembly step 1', { exact: true }).fill('Serve.');
}

test.describe('recipe editor', () => {
  test('the direct new-recipe route is a full page that saves to detail', async ({ page }) => {
    await page.goto('/my-recipes/new');
    await expect(page.getByRole('heading', { level: 1, name: 'Add recipe' })).toBeVisible();

    await fillMinimumPourOver(page, 'Bench pour');
    await page.getByRole('button', { name: 'Save recipe' }).click();

    await expect(page).toHaveURL(/\/my-recipes\/view\?id=custom-/);
    await expect(page.getByRole('heading', { level: 1, name: 'Bench pour' })).toBeVisible();
    await expect(page.getByText('Saved in this browser.')).toBeVisible();
    await expect(page.getByRole('link', { name: 'Duplicate' })).toHaveCount(0);
  });

  test('saving with missing fields shows a summary that takes focus and links to each field', async ({ page }) => {
    await page.goto('/my-recipes/new');
    await page.getByRole('button', { name: 'Save recipe' }).click();

    const summary = page.getByRole('alert', { name: 'There is a problem' });
    await expect(summary.getByRole('heading', { name: 'There is a problem' })).toBeVisible();
    await expect(summary).toBeFocused();
    await expect(page.getByLabel('Title', { exact: true })).toHaveAttribute('aria-invalid', 'true');
    await expect(page).toHaveURL(/\/my-recipes\/new/);

    await summary.getByRole('link', { name: 'This field is required.' }).first().click();
    await expect(page.getByLabel('Title', { exact: true })).toBeFocused();
  });

  test('revalidating while typing does not move focus away from the field', async ({ page }) => {
    await page.goto('/my-recipes/new');
    await page.getByRole('button', { name: 'Save recipe' }).click();
    await expect(page.getByRole('alert', { name: 'There is a problem' })).toBeFocused();

    const title = page.getByLabel('Title', { exact: true });
    await title.fill('Bench pour');
    await expect(title).toBeFocused();
    await expect(title).toHaveValue('Bench pour');
  });

  test('the my-recipes route opens the editor in a modal and focuses the saved card', async ({ page }) => {
    await page.goto('/my-recipes');
    await expect(page.getByText('No custom recipes yet')).toBeVisible();

    await page.getByRole('link', { name: 'Add recipe' }).first().click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('heading', { name: 'Add recipe' })).toBeVisible();

    await fillMinimumPourOver(page, 'Modal pour');
    await dialog.getByRole('button', { name: 'Save recipe' }).click();

    await expect(dialog).toHaveCount(0);
    const heading = page.getByRole('heading', { level: 3, name: 'Modal pour' });
    await expect(heading).toBeVisible();
    await expect(heading).toBeFocused();
    await expect(page).toHaveURL(/\/my-recipes$/);
  });

  test('escape on a dirty draft asks before discarding', async ({ page }) => {
    await page.goto('/my-recipes');
    await page.getByRole('link', { name: 'Add recipe' }).first().click();
    await page.getByLabel('Title', { exact: true }).fill('Unsaved draft');

    await page.keyboard.press('Escape');
    const confirm = page.locator('dialog[open]').filter({ hasText: 'Discard this draft?' });
    await expect(confirm).toBeVisible();

    await confirm.getByRole('button', { name: 'Keep editing' }).click();
    await expect(page.getByLabel('Title', { exact: true })).toHaveValue('Unsaved draft');

    await page.keyboard.press('Escape');
    await page
      .locator('dialog[open]')
      .filter({ hasText: 'Discard this draft?' })
      .getByRole('button', { name: 'Discard draft' })
      .click();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(page.getByText('No custom recipes yet')).toBeVisible();
  });

  test('duplicating a curated recipe creates an independent copy', async ({ page }) => {
    await page.goto('/my-recipes/new?from=hoffmann-ultimate-v60');
    await expect(page.getByRole('heading', { level: 1, name: 'Duplicate recipe' })).toBeVisible();
    await expect(page.getByLabel('Title', { exact: true })).toHaveValue('Hoffmann Ultimate V60');

    await page.getByLabel('Title', { exact: true }).fill('My V60');
    await page.getByRole('button', { name: 'Save copy' }).click();

    await expect(page).toHaveURL(/\/my-recipes\/view\?id=custom-/);
    await expect(page.getByRole('heading', { level: 1, name: 'My V60' })).toBeVisible();

    await page.goto('/recipes/hoffmann-ultimate-v60');
    await expect(page.getByRole('heading', { level: 1, name: 'Hoffmann Ultimate V60' })).toBeVisible();
  });

  test('an unknown duplicate source falls back to a blank recipe', async ({ page }) => {
    await page.goto('/my-recipes/new?from=not-a-real-slug');
    await expect(page.getByText('That recipe could not be found, so a blank recipe was started.')).toBeVisible();
    await expect(page.getByLabel('Title', { exact: true })).toHaveValue('');
  });

  test('edit and delete work from the list and survive a reload', async ({ page }) => {
    await page.goto('/my-recipes/new');
    await fillMinimumPourOver(page, 'Editable pour');
    await page.getByRole('button', { name: 'Save recipe' }).click();
    await expect(page).toHaveURL(/\/my-recipes\/view\?id=custom-/);

    await page.goto('/my-recipes');
    await expect(page.getByRole('heading', { level: 3, name: 'Editable pour' })).toBeVisible();

    await page.getByRole('link', { name: 'Edit Editable pour' }).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('heading', { name: 'Edit recipe' })).toBeVisible();
    // The draft must open on the saved recipe, never on a stale blank one.
    await expect(dialog.getByLabel('Title', { exact: true })).toHaveValue('Editable pour');
    await expect(dialog.getByLabel('Summary', { exact: true })).toHaveValue('A short test summary.');
    await expect(dialog.getByLabel('Coffee dose (g)', { exact: true })).toHaveValue('20');
    await expect(dialog.getByLabel('Hot water (g)', { exact: true })).toHaveValue('300');
    await dialog.getByLabel('Title', { exact: true }).fill('Renamed pour');
    await dialog.getByRole('button', { name: 'Save changes' }).click();
    await expect(page.getByRole('heading', { level: 3, name: 'Renamed pour' })).toBeVisible();

    await page.reload();
    await expect(page.getByRole('heading', { level: 3, name: 'Renamed pour' })).toBeVisible();

    await page.getByRole('button', { name: 'Delete Renamed pour' }).click();
    const confirm = page.locator('dialog[open]');
    await expect(confirm.getByRole('heading', { name: 'Delete “Renamed pour”?' })).toBeVisible();
    await confirm.getByRole('button', { name: 'Delete recipe' }).click();
    await expect(page.getByText('No custom recipes yet')).toBeVisible();
  });

  test('a malformed custom id shows the not-found shell', async ({ page }) => {
    await page.goto('/my-recipes/view?id=not-a-custom-id');
    await expect(page.getByRole('heading', { level: 1, name: 'Recipe not found' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Back to My recipes' })).toBeVisible();
  });

  test('the editor hides irrelevant fields for the chosen category', async ({ page }) => {
    await page.goto('/my-recipes/new');
    await expect(page.getByLabel('Hot water (g)', { exact: true })).toBeVisible();
    await expect(page.getByLabel('Yield (g)', { exact: true })).toHaveCount(0);

    await page.getByRole('radio', { name: 'Espresso & Milk' }).check();
    await expect(page.getByLabel('Yield (g)', { exact: true })).toBeVisible();
    await expect(page.getByLabel('Hot water (g)', { exact: true })).toHaveCount(0);
    await expect(page.getByLabel('Tonic (mL, optional)', { exact: true })).toHaveCount(0);

    await page.getByRole('radio', { name: 'Iced' }).check();
    await expect(page.getByLabel('Ice (g)', { exact: true })).toBeVisible();
    await expect(page.getByLabel('Tonic (mL, optional)', { exact: true })).toBeVisible();
  });
});
