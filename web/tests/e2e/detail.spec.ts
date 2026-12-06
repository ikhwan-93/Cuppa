import { expect, test } from '@playwright/test';

test.describe('recipe detail', () => {
  test('pour-over detail shows cumulative and per-pour targets, and none for actions', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    await expect(page.getByRole('heading', { level: 1, name: 'Hoffmann Ultimate V60' })).toBeVisible();

    const schedule = page.getByRole('region', { name: 'Pour schedule' });
    await expect(schedule.getByText('Scale target').first()).toBeVisible();
    await expect(schedule.getByText('This pour').first()).toBeVisible();

    const bloom = schedule.locator('li', { hasText: 'Bloom' });
    await expect(bloom).toContainText('60');
    await expect(bloom).toContainText('Scale target');
    await expect(bloom).toContainText('This pour');

    const settle = schedule.locator('li', { hasText: 'Settle the bed' });
    await expect(settle.getByText('No water target')).toBeVisible();
    await expect(settle.getByText('Scale target')).toHaveCount(0);
  });

  test('at a glance separates brew water from ice and discloses the volume estimate', async ({ page }) => {
    await page.goto('/recipes/philocoffea-iced-v60');
    const glance = page.getByRole('region', { name: 'At a glance' });
    await expect(glance.getByText('Hot water', { exact: true })).toBeVisible();
    await expect(glance.getByText('Ice', { exact: true })).toBeVisible();
    await expect(glance.getByText('Hot water, estimated volume')).toBeVisible();
    await expect(glance.getByText(/1 g ≈ 1 mL/)).toBeVisible();
  });

  test('espresso detail shows yield and the stop-at-target label without a pour schedule', async ({ page }) => {
    await page.goto('/recipes/cortado');
    await expect(page.getByText('Stop at target weight').first()).toBeVisible();
    await expect(page.getByRole('region', { name: 'Pour schedule' })).toHaveCount(0);
    await expect(page.getByText(/The timer cannot sense yield/)).toBeVisible();
  });

  test('dose field refuses invalid text, marks the preview stale and blocks Start', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const dose = page.getByLabel('Coffee dose (g)');
    await expect(dose).toHaveValue('30');

    await dose.fill('500');
    await dose.blur();
    await expect(page.getByText('Enter a dose between 5–100 g.')).toBeVisible();
    await expect(page.getByText('The figures below are stale until the dose is valid.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Start guided brew' })).toBeDisabled();

    await dose.fill('21.75');
    await dose.blur();
    await expect(page.getByText(/at most one decimal/)).toBeVisible();

    await dose.fill('21,7');
    await expect(page.getByRole('button', { name: 'Start guided brew' })).toBeEnabled();
    await expect(page.getByText('The figures below are stale until the dose is valid.')).toHaveCount(0);
  });

  test('stepper clamps at the bounds and reset returns to the base dose', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const dose = page.getByLabel('Coffee dose (g)');

    await page.getByRole('button', { name: 'Increase dose by 0.5 g' }).click();
    await expect(dose).toHaveValue('30.5');

    await page.getByRole('button', { name: 'Reset dose' }).click();
    await expect(dose).toHaveValue('30');

    for (let i = 0; i < 5; i += 1) {
      await page.getByRole('button', { name: 'Decrease dose by 0.5 g' }).click();
    }
    await expect(dose).toHaveValue('27.5');

    await dose.fill('100');
    await page.getByRole('button', { name: 'Increase dose by 0.5 g' }).click();
    await expect(dose).toHaveValue('100');
  });

  test('scaling recalculates the pour targets from the dose', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const dose = page.getByLabel('Coffee dose (g)');
    await dose.fill('15');

    const schedule = page.getByRole('region', { name: 'Pour schedule' });
    const bloom = schedule.locator('li', { hasText: 'Bloom' });
    await expect(bloom).toContainText('30');

    const mainPour = schedule.locator('li', { hasText: 'Main pour' });
    await expect(mainPour).toContainText('150');
    await expect(mainPour).toContainText('120');
  });

  test('a dose typed before the page hydrates is adopted', async ({ page }) => {
    // Delay the client bundles so the field is interactive before hydration,
    // which is what a slow connection does to a real visitor.
    await page.route('**/_next/static/chunks/**', async (route) => {
      await new Promise((resolve) => setTimeout(resolve, 1500));
      await route.continue();
    });

    await page.goto('/recipes/hoffmann-ultimate-v60', { waitUntil: 'domcontentloaded' });
    const dose = page.getByLabel('Coffee dose (g)');
    await dose.fill('15');

    // The field must not show one dose while the figures describe another.
    await expect(dose).toHaveValue('15');
    const schedule = page.getByRole('region', { name: 'Pour schedule' });
    await expect(schedule.locator('li', { hasText: 'Bloom' })).toContainText('30');
  });

  test('attribution is collapsed and source links open in a new tab', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const attribution = page.getByRole('region', { name: 'Attribution' });
    await expect(attribution.getByText('Published baseline')).toBeVisible();

    await attribution.locator('summary').click();
    const source = attribution.getByRole('link', { name: 'The Ultimate V60 Technique' });
    await expect(source).toHaveAttribute('target', '_blank');
    await expect(source).toHaveAttribute('rel', 'noopener noreferrer');
    await expect(source).toHaveAttribute('href', /^https:\/\//);
    await expect(attribution.getByText('Source links open in a new tab.')).toBeVisible();
  });

  test('duplicate is offered for curated recipes and links to the editor', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const duplicate = page.getByRole('link', { name: 'Duplicate' });
    await expect(duplicate).toHaveAttribute('href', '/my-recipes/new?from=hoffmann-ultimate-v60');
  });
});
