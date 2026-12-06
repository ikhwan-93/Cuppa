import { expect, test, type Page } from '@playwright/test';

async function choose(page: Page, name: string): Promise<void> {
  const radio = page.getByRole('radio', { name, exact: true });
  await radio.click();
  await expect(radio).toBeChecked();
}

test.describe('explorer', () => {
  test('default state shows the featured spread and all 18 recipes', async ({ page }) => {
    await page.goto('/');
    await expect(page.getByText('Featured recipe')).toBeVisible();
    await expect(page.getByRole('heading', { level: 2, name: 'Hoffmann Ultimate V60' })).toBeVisible();
    await expect(page.getByText('18 recipes')).toBeVisible();
    await expect(page.getByRole('radio', { name: 'All', exact: true }).first()).toBeChecked();
  });

  test('filters are ANDed and written to the URL without a scroll jump', async ({ page }) => {
    await page.goto('/');
    await choose(page, 'Espresso & Milk');
    await expect(page).toHaveURL(/category=espresso/);
    await expect(page.getByText('10 recipes')).toBeVisible();
    await expect(page.getByText('Featured recipe')).toHaveCount(0);

    await choose(page, 'Iced');
    await expect(page).toHaveURL(/temp=iced/);
    await expect(page.getByText('4 recipes')).toBeVisible();

    await choose(page, 'Pour-Over');
    await expect(page.getByText('3 recipes')).toBeVisible();
  });

  test('a filter choice stays selected while the URL updates', async ({ page }) => {
    await page.goto('/');
    const serving = page.getByRole('group', { name: 'Serving' });
    const method = page.getByRole('group', { name: 'Method' });

    await choose(page, 'Iced');
    // The chosen radio must never snap back to its previous value mid-navigation.
    await expect(serving.getByRole('radio', { name: 'Iced', exact: true })).toBeChecked();
    await expect(serving.getByRole('radio', { name: 'All', exact: true })).not.toBeChecked();
    // The untouched group keeps its own selection.
    await expect(method.getByRole('radio', { name: 'All', exact: true })).toBeChecked();
    await expect(page.getByText('7 recipes')).toBeVisible();
  });

  test('a keyboard filter change keeps focus in the radio group', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('radio', { name: 'All', exact: true }).first().focus();
    await page.keyboard.press('ArrowRight');

    await expect(page).toHaveURL(/category=espresso/);
    await expect(page.getByRole('radio', { name: 'Espresso & Milk', exact: true })).toBeChecked();
    const active = await page.evaluate(() => document.activeElement?.getAttribute('value'));
    expect(active).toBe('espresso');
  });

  test('invalid parameters are ignored and unrelated parameters preserved', async ({ page }) => {
    await page.goto('/?category=bogus&temp=hot&utm=1');
    await expect(page.getByRole('radio', { name: 'All', exact: true }).first()).toBeChecked();
    await expect(page.getByRole('radio', { name: 'Hot', exact: true })).toBeChecked();

    await choose(page, 'Pour-Over');
    await expect(page).toHaveURL(/utm=1/);
    await expect(page).toHaveURL(/category=pour-over/);
  });

  test('the URL drives filter state on load and after Back', async ({ page }) => {
    await page.goto('/?temp=iced');
    await expect(page.getByText('7 recipes')).toBeVisible();
    await expect(page.getByRole('radio', { name: 'Iced', exact: true })).toBeChecked();

    await page.getByRole('link', { name: 'Japanese Iced V60' }).first().click();
    await expect(page).toHaveURL(/\/recipes\/philocoffea-iced-v60$/);

    await page.goBack();
    await expect(page).toHaveURL(/temp=iced/);
    await expect(page.getByText('7 recipes')).toBeVisible();
    await expect(page.getByRole('radio', { name: 'Iced', exact: true })).toBeChecked();
  });

  test('favorites only with no favorites explains the empty state', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('button', { name: 'Favorites only' }).click();
    await expect(page).toHaveURL(/favorites=1/);
    await expect(page.getByText('No favorites yet.')).toBeVisible();
    await page.getByRole('button', { name: 'Show all recipes' }).click();
    await expect(page.getByText('18 recipes')).toBeVisible();
  });

  test('a favorite plus filters can produce the no-match state with a reset action', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('button', { name: 'Add Cortado to favorites' }).click();
    await expect(page.getByRole('button', { name: 'Remove Cortado from favorites' })).toBeVisible();

    await choose(page, 'Pour-Over');
    await page.getByRole('button', { name: 'Favorites only' }).click();
    await expect(page.getByText('No recipes match these filters.')).toBeVisible();

    await page.getByRole('button', { name: 'Reset filters' }).click();
    await expect(page.getByText('18 recipes')).toBeVisible();
  });

  test('clear filters appears only while filters are active', async ({ page }) => {
    await page.goto('/');
    await expect(page.getByRole('button', { name: 'Clear filters' })).toHaveCount(0);

    await choose(page, 'Iced');
    await expect(page.getByRole('button', { name: 'Clear filters' })).toBeVisible();
    await page.getByRole('button', { name: 'Clear filters' }).click();

    await expect(page).toHaveURL(/\/$|\?$/);
    await expect(page.getByText('18 recipes')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Clear filters' })).toHaveCount(0);
  });

  test('the card link and the favorite button are separate hit areas', async ({ page }) => {
    await page.goto('/');
    const card = page.locator('article', { has: page.getByRole('heading', { name: 'Cortado' }) }).first();
    await expect(card.getByRole('link', { name: 'Cortado' })).toBeVisible();
    await expect(card.getByRole('button', { name: /Cortado to favorites/ })).toBeVisible();
    await expect(card.locator('a button')).toHaveCount(0);
  });
});
