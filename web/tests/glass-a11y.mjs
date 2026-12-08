import { chromium } from 'playwright';
import { writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const BASE = process.env.BASE || 'http://localhost:4313';
const ROUTES = ['/', '/recipes/flat-white', '/recipes/hoffmann-ultimate-v60', '/brew', '/my-recipes', '/settings'];
const VPS = [
  ['320', 320, 800], ['390', 390, 844], ['768', 768, 1024], ['1024', 1024, 900], ['1440', 1440, 900],
];
const out = [];
const log = (o) => { out.push(JSON.stringify(o)); };

const browser = await chromium.launch();

for (const [vpName, w, h] of VPS) {
  for (const theme of ['light', 'dark']) {
    const ctx = await browser.newContext({ viewport: { width: w, height: h } });
    const page = await ctx.newPage();
    await page.addInitScript((t) => localStorage.setItem('cuppa.settings.v1', JSON.stringify({ theme: t, sound: true })), theme);
    for (const route of ROUTES) {
      await page.goto(BASE + route, { waitUntil: 'networkidle' });
      await page.waitForTimeout(120);
      const data = await page.evaluate(() => {
        const q = (s) => Array.from(document.querySelectorAll(s));
        const h = q('h1,h2,h3,h4,h5,h6').map((e) => +e.tagName[1]);
        let orderOk = true, prev = 0;
        for (const lv of h) { if (prev && lv > prev + 1) { orderOk = false; break; } prev = lv; }
        const small = q('button, a, input:not([type=hidden]), select, textarea').map((el) => {
          const b = el.getBoundingClientRect();
          if (b.width === 0 && b.height === 0) return null;
          if (b.width < 44 || b.height < 44) return { tag: el.tagName.toLowerCase(), w: Math.round(b.width), h: Math.round(b.height), cls: (el.className || '').toString() };
          return null;
        }).filter(Boolean);
        return {
          main: q('main').length, h1: q('h1').length, orderOk,
          imgsNoAlt: q('img').filter((i) => !i.hasAttribute('alt')).length,
          nameless: q('button, a').filter((e) => !((e.getAttribute('aria-label') || e.getAttribute('aria-labelledby') || e.textContent || '').trim())).length,
          small: small.filter((s) => s.cls.indexOf('sr-only') < 0),
          sw: document.documentElement.scrollWidth, dw: document.documentElement.clientWidth,
        };
      });
      log({ vp: vpName, theme, route, ...data });

      try {
        await page.addScriptTag({ path: require.resolve('axe-core') });
        const res = await page.evaluate(async () => await window.axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] } }));
        if (res.violations.length) log({ vp: vpName, theme, route, axe: res.violations.map((v) => ({ id: v.id, n: v.nodes.length })) });
      } catch {}
    }
    await ctx.close();
  }
}

// Focus ring present on glass
{
  const ctx = await browser.newContext({ viewport: { width: 1024, height: 800 } });
  const page = await ctx.newPage();
  await page.goto(BASE + '/settings', { waitUntil: 'networkidle' });
  const rings = [];
  for (let i = 0; i < 8; i++) {
    await page.keyboard.press('Tab');
    const f = await page.evaluate(() => {
      const el = document.activeElement;
      if (!el || el === document.body) return null;
      const cs = getComputedStyle(el);
      return { tag: el.tagName.toLowerCase(), outline: cs.outlineWidth + ' ' + cs.outlineStyle, shadow: cs.boxShadow.slice(0, 40) };
    });
    if (f) rings.push(f);
  }
  log({ kind: 'focus', missing: rings.filter((r) => r.outline.indexOf('2px') < 0).length, n: rings.length });
  await ctx.close();
}

// Forced colours: glass must be opaque Canvas, texture gone
{
  const ctx = await browser.newContext({ viewport: { width: 390, height: 844 }, forcedColors: 'active' });
  const page = await ctx.newPage();
  for (const route of ['/', '/settings', '/recipes/hoffmann-ultimate-v60']) {
    await page.goto(BASE + route, { waitUntil: 'networkidle' });
    const d = await page.evaluate(() => {
      const card = document.querySelector('.glass-card, .glass-featured, .glass-raised');
      const cs = card ? getComputedStyle(card) : null;
      return {
        cardBg: cs ? cs.backgroundColor : 'none',
        backdrop: cs ? cs.backdropFilter : 'none',
        beforeDisplay: getComputedStyle(document.body, '::before').display,
        afterDisplay: getComputedStyle(document.body, '::after').display,
      };
    });
    log({ kind: 'forced', route, ...d });
  }
  await ctx.close();
}

// reduced motion leaves the material intact and stops positional motion
{
  const ctx = await browser.newContext({ viewport: { width: 390, height: 844 } });
  const page = await ctx.newPage();
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto(BASE + '/', { waitUntil: 'networkidle' });
  const d = await page.evaluate(() => {
    const card = document.querySelector('.glass-card, .glass-featured');
    const cs = card ? getComputedStyle(card) : null;
    return { cardBg: cs ? cs.backgroundColor : 'none', backdrop: cs ? cs.backdropFilter : 'none' };
  });
  log({ kind: 'reduced-motion', ...d });
  await ctx.close();
}

// Chromium drops prefers-reduced-transparency, so also confirm the rule is authored
{
  const ctx = await browser.newContext({ viewport: { width: 390, height: 844 } });
  const page = await ctx.newPage();
  await page.goto(BASE + '/', { waitUntil: 'networkidle' });
  const d = await page.evaluate(() => {
    let found = false;
    for (const sh of document.styleSheets) {
      try {
        for (const rule of sh.cssRules) {
          if (rule.conditionText && rule.conditionText.indexOf('prefers-reduced-transparency') >= 0) found = true;
        }
      } catch {}
    }
    return { reducedTransparencyRulePresent: found };
  });
  log({ kind: 'reduced-transparency-rule', ...d });
  await ctx.close();
}

await browser.close();
writeFileSync(process.env.OUT || 'glass-a11y.jsonl', out.join('\n'), 'utf8');
