import { chromium } from 'playwright';
import { mkdirSync } from 'node:fs';

const BASE = process.env.BASE || 'http://localhost:4313';
const OUT = process.env.OUT || 'glass-shots';
const SHOTS = [
  ['/', 'explore', 1440, 900],
  ['/', 'explore', 390, 844],
  ['/recipes/hoffmann-ultimate-v60', 'recipe', 1440, 900],
  ['/settings', 'settings', 1440, 900],
];

mkdirSync(OUT, { recursive: true });
const browser = await chromium.launch();
for (const [route, name, w, h] of SHOTS) {
  for (const theme of ['light', 'dark']) {
    const ctx = await browser.newContext({ viewport: { width: w, height: h } });
    const page = await ctx.newPage();
    await page.addInitScript((t) => {
      localStorage.setItem('cuppa.settings.v1', JSON.stringify({ theme: t, sound: true }));
    }, theme);
    await page.goto(BASE + route, { waitUntil: 'networkidle' });
    await page.waitForTimeout(400);
    const file = `${OUT}/${name}-${w}-${theme}.png`;
    await page.screenshot({ path: file });
    const applied = await page.evaluate(() => document.documentElement.getAttribute('data-theme'));
    console.log(`${file}  theme=${applied}`);
    await ctx.close();
  }
}
await browser.close();
