import { expect, test, type Page } from '@playwright/test';
import { mkdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';
import { backupJson, VALID_CUSTOM_RECIPE } from '../e2e/helpers';

/**
 * Doc 06 §0 screenshot capture.
 *
 * Every scenario is seeded through `addInitScript` before navigation, so the
 * captures show the real app in a real state rather than a mock. Nothing here
 * edits the UI: findings go to the Task 6 report.
 */

const HERE = typeof __dirname === 'string' ? __dirname : process.cwd();
const REPO_ROOT = path.resolve(HERE, '..', '..', '..');
const OUT_DIR = path.join(REPO_ROOT, 'docs', 'superpowers', 'screenshots', '2026-12-07');

const CATALOG = JSON.parse(
  readFileSync(path.join(REPO_ROOT, 'shared', 'recipes.json'), 'utf8'),
) as { recipes: Record<string, unknown>[] };

type Theme = 'light' | 'dark';

interface Scenario {
  name: string;
  /** Extra `localStorage` entries, keyed by storage key. */
  seed?: () => Record<string, string>;
  open: (page: Page) => Promise<void>;
}

/** Replaces `__NOW__` with the page's own clock so a running session is fresh. */
function sessionSnapshot(
  recipeId: string,
  state: 'running' | 'paused' | 'finished',
  elapsedSeconds: number,
  doseTenths: number,
): string {
  const recipe = CATALOG.recipes.find((entry) => entry.id === recipeId);
  if (recipe === undefined) throw new Error(`unknown recipe ${recipeId}`);
  return JSON.stringify({
    version: 1,
    sessionId: `shot-${recipeId}-${state}`,
    state,
    recipe,
    doseTenths,
    elapsedMsAtSave: elapsedSeconds * 1000,
    savedWallEpochMs: '__NOW__',
    lastLogicalCueIndex: 0,
  });
}

const LIBRARY_WITH_ONE_RECIPE = JSON.stringify({
  revision: 1,
  recipes: [VALID_CUSTOM_RECIPE],
  favoriteIds: [],
});

const SCENARIOS: readonly Scenario[] = [
  {
    name: 'explore-unfiltered',
    open: async (page) => {
      await page.goto('/');
    },
  },
  {
    name: 'explore-iced-pourover',
    open: async (page) => {
      await page.goto('/?category=pour-over&temp=iced');
    },
  },
  {
    name: 'explore-favorites-empty',
    open: async (page) => {
      await page.goto('/?favorites=1');
    },
  },
  {
    name: 'detail-japanese-iced-21-7',
    open: async (page) => {
      await page.goto('/recipes/philocoffea-iced-v60');
      const dose = page.getByLabel('Coffee dose (g)', { exact: true });
      await dose.fill('21.7');
      // Blur so the capture shows the resting state; the focus ring is asserted
      // by the audit, and a valid dose shows no error on blur.
      await dose.blur();
    },
  },
  {
    name: 'detail-iced-spanish-latte-19-5',
    open: async (page) => {
      await page.goto('/recipes/iced-spanish-latte');
      const dose = page.getByLabel('Coffee dose (g)', { exact: true });
      await dose.fill('19.5');
      await dose.blur();
    },
  },
  {
    name: 'brew-pour-cue',
    seed: () => ({ 'cuppa.session.v1': sessionSnapshot('hoffmann-ultimate-v60', 'running', 50, 300) }),
    open: async (page) => {
      await page.goto('/brew');
      await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    },
  },
  {
    name: 'brew-action-cue',
    seed: () => ({ 'cuppa.session.v1': sessionSnapshot('hoffmann-ultimate-v60', 'running', 110, 300) }),
    open: async (page) => {
      await page.goto('/brew');
      await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
    },
  },
  {
    name: 'brew-paused',
    seed: () => ({ 'cuppa.session.v1': sessionSnapshot('hoffmann-ultimate-v60', 'paused', 50, 300) }),
    open: async (page) => {
      await page.goto('/brew');
      await expect(page.getByRole('button', { name: 'Resume' })).toBeVisible();
    },
  },
  {
    name: 'brew-finished',
    seed: () => ({ 'cuppa.session.v1': sessionSnapshot('hoffmann-ultimate-v60', 'finished', 210, 300) }),
    open: async (page) => {
      await page.goto('/brew');
      await expect(page.getByRole('button', { name: 'Start over' })).toBeVisible();
    },
  },
  {
    name: 'editor-new',
    open: async (page) => {
      await page.goto('/my-recipes/new');
      await expect(page.getByRole('heading', { level: 1, name: 'Add recipe' })).toBeVisible();
    },
  },
  {
    name: 'editor-invalid',
    open: async (page) => {
      await page.goto('/my-recipes/new');
      await page.getByRole('button', { name: 'Save recipe' }).click();
      await expect(page.getByRole('alert', { name: 'There is a problem' })).toBeVisible();
    },
  },
  {
    name: 'editor-edit',
    seed: () => ({ 'cuppa.library.v1': LIBRARY_WITH_ONE_RECIPE }),
    open: async (page) => {
      await page.goto(`/my-recipes/edit?id=${VALID_CUSTOM_RECIPE.id}`);
      await expect(page.getByRole('heading', { level: 1, name: 'Edit recipe' })).toBeVisible();
    },
  },
  {
    name: 'settings-import-preview',
    open: async (page) => {
      await page.goto('/settings');
      await page.locator('input[type="file"]').setInputFiles({
        name: 'cuppa-backup-2026-02-01.json',
        mimeType: 'application/json',
        buffer: Buffer.from(backupJson()),
      });
      await expect(page.getByRole('dialog')).toBeVisible();
    },
  },
  {
    name: 'my-recipes',
    seed: () => ({ 'cuppa.library.v1': LIBRARY_WITH_ONE_RECIPE }),
    open: async (page) => {
      await page.goto('/my-recipes');
      await expect(page.getByRole('heading', { level: 3, name: 'Imported pour' })).toBeVisible();
    },
  },
  {
    name: 'storage-corrupt',
    seed: () => ({ 'cuppa.library.v1': '{"revision":1,"recipes":[' }),
    open: async (page) => {
      await page.goto('/');
      await expect(page.getByText("Couldn't load your saved data.")).toBeVisible();
    },
  },
];

/** Captured at 390 and 1440 in both themes. */
const BOTH_THEMES: readonly string[] = [
  'explore-unfiltered',
  'detail-japanese-iced-21-7',
  'detail-iced-spanish-latte-19-5',
  'brew-pour-cue',
  'brew-finished',
  'editor-invalid',
  'settings-import-preview',
];

/** Extra light-theme widths, for the layout gate. */
const EXTRA_WIDTHS: readonly { scenario: string; width: number }[] = [
  { scenario: 'explore-unfiltered', width: 320 },
  { scenario: 'explore-unfiltered', width: 768 },
  { scenario: 'explore-unfiltered', width: 1024 },
  { scenario: 'detail-japanese-iced-21-7', width: 320 },
  { scenario: 'detail-japanese-iced-21-7', width: 768 },
  { scenario: 'detail-japanese-iced-21-7', width: 1024 },
];

interface Shot {
  width: number;
  theme: Theme;
}

function shotsFor(name: string): Shot[] {
  const shots: Shot[] = [];
  if (BOTH_THEMES.includes(name)) {
    for (const width of [390, 1440]) {
      for (const theme of ['light', 'dark'] as const) shots.push({ width, theme });
    }
  } else {
    shots.push({ width: 390, theme: 'light' });
  }
  for (const extra of EXTRA_WIDTHS) {
    if (extra.scenario === name) shots.push({ width: extra.width, theme: 'light' });
  }
  return shots;
}

/** Waits for fonts and for a resting state, so a capture is not mid-transition. */
async function settle(page: Page): Promise<void> {
  await page.waitForLoadState('networkidle');
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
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

async function capture(page: Page, scenario: Scenario, width: number, theme: Theme): Promise<void> {
  await page.setViewportSize({ width, height: 900 });

  const entries: [string, string][] = [
    ['cuppa.settings.v1', JSON.stringify({ theme, sound: true })],
    ...Object.entries(scenario.seed?.() ?? {}),
  ];
  await page.addInitScript((seeded: [string, string][]) => {
    // The placeholder is quoted inside the JSON; replacing it with the digits
    // only keeps `savedWallEpochMs` a number, which the snapshot schema requires.
    const now = String(Date.now());
    for (const [key, value] of seeded) {
      window.localStorage.setItem(key, value.replace('"__NOW__"', now));
    }
  }, entries);

  await scenario.open(page);
  await settle(page);

  // Chromium paints a sticky element at the current scroll offset when it
  // captures beyond the viewport, so a full-page capture taken from the top
  // shows the brew bar floating over the Scale card. Scrolling to the end first
  // lets the bar fall back to its place in the flow. The pinned behaviour
  // itself is covered by the audit's sticky-occlusion gate, not by a screenshot.
  await page.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight));
  await page.waitForTimeout(150);

  const file = path.join(OUT_DIR, `${scenario.name}__${width}__${theme}.png`);
  await page.screenshot({ path: file, fullPage: true });
  expect(statSync(file).size, `${scenario.name} ${width} ${theme} is empty`).toBeGreaterThan(0);
}

mkdirSync(OUT_DIR, { recursive: true });

for (const scenario of SCENARIOS) {
  for (const shot of shotsFor(scenario.name)) {
    test(`${scenario.name} at ${shot.width}px in ${shot.theme}`, async ({ page }) => {
      await capture(page, scenario, shot.width, shot.theme);
    });
  }
}
