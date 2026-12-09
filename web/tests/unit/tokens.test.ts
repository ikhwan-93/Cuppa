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

const theme = block('@theme {');

// Doc 01 §Color: one navy palette, no alternate scheme.
const NAVY_HEX: Record<string, string> = {
  canvas: '#0B1538',
  canvasTop: '#123167',
  surfaceOpaque: '#1C2E5A',
  raisedOpaque: '#1C2C50',
  overlayOpaque: '#0F193A',
  selectedOpaque: '#2A4282',
  ink: '#FFFFFF',
  secondaryInk: '#DFECFC',
  mutedInk: '#B6C4DE',
  accentInk: '#5CBAFF',
  accentFill: '#5CBAFF',
  onAccent: '#06122E',
  errorInk: '#FF8A80',
  successInk: '#8FD6A0',
  shadowInk: '#000000',
};

// The translucent faces are authored as rgb() with an alpha channel.
const NAVY_RGB: Record<string, string> = {
  surface: 'rgb(90 140 255 / 0.2)',
  raised: 'rgb(90 140 255 / 0.32)',
  overlay: 'rgb(16 26 60 / 0.72)',
  recessed: 'rgb(255 255 255 / 0.08)',
  selected: 'rgb(90 140 255 / 0.38)',
  controlLine: 'rgb(150 200 255 / 0.55)',
  hairline: 'rgb(150 200 255 / 0.18)',
};

describe('color tokens', () => {
  test.each(Object.entries(NAVY_HEX))('navy %s uses the web doc 01 hex', (role, hex) => {
    expect(theme).toContain(`--color-${role}: ${hex};`);
  });

  test.each(Object.entries(NAVY_RGB))('navy %s uses the web doc 01 rgb face', (role, value) => {
    expect(theme).toContain(`--color-${role}: ${value};`);
  });

  test('there is no second scheme block', () => {
    expect(css).not.toContain(":root[data-theme='dark']");
    expect(css).not.toContain('[data-theme=');
  });

  test('no framework-generated colors are declared', () => {
    expect(css).not.toMatch(/--(?:color-)?(?:blue|red|green|slate|gray|zinc|neutral|stone|amber|emerald)-\d/);
  });
});

describe('shape and elevation tokens', () => {
  test('radii are control 10, card 16, featured 24, overlay 28, chip and navBar 999', () => {
    expect(theme).toContain('--radius-control: 10px;');
    expect(theme).toContain('--radius-card: 16px;');
    expect(theme).toContain('--radius-featured: 24px;');
    expect(theme).toContain('--radius-overlay: 28px;');
    expect(theme).toContain('--radius-chip: 999px;');
    expect(theme).toContain('--radius-navBar: 999px;');
  });

  test('elevation uses the doc 01 navy shadow layers', () => {
    expect(theme).toMatch(/--shadow-e1:[^;]*0 2px 6px/);
    expect(theme).toMatch(/--shadow-e2:[^;]*0 4px 12px/);
    expect(theme).toMatch(/--shadow-e3:[^;]*0 8px 24px/);
  });

  test('faces keep the 1px top specular', () => {
    expect(css).toMatch(/inset 0 1px 0/);
    expect(theme).toMatch(/--paper-highlight:[^;]*0\.22/);
  });
});

describe('type tokens', () => {
  // Doc 01 §Type: two families, as the reference sets them — a high-contrast
  // serif for the display roles and Manrope for everything else. No monospace:
  // the reference's figures are sans (Task 2b measured this).
  test('the two families are Manrope and Playfair Display', () => {
    expect(css).toMatch(/--font-sans:\s*var\(--font-manrope\), system-ui, sans-serif;/);
    expect(css).toMatch(/--font-display:\s*var\(--font-playfair\), Georgia, serif;/);
    expect(css).not.toContain('--font-mono');
    expect(css).not.toContain('--font-plex-mono');
    expect(css).not.toContain('ui-monospace');
  });

  test('every font-family rule uses one of the two token families', () => {
    const families = [...css.matchAll(/font-family:\s*([^;]+);/g)].map((match) => (match[1] ?? '').trim());
    expect(families.length).toBeGreaterThan(0);
    for (const family of families) {
      expect(['var(--font-sans)', 'var(--font-display)']).toContain(family);
    }
  });

  test('the five display roles use the serif family', () => {
    for (const role of ['wordmark', 'display', 'recipe-title', 'section', 'card-title']) {
      const rule = css.match(new RegExp(`\\.type-${role}\\s*\\{[^}]*\\}`));
      expect(rule, `.type-${role}`).not.toBeNull();
      expect(rule?.[0]).toContain('font-family: var(--font-display)');
    }
  });

  test('numeric styles use tabular lining figures', () => {
    expect(css).toContain('tabular-nums lining-nums');
  });
});

describe('motion tokens', () => {
  test('durations are 100/140/200/140 ms on the shared curve', () => {
    expect(theme).toContain('--duration-gesture: 100ms;');
    expect(theme).toContain('--duration-color: 140ms;');
    expect(theme).toContain('--duration-modal-in: 200ms;');
    expect(theme).toContain('--duration-modal-out: 140ms;');
    expect(theme).toContain('--ease-standard: cubic-bezier(0.2, 0, 0, 1);');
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

  // Doc 01 §Color, Textures: linen 0, fiber 0 — no paper texture under glass.
  test('web omits the paper texture', () => {
    expect(theme).toContain('--texture-linen-opacity: 0;');
    expect(theme).toContain('--texture-fiber-opacity: 0;');
  });

  test('textures are omitted under forced colors and increased contrast', () => {
    expect(css).toMatch(/@media[^{]*\(forced-colors: active\)/);
    expect(css).toContain('(prefers-contrast: more)');
  });
});

describe('glass material', () => {
  // Doc 01 §Color: the three glass faces and the rim / specular recipe.
  test('the glass faces use the doc 01 navy values', () => {
    expect(theme).toContain('--glass-fill: rgb(90 140 255 / 0.2);');
    expect(theme).toContain('--glass-fill-strong: rgb(125 145 250 / 0.13);');
    expect(theme).toContain('--glass-fill-pill: rgb(31 46 89 / 0.92);');
    expect(theme).toContain('--glass-fill-overlay: rgb(16 26 60 / 0.72);');
    expect(theme).toContain('--glass-line: rgb(150 200 255 / 0.4);');
    expect(theme).toContain('--glass-spec-top: inset 0 1px 0 rgb(255 255 255 / 0.22);');
  });

  // Doc 01 §Color, floating-face rule: a floating glass face needs a
  // controlled fill, so the nav pill does not inherit the raised card's.
  test('the nav pill carries its own controlled fill', () => {
    expect(css).toMatch(/\.glass-pill\s*\{[^}]*background-color:\s*var\(--glass-fill-pill\)/);
  });

  test('web keeps the blur; no saturation boost (doc 01 bans it)', () => {
    expect(theme).toContain('--glass-blur: 24px;');
    expect(theme).not.toContain('--glass-saturate');
    expect(css).not.toMatch(/saturate\(/);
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
