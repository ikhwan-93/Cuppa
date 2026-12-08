/**
 * Dev-time check of every provenance source link in the canonical catalog.
 *
 * Reads `shared/recipes.json` and never writes it: a dead link is reported for
 * editorial action, never silently replaced. Run by hand, not by the app; the
 * shipped application makes no network requests.
 *
 * Usage: node scripts/check-source-links.mjs [--browser] [reportPath]
 *
 * `--browser` re-checks every blocked link in headless Chromium, because a
 * server that refuses an automated client often serves a human browser fine.
 */
import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const USER_AGENT =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const TIMEOUT_MS = 20_000;

const catalogPath = fileURLToPath(new URL('../../shared/recipes.json', import.meta.url));
const args = process.argv.slice(2);
const useBrowser = args.includes('--browser');
const reportPath = args.find((arg) => !arg.startsWith('--'));

const catalog = JSON.parse(readFileSync(catalogPath, 'utf8'));
const recipes = Array.isArray(catalog.recipes) ? catalog.recipes : catalog;

/** @type {{id: string, title: string, publisher: string, url: string}[]} */
const links = [];
for (const recipe of recipes) {
  const sources = recipe?.provenance?.sources;
  if (!Array.isArray(sources)) continue;
  for (const source of sources) {
    if (typeof source?.url === 'string') {
      links.push({
        id: recipe.id,
        title: String(source.title ?? ''),
        publisher: String(source.publisher ?? ''),
        url: source.url,
      });
    }
  }
}

/**
 * @param {string} url
 * @returns {Promise<{status: string, httpStatus: number | null, finalUrl: string, evidence: string}>}
 */
async function check(url) {
  try {
    const response = await fetch(url, {
      redirect: 'follow',
      signal: AbortSignal.timeout(TIMEOUT_MS),
      headers: { 'user-agent': USER_AGENT, accept: 'text/html,application/xhtml+xml,*/*' },
    });
    const httpStatus = response.status;
    const finalUrl = response.url;
    const redirected = response.redirected;
    const server = response.headers.get('server') ?? '';
    const body = httpStatus === 403 || httpStatus === 503 ? await response.text().catch(() => '') : '';
    await response.body?.cancel().catch(() => {});

    if (httpStatus >= 200 && httpStatus < 300) {
      return {
        status: redirected ? 'redirect' : 'ok',
        httpStatus,
        finalUrl,
        evidence: redirected ? `final ${finalUrl}` : 'direct',
      };
    }
    if (httpStatus === 401 || httpStatus === 403 || httpStatus === 429 || /cloudflare/i.test(server) || /just a moment/i.test(body)) {
      return { status: 'blocked', httpStatus, finalUrl, evidence: `HTTP ${httpStatus}${server ? ` (${server})` : ''}` };
    }
    if (httpStatus === 404 || httpStatus === 410) {
      return { status: 'dead', httpStatus, finalUrl, evidence: `HTTP ${httpStatus}` };
    }
    return { status: 'error', httpStatus, finalUrl, evidence: `HTTP ${httpStatus}` };
  } catch (error) {
    const reason = error instanceof Error ? `${error.name}: ${error.message}` : String(error);
    return { status: 'dead', httpStatus: null, finalUrl: url, evidence: reason };
  }
}

const results = [];
for (const link of links) {
  const outcome = await check(link.url);
  results.push({ ...link, ...outcome, browser: null });
  process.stdout.write(`${outcome.status.padEnd(8)} ${link.url}\n`);
}

/** @type {{url: string, status: number | null, title: string}[]} */
const browserChecks = [];
if (useBrowser) {
  const blocked = results.filter((entry) => entry.status === 'blocked');
  if (blocked.length > 0) {
    const { chromium } = await import('playwright');
    const browser = await chromium.launch({ headless: true });
    const context = await browser.newContext({ userAgent: USER_AGENT, locale: 'en-US' });
    for (const entry of blocked) {
      const page = await context.newPage();
      try {
        const response = await page.goto(entry.url, { waitUntil: 'domcontentloaded', timeout: 45_000 });
        const title = await page.title();
        entry.browser = { status: response?.status() ?? null, title: title.slice(0, 80) };
      } catch (error) {
        entry.browser = {
          status: null,
          title: error instanceof Error ? error.message.slice(0, 80) : String(error),
        };
      } finally {
        await page.close();
      }
      browserChecks.push({ url: entry.url, ...entry.browser });
      process.stdout.write(`browser  ${entry.browser.status ?? 'ERR'} ${entry.url}\n`);
    }
    await browser.close();
  }
}

const counts = results.reduce((acc, entry) => {
  acc[entry.status] = (acc[entry.status] ?? 0) + 1;
  return acc;
}, /** @type {Record<string, number>} */ ({}));

const browserFailures = results.filter(
  (entry) => entry.browser !== null && (entry.browser.status === null || entry.browser.status >= 400),
);
const needsAction = [
  ...results.filter((entry) => entry.status === 'dead' || entry.status === 'error'),
  ...browserFailures,
];
const blocked = results.filter((entry) => entry.status === 'blocked');

const lines = [
  '# Catalog source links — resolution check',
  '',
  `**Date:** ${new Date().toISOString().slice(0, 10)}`,
  `**Catalog:** \`shared/recipes.json\` (${recipes.length} recipes, ${links.length} source links)`,
  `**Method:** \`web/scripts/check-source-links.mjs\`${useBrowser ? ' --browser' : ''} — one \`GET\` per link, redirects followed, 20 s timeout, desktop Chrome \`User-Agent\`.${useBrowser ? ' Blocked links were re-checked in headless Chromium.' : ''}`,
  '',
  '| Result | Count |',
  '|---|---|',
  ...['ok', 'redirect', 'blocked', 'error', 'dead']
    .filter((key) => counts[key] !== undefined)
    .map((key) => `| ${key} | ${counts[key]} |`),
  '',
  '## Links',
  '',
  '| Recipe id | Publisher | Title | URL | Result | Evidence |',
  '|---|---|---|---|---|---|',
  ...results.map(
    (entry) =>
      `| \`${entry.id}\` | ${entry.publisher} | ${entry.title} | ${entry.url} | ${entry.status} | ${entry.evidence} |`,
  ),
  '',
  '## Needs editorial action',
  '',
  needsAction.length === 0
    ? 'None. Every link either resolved or was blocked by bot protection rather than failing.'
    : needsAction
        .map((entry) => {
          const browserNote =
            entry.browser === null
              ? ''
              : ` — headless Chromium got ${entry.browser.status ?? 'no response'} (“${entry.browser.title}”)`;
          return `- \`${entry.id}\` — ${entry.url} — ${entry.evidence}${browserNote}`;
        })
        .join('\n'),
  '',
  '## Blocked by bot protection (not proof of a dead link)',
  '',
  blocked.length === 0
    ? 'None.'
    : blocked
        .map((entry) => {
          const browserNote =
            entry.browser === null
              ? ''
              : ` — browser re-check: ${entry.browser.status ?? 'no response'} (“${entry.browser.title}”)`;
          return `- \`${entry.id}\` — ${entry.url} — ${entry.evidence}${browserNote}`;
        })
        .join('\n'),
  '',
  '## Reading this',
  '',
  '- `ok` — the URL returned 2xx directly.',
  '- `redirect` — the URL returned 2xx after at least one redirect; the final URL is in the evidence column.',
  '- `blocked` — the server refused an automated client (401/403/429 or a Cloudflare interstitial). A human browser may still reach it; confirm by hand before changing the catalog.',
  '- `error` — an unexpected status that is neither success nor a clear removal; retry before judging.',
  '- `dead` — 404/410, DNS failure, TLS failure or timeout.',
  '',
  'Doc 06 accepts links that **resolve or are flagged for editorial action**. Nothing in `shared/recipes.json` was modified by this check.',
  '',
];

const report = lines.join('\n');
if (reportPath) {
  writeFileSync(reportPath, report, 'utf8');
  process.stdout.write(`\nreport written: ${reportPath}\n`);
} else {
  process.stdout.write(`\n${report}`);
}

process.exit(needsAction.some((entry) => entry.status === 'dead') ? 1 : 0);
