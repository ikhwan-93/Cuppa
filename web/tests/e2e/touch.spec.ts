import { expect, test, type Locator, type Page } from '@playwright/test';

/**
 * Touch behaviour. Every other spec runs with a desktop pointer, so nothing
 * here was measured before: whether a tapped control keeps its hover surface,
 * whether a double tap can zoom the page, and whether a control is big enough
 * for a wet finger.
 *
 * `isMobile` is deliberately not set: Playwright does not support it in
 * Firefox, and `hasTouch` is what these gates need.
 */

test.use({ hasTouch: true, viewport: { width: 390, height: 844 } });

function surfaceOf(locator: Locator): Promise<{ backgroundColor: string; backgroundImage: string }> {
  return locator.evaluate((element) => {
    const style = getComputedStyle(element);
    return { backgroundColor: style.backgroundColor, backgroundImage: style.backgroundImage };
  });
}

function touchActionOf(locator: Locator): Promise<string> {
  return locator.evaluate((element) => getComputedStyle(element).touchAction);
}

/** Every `:hover` rule that is not inside an `@media (hover: hover)` block. */
function ungatedHoverSelectors(page: Page): Promise<string[]> {
  return page.evaluate(() => {
    const found: string[] = [];
    const walk = (rules: CSSRuleList, gated: boolean): void => {
      for (const rule of Array.from(rules)) {
        const node = rule as CSSRule & {
          cssRules?: CSSRuleList;
          media?: MediaList;
          selectorText?: string;
        };
        // A style rule is checked before any grouping rule: Chromium exposes
        // `cssRules` on a style rule for CSS nesting, so descending first would
        // skip every selector in the sheet.
        if (typeof node.selectorText === 'string') {
          if (node.selectorText.includes(':hover') && !gated) found.push(node.selectorText);
          if (node.cssRules !== undefined && node.cssRules.length > 0) walk(node.cssRules, gated);
          continue;
        }
        if (node.cssRules !== undefined) {
          const isHover =
            node.media !== undefined && node.media.mediaText.replace(/\s+/g, '').includes('hover:hover');
          walk(node.cssRules, gated || isHover);
        }
      }
    };
    for (const sheet of Array.from(document.styleSheets)) {
      try {
        walk(sheet.cssRules, false);
      } catch {
        /* a cross-origin sheet cannot be read; none is expected */
      }
    }
    return found;
  });
}

/** Waits for a resting state, so a colour is not read mid-transition. */
async function settle(page: Page): Promise<void> {
  await page.evaluate(async () => {
    const idle = (): boolean =>
      document.getAnimations().every((animation) => animation.playState !== 'running');
    const frame = (): Promise<void> =>
      new Promise((resolve) => {
        requestAnimationFrame(() => resolve());
      });
    const deadline = performance.now() + 3000;
    let stable = 0;
    while (performance.now() < deadline && stable < 4) {
      await frame();
      stable = idle() ? stable + 1 : 0;
    }
  });
}

test.describe('touch', () => {
  test('no hover surface applies on a touch device', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    expect(await ungatedHoverSelectors(page)).toEqual([]);
  });

  test('a tapped control returns to its resting surface', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const favourite = page.getByRole('button', { name: /favorites$/ });
    await expect(favourite).toBeVisible();
    // The control is disabled until the library finishes reading, and a
    // disabled button carries the recessed surface, not the resting one.
    await expect(favourite).toBeEnabled();
    await settle(page);
    const resting = await surfaceOf(favourite);

    await favourite.tap();
    const toggled = page.getByRole('button', { name: /favorites$/ });
    await expect(toggled).toHaveAttribute('aria-pressed', 'true');

    expect(await surfaceOf(toggled)).toEqual(resting);
  });

  test('controls allow no double-tap zoom', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const start = page.getByRole('button', { name: 'Start guided brew' });
    await expect(start).toBeVisible();
    expect(await touchActionOf(start)).toBe('manipulation');

    const links = page.locator('.text-link');
    expect(await links.count()).toBeGreaterThan(0);
    expect(await touchActionOf(links.first())).toBe('manipulation');

    await page.goto('/settings');
    const options = page.locator('.segmented-option');
    expect(await options.count()).toBeGreaterThan(0);
    expect(await touchActionOf(options.first())).toBe('manipulation');
  });

  for (const path of ['/my-recipes/new', '/settings', '/recipes/hoffmann-ultimate-v60']) {
    test(`no control on ${path} can trigger an auto-zoom`, async ({ page }) => {
      await page.goto(path);
      // The editor renders its fields after hydration.
      await page.locator('input, textarea, select').first().waitFor({ state: 'attached' });
      const sizes = await page.evaluate(() =>
        Array.from(document.querySelectorAll('input, textarea, select')).map((element) => ({
          tag: element.tagName.toLowerCase(),
          size: Number.parseFloat(getComputedStyle(element).fontSize),
        })),
      );
      // A control under 16px makes iOS Safari zoom the page when it is focused.
      expect(sizes.length).toBeGreaterThanOrEqual(path === '/my-recipes/new' ? 5 : 1);
      for (const control of sizes) {
        expect(control.size, `${control.tag} font-size`).toBeGreaterThanOrEqual(16);
      }
    });
  }

  test('brew controls stay tappable while running', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start guided brew' }).tap();
    await expect(page).toHaveURL(/\/brew$/);
    await page.getByRole('button', { name: 'Start', exact: true }).tap();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();

    // Layout size, not the bounding box: doc 01's press feedback scales a
    // control to 0.98 while it is held, which shrinks the transformed box
    // (48.26px becomes 47.30px) without changing the tap target's geometry.
    for (const name of ['Pause', 'Finish brew']) {
      const size = await page.getByRole('button', { name }).evaluate((element) => ({
        width: (element as HTMLElement).offsetWidth,
        height: (element as HTMLElement).offsetHeight,
      }));
      expect(size.width, `${name} width`).toBeGreaterThanOrEqual(48);
      expect(size.height, `${name} height`).toBeGreaterThanOrEqual(48);
    }
  });

  test('the viewport opts into safe-area insets and keeps zoom available', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const content = await page.locator('meta[name="viewport"]').getAttribute('content');
    expect(content ?? '').toContain('width=device-width');
    expect(content ?? '').toContain('initial-scale=1');
    // Without viewport-fit=cover every env(safe-area-inset-*) is 0 on iOS.
    expect(content ?? '').toContain('viewport-fit=cover');
    expect(content ?? '').not.toContain('user-scalable=no');
    expect(content ?? '').not.toContain('maximum-scale');
  });

  test('the live-brew marker is set only while a brew is live', async ({ page }) => {
    const root = page.locator('html');

    await page.goto('/brew');
    await expect(page.getByRole('heading', { level: 1, name: 'No active brew' })).toBeVisible();
    await expect(root).not.toHaveAttribute('data-brew-live');

    await page.goto('/recipes/hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start guided brew' }).tap();
    await expect(page).toHaveURL(/\/brew$/);
    await expect(root).not.toHaveAttribute('data-brew-live');

    await page.getByRole('button', { name: 'Start', exact: true }).tap();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    await expect(root).toHaveAttribute('data-brew-live', '');

    await page.getByRole('button', { name: 'Finish brew' }).tap();
    await expect(page.getByRole('button', { name: 'Back to recipe' })).toBeVisible();
    await expect(root).not.toHaveAttribute('data-brew-live');
  });

  test('pull-to-refresh is contained while a brew is live', async ({ page }) => {
    const overscroll = (): Promise<string> =>
      page.evaluate(() =>
        getComputedStyle(document.documentElement).getPropertyValue('overscroll-behavior-y').trim(),
      );

    await page.goto('/brew');
    await expect(page.getByRole('heading', { level: 1, name: 'No active brew' })).toBeVisible();
    const resting = await overscroll();
    // Playwright's WebKit build does not implement overscroll-behavior, so
    // there is no computed value to measure there.
    test.skip(resting === '', 'this engine does not implement overscroll-behavior');
    expect(resting).toBe('auto');

    await page.goto('/recipes/hoffmann-ultimate-v60');
    await page.getByRole('button', { name: 'Start guided brew' }).tap();
    await expect(page).toHaveURL(/\/brew$/);
    expect(await overscroll()).toBe('auto');

    await page.getByRole('button', { name: 'Start', exact: true }).tap();
    await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    expect(await overscroll()).toBe('contain');

    await page.getByRole('button', { name: 'Finish brew' }).tap();
    await expect(page.getByRole('button', { name: 'Back to recipe' })).toBeVisible();
    expect(await overscroll()).toBe('auto');
  });

  test('the page keeps its edges clear of the screen edge', async ({ page }) => {
    await page.goto('/recipes/hoffmann-ultimate-v60');
    const padding = await page.locator('.page-frame').first().evaluate((element) => {
      const style = getComputedStyle(element);
      return { left: Number.parseFloat(style.paddingLeft), right: Number.parseFloat(style.paddingRight) };
    });
    expect(padding.left).toBeGreaterThanOrEqual(16);
    expect(padding.right).toBeGreaterThanOrEqual(16);
  });
});
