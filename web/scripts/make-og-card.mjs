// Renders the social/OpenGraph card (1200x630) from real type and the real logo.
//
// Why a script instead of a hand-made PNG: the card must use the same fonts and
// logo as the app, and a screenshot of real HTML keeps it reproducible. Run it
// after changing the logo, the wordmark or the tagline:
//
//   npm run og:card
//
// Output: src/app/opengraph-image.png, which Next.js serves automatically and
// announces through og:image / twitter:image.

import { chromium } from '@playwright/test';
import { readFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, '..');
const fontsDir = join(root, 'src/assets/fonts');
const outFile = join(root, 'src/app/opengraph-image.png');

const b64 = async (path) => (await readFile(path)).toString('base64');

const [manrope, icon] = await Promise.all([
  b64(join(fontsDir, 'manrope-latin.woff2')),
  b64(join(root, 'src/app/icon.png')),
]);

// Palette from docs/01-DESIGN-SYSTEM.md (navy glass amendment, 2026-12-09).
// The app has one appearance and no light mode, so the card must advertise the
// navy world: the same vertical gradient canvas and the same ink tokens.
const canvas = '#0B1538';
const canvasTop = '#123167';
const ink = '#FFFFFF';
const secondaryInk = '#DFECFC';
const mutedInk = '#B6C4DE';
const accentInk = '#5CBAFF';
const hairline = 'rgb(150 200 255 / 0.18)';
const shadowInk = 'rgb(0 0 0 / 0.45)';

const html = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8" />
<style>
  @font-face {
    font-family: 'Card Manrope';
    src: url(data:font/woff2;base64,${manrope}) format('woff2');
    font-weight: 400 600;
  }

  * { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; }
  body {
    width: 1200px;
    height: 630px;
    display: flex;
    align-items: center;
    gap: 64px;
    padding: 76px 80px;
    background: linear-gradient(180deg, ${canvasTop} 0%, ${canvas} 100%);
    font-family: 'Card Manrope', system-ui, sans-serif;
    color: ${ink};
    -webkit-font-smoothing: antialiased;
  }

  .mark {
    flex: 0 0 auto;
    width: 236px;
    height: 236px;
    border-radius: 52px;
    overflow: hidden;
    box-shadow:
      0 2px 0 rgba(255, 255, 255, 0.22) inset,
      0 24px 60px -18px ${shadowInk};
  }
  .mark img { display: block; width: 100%; height: 100%; }

  .copy { display: flex; flex-direction: column; gap: 22px; min-width: 0; }
  .eyebrow {
    font-family: 'Card Manrope', system-ui, sans-serif;
    font-weight: 500;
    font-size: 19px;
    letter-spacing: 0.18em;
    text-transform: uppercase;
    color: ${accentInk};
  }
  h1 {
    margin: 0;
    font-family: 'Card Manrope', system-ui, sans-serif;
    font-weight: 600;
    font-size: 108px;
    line-height: 0.98;
    letter-spacing: -0.035em;
    color: ${ink};
  }
  p {
    margin: 0;
    max-width: 620px;
    font-family: 'Card Manrope', system-ui, sans-serif;
    font-weight: 500;
    font-size: 31px;
    line-height: 1.45;
    color: ${secondaryInk};
  }
  .rule { width: 96px; height: 2px; background: ${hairline}; }
  .site {
    font-family: 'Card Manrope', system-ui, sans-serif;
    font-weight: 500;
    font-size: 19px;
    letter-spacing: 0.02em;
    color: ${mutedInk};
  }
</style>
</head>
<body>
  <div class="mark"><img alt="" src="data:image/png;base64,${icon}" /></div>
  <div class="copy">
    <div class="eyebrow">Recipe book</div>
    <h1>Cuppa</h1>
    <p>A recipe book and bench-side guide for home brewers who weigh what they pour.</p>
    <div class="rule"></div>
    <div class="site">cuppa-nine.vercel.app</div>
  </div>
</body>
</html>`;

const browser = await chromium.launch();
try {
  const page = await browser.newPage({
    viewport: { width: 1200, height: 630 },
    deviceScaleFactor: 1,
  });
  await page.setContent(html, { waitUntil: 'load' });
  await page.evaluate(() => document.fonts.ready);
  await page.screenshot({ path: outFile, type: 'png' });
} finally {
  await browser.close();
}

const bytes = (await readFile(outFile)).length;
console.log(`wrote ${outFile} (${bytes} bytes, 1200x630)`);
