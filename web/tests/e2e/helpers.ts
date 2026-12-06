import type { Page } from '@playwright/test';

/** Collects console errors, warnings and uncaught exceptions for a page. */
export function watchConsole(page: Page): string[] {
  const problems: string[] = [];
  page.on('console', (message) => {
    const type = message.type();
    if (type === 'error' || type === 'warning') problems.push(`${type}: ${message.text()}`);
  });
  page.on('pageerror', (error) => {
    problems.push(`pageerror: ${error.message}`);
  });
  return problems;
}

export function hydrationProblems(problems: readonly string[]): string[] {
  return problems.filter((entry) => /hydrat|did not match|server rendered|text content/i.test(entry));
}

export function uncaughtProblems(problems: readonly string[]): string[] {
  return problems.filter((entry) => entry.startsWith('pageerror:'));
}

/** Makes `localStorage` throw, as a browser with storage blocked would. */
export async function blockStorage(page: Page): Promise<void> {
  await page.addInitScript(() => {
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      get() {
        throw new DOMException('Storage is blocked', 'SecurityError');
      },
    });
  });
}

export const VALID_CUSTOM_RECIPE = {
  id: 'custom-3f2504e0-4f89-41d3-9a0c-0305e82c3301',
  title: 'Imported pour',
  summary: 'Imported from a backup file.',
  category: 'pour-over',
  temperature: 'hot',
  doseGrams: 20,
  preparation: ['Rinse the filter.'],
  assembly: ['Serve.'],
  createdAt: '2026-01-01T00:00:00.000Z',
  updatedAt: '2026-01-02T00:00:00.000Z',
  method: {
    brewer: 'v60',
    hotWaterGrams: 300,
    waterTempCelsius: 94,
    grind: 'medium-fine',
    durationSeconds: 180,
    stages: [
      {
        atSeconds: 0,
        kind: 'pour',
        label: 'Bloom',
        instruction: 'Wet the bed.',
        cumulativeWaterGrams: 300,
      },
    ],
  },
} as const;

export function backupJson(recipes: readonly unknown[] = [VALID_CUSTOM_RECIPE]): string {
  return JSON.stringify({
    format: 'cuppa-backup',
    schemaVersion: 1,
    exportedAt: '2026-02-01T00:00:00.000Z',
    recipes,
    favoriteIds: [],
  });
}
