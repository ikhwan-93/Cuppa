import { defineConfig, devices } from '@playwright/test';

/**
 * Screenshot capture for doc 06 §0.
 *
 * Kept separate from the functional config on purpose: it binds the same port,
 * so the two must never run at the same time. Run it with
 * `npx playwright test -c playwright.screenshots.config.ts`.
 */
const port = 3100;
const baseURL = `http://127.0.0.1:${port}`;

export default defineConfig({
  testDir: './tests/screenshots',
  fullyParallel: false,
  workers: 1,
  forbidOnly: !!process.env.CI,
  reporter: 'list',
  use: {
    baseURL,
    trace: 'off',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    command: `npm run build && npm run start -- --port ${port}`,
    url: baseURL,
    reuseExistingServer: !process.env.CI,
    timeout: 300_000,
  },
});
