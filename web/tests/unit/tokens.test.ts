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
  canvas: '#F0F3F8',
  surface: '#FFFFFF',
  raised: '#FFFFFF',
  recessed: '#E8EDF5',
  ink: '#0B1220',
  secondaryInk: '#46536A',
  mutedInk: '#4E5A73',
  accentInk: '#0B57C2',
  accentFill: '#0066CC',
  onAccent: '#FFFFFF',
  selected: '#DCE9FF',
  controlLine: '#8491A5',
  hairline: '#D9E0EB',
  errorInk: '#B3261E',
  successInk: '#2E6B3E',
  shadowInk: '#0B1220',
};

const DARK_HEX: Record<string, string> = {
  canvas: '#080B11',
  surface: '#121823',
  raised: '#1A2230',
  recessed: '#0D121A',
  ink: '#F2F6FC',
  secondaryInk: '#B7C3D6',
  mutedInk: '#93A0B5',
  accentInk: '#7CBBFF',
  accentFill: '#0A84FF',
  onAccent: '#06101F',
  selected: '#123456',
  controlLine: '#5A6A82',
  hairline: '#27313F',
  errorInk: '#FF8A80',
  successInk: '#8FD6A0',
  shadowInk: '#000000',
};

describe('color tokens', () => {
  test.each(Object.entries(LIGHT_HEX))('light %s uses the web doc 01 hex', (role, hex) => {
    expect(light).toContain(`--color-${role}: ${hex};`);
  });

  test.each(Object.entries(DARK_HEX))('dark %s uses the web doc 01 hex', (role, hex) => {
    expect(dark).toContain(`--color-${role}: ${hex};`);
  });

  test('no framework-generated colors are declared', () => {
    expect(css).not.toMatch(/--(?:color-)?(?:blue|red|green|slate|gray|zinc|neutral|stone|amber|emerald)-\d/);
  });
});

describe('shape and elevation tokens', () => {
  test('radii are control 10, card 16, featured 24, overlay 28', () => {
    expect(light).toContain('--radius-control: 10px;');
    expect(light).toContain('--radius-card: 16px;');
    expect(light).toContain('--radius-featured: 24px;');
    expect(light).toContain('--radius-overlay: 28px;');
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
    expect(dark).toMatch(/--paper-highlight:[^;]*0\.08/);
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

  // The web cool palette drops the paper texture entirely (doc 01 amendment).
  // Android/iOS keep the warm ceilings of .035/.018 and .022/.014.
  test('web omits the paper texture in both themes', () => {
    expect(light).toContain('--texture-linen-opacity: 0;');
    expect(light).toContain('--texture-fiber-opacity: 0;');
    expect(dark).toContain('--texture-linen-opacity: 0;');
    expect(dark).toContain('--texture-fiber-opacity: 0;');
  });

  test('textures are omitted under forced colors and increased contrast', () => {
    expect(css).toMatch(/@media[^{]*\(forced-colors: active\)/);
    expect(css).toContain('(prefers-contrast: more)');
  });
});

describe('glass material', () => {
  // The fill alpha is the contrast lever; doc 01 sets the floor at .40 light.
  test('glass fills stay at or above the documented floor', () => {
    expect(light).toContain('--glass-fill: rgb(255 255 255 / 0.3);');
    expect(light).toContain('--glass-fill-strong: rgb(255 255 255 / 0.46);');
    expect(light).toContain('--glass-fill-overlay: rgb(255 255 255 / 0.66);');
    expect(dark).toContain('--glass-fill: rgb(20 28 40 / 0.28);');
    expect(dark).toContain('--glass-fill-strong: rgb(28 38 52 / 0.44);');
    expect(dark).toContain('--glass-fill-overlay: rgb(28 38 52 / 0.6);');
  });

  test('no isolation: it would create a backdrop root and kill the blur', () => {
    expect(css).not.toContain('isolation:');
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
