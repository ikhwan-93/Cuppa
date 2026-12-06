import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, test } from 'vitest';

const cssPath = fileURLToPath(new URL('../../src/app/globals.css', import.meta.url));
const css = readFileSync(cssPath, 'utf8');

function block(selector: string): string {
  const start = css.indexOf(selector);
  expect(start, `missing block ${selector}`).toBeGreaterThanOrEqual(0);
  const open = css.indexOf('{', start);
  let depth = 0;
  for (let index = open; index < css.length; index += 1) {
    const char = css[index];
    if (char === '{') depth += 1;
    if (char === '}') {
      depth -= 1;
      if (depth === 0) return css.slice(open + 1, index);
    }
  }
  throw new Error(`unterminated block ${selector}`);
}

const light = block('@theme {');
const dark = block(':root[data-theme=\'dark\']');

const LIGHT_HEX: Record<string, string> = {
  canvas: '#F3EDE2',
  surface: '#FAF5EB',
  raised: '#FFFBF4',
  recessed: '#EAE0D1',
  ink: '#291C16',
  secondaryInk: '#55443A',
  mutedInk: '#68564A',
  accentInk: '#754922',
  accentFill: '#805026',
  onAccent: '#FFFBF4',
  selected: '#EFDFCA',
  controlLine: '#8E796A',
  hairline: '#D8CABA',
  errorInk: '#8A382F',
  successInk: '#3E6248',
  shadowInk: '#291C16',
};

const DARK_HEX: Record<string, string> = {
  canvas: '#1D1613',
  surface: '#2A201B',
  raised: '#352821',
  recessed: '#211915',
  ink: '#FAEEE0',
  secondaryInk: '#D8C2B1',
  mutedInk: '#BCA596',
  accentInk: '#E3B482',
  accentFill: '#E3B482',
  onAccent: '#2A201B',
  selected: '#493426',
  controlLine: '#987D6D',
  hairline: '#514035',
  errorInk: '#F3A99C',
  successInk: '#AFCCA9',
  shadowInk: '#080504',
};

describe('color tokens', () => {
  test.each(Object.entries(LIGHT_HEX))('light %s uses the doc 01 hex', (role, hex) => {
    expect(light).toContain(`--color-${role}: ${hex};`);
  });

  test.each(Object.entries(DARK_HEX))('dark %s uses the doc 01 hex', (role, hex) => {
    expect(dark).toContain(`--color-${role}: ${hex};`);
  });

  test('no framework-generated colors are declared', () => {
    expect(css).not.toMatch(/--(?:color-)?(?:blue|red|green|slate|gray|zinc|neutral|stone|amber|emerald)-\d/);
  });
});

describe('shape and elevation tokens', () => {
  test('radii are control 8, card 12, featured 16, overlay 20', () => {
    expect(light).toContain('--radius-control: 8px;');
    expect(light).toContain('--radius-card: 12px;');
    expect(light).toContain('--radius-featured: 16px;');
    expect(light).toContain('--radius-overlay: 20px;');
  });

  test('light elevation uses both directional layers', () => {
    expect(light).toMatch(/--shadow-e1:[^;]*0 1px 2px[^;]*0 4px 10px/);
    expect(light).toMatch(/--shadow-e2:[^;]*0 2px 4px[^;]*0 8px 20px/);
    expect(light).toMatch(/--shadow-e3:[^;]*0 4px 8px[^;]*0 16px 36px/);
  });

  test('dark elevation uses the single dark layers', () => {
    expect(dark).toMatch(/--shadow-e1:[^;]*0 2px 6px/);
    expect(dark).toMatch(/--shadow-e2:[^;]*0 4px 12px/);
    expect(dark).toMatch(/--shadow-e3:[^;]*0 8px 24px/);
  });

  test('paper faces keep the 1px top highlight in both themes', () => {
    expect(css).toMatch(/inset 0 1px 0/);
    expect(dark).toMatch(/--paper-highlight:[^;]*0\.07/);
  });
});

describe('type tokens', () => {
  test('the three families map to bundled fonts with documented fallbacks', () => {
    expect(css).toContain('Georgia');
    expect(css).toContain('system-ui');
    expect(css).toContain('ui-monospace');
    expect(css).toMatch(/--font-display:[^;]*var\(--font-playfair\)/);
    expect(css).toMatch(/--font-sans:[^;]*var\(--font-manrope\)/);
    expect(css).toMatch(/--font-mono:[^;]*var\(--font-plex-mono\)/);
  });

  test('numeric styles use tabular lining figures', () => {
    expect(css).toContain('tabular-nums lining-nums');
  });
});

describe('motion tokens', () => {
  test('durations are 100/140/200/140 ms on the shared curve', () => {
    expect(light).toContain('--duration-gesture: 100ms;');
    expect(light).toContain('--duration-color: 140ms;');
    expect(light).toContain('--duration-modal-in: 200ms;');
    expect(light).toContain('--duration-modal-out: 140ms;');
    expect(light).toContain('--ease-standard: cubic-bezier(0.2, 0, 0, 1);');
  });

  test('reduced motion removes positional and scale motion', () => {
    expect(css).toContain('@media (prefers-reduced-motion: reduce)');
  });
});

describe('tactile surfaces', () => {
  test('linen and fiber tiles are static 64px data-URI tiles', () => {
    expect(css).toContain('--texture-linen:');
    expect(css).toContain('--texture-fiber:');
    expect(css).toMatch(/data:image\/svg\+xml/);
    expect(css).toMatch(/width='64' height='64'|width="64" height="64"/);
  });

  test('texture opacity stays within the doc 01 ceilings', () => {
    expect(light).toContain('--texture-linen-opacity: 0.035;');
    expect(light).toContain('--texture-fiber-opacity: 0.018;');
    expect(dark).toContain('--texture-linen-opacity: 0.022;');
    expect(dark).toContain('--texture-fiber-opacity: 0.014;');
  });

  test('textures are omitted under forced colors and increased contrast', () => {
    expect(css).toMatch(/@media[^{]*\(forced-colors: active\)/);
    expect(css).toContain('(prefers-contrast: more)');
  });
});

describe('focus and hit targets', () => {
  test('focus is a 2px accent outline with a 2px gap', () => {
    expect(css).toMatch(/outline:\s*2px solid var\(--color-accentInk\)/);
    expect(css).toMatch(/outline-offset:\s*2px/);
  });

  test('controls keep a 48px minimum target', () => {
    expect(css).toContain('min-height: 48px');
    expect(css).toContain('min-width: 48px');
  });
});
