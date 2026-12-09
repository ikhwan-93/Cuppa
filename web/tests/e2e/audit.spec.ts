import { expect, test, type Page } from '@playwright/test';

/**
 * Doc 06 gates that can be measured against the rendered page.
 *
 * Every assertion is named after the doc 06 section it enforces and every
 * failure message carries the element and the measured value, so a red run
 * says which gate broke and where. Nothing here is a visual judgement: the
 * passes that need eyes (copy, one-moment-per-screen, texture at reading
 * distance) stay in the report as remaining.
 *
 * Scope note on §1: doc 06 says "inspect computed gaps/paddings". Margins are
 * measured too, except where a margin is layout-derived (auto centring), whose
 * used value is not a spacing token.
 */

interface AuditResult {
  counts: {
    elements: number;
    textElements: number;
    interactive: number;
    icons: number;
    spacingValues: number;
    concentricPairs: number;
  };
  spacing: string[];
  tapTargets: string[];
  contrast: string[];
  composited: string[];
  borders: string[];
  icons: string[];
  type: string[];
  fonts: string[];
  layout: string[];
  occlusion: string[];
  clipping: string[];
  radii: string[];
  transitions: string[];
}

interface Route {
  path: string;
  name: string;
}

/**
 * Doc 01 §Color: one navy appearance. Tests stay parameterised by appearance
 * name so the evidence record says which theme each measurement covers, but
 * there is only one to measure.
 */
const THEMES = ['navy'] as const;

const ROUTES: readonly Route[] = [
  { path: '/', name: 'explore' },
  { path: '/recipes/philocoffea-iced-v60', name: 'detail-japanese-iced' },
  { path: '/recipes/iced-spanish-latte', name: 'detail-iced-spanish-latte' },
  { path: '/my-recipes', name: 'my-recipes' },
  { path: '/my-recipes/new', name: 'editor-new' },
  { path: '/brew', name: 'brew-empty' },
  { path: '/settings', name: 'settings' },
];

const WIDTHS: readonly number[] = [390, 1440];

/** Runs inside the page. Must not reference anything outside its own body. */
function auditPage(): AuditResult {
  interface Rgba {
    r: number;
    g: number;
    b: number;
    a: number;
  }

  const LIMIT = 30;
  const makeBucket = (): { items: string[]; add: (message: string) => void; finish: () => string[] } => {
    const items: string[] = [];
    let total = 0;
    return {
      items,
      add(message: string): void {
        total += 1;
        if (items.length < LIMIT) items.push(message);
      },
      finish(): string[] {
        return total > items.length ? [...items, `... and ${total - items.length} more`] : items;
      },
    };
  };

  const spacing = makeBucket();
  const tapTargets = makeBucket();
  const contrast = makeBucket();
  const composited = makeBucket();
  const borders = makeBucket();
  const icons = makeBucket();
  const type = makeBucket();
  const fonts = makeBucket();
  const layout = makeBucket();
  const clipping = makeBucket();
  const radii = makeBucket();
  const transitions = makeBucket();

  const describe = (el: Element): string => {
    const html = el as HTMLElement;
    const id = html.id !== '' ? `#${html.id}` : '';
    const rawClass = typeof html.className === 'string' ? html.className.trim() : '';
    const cls = rawClass === '' ? '' : `.${rawClass.split(/\s+/).slice(0, 3).join('.')}`;
    const text = (el.textContent ?? '').trim().replace(/\s+/g, ' ').slice(0, 40);
    return `${el.tagName.toLowerCase()}${id}${cls}${text === '' ? '' : ` "${text}"`}`;
  };

  const rectOf = (el: Element): DOMRect => el.getBoundingClientRect();

  const isHidden = (el: Element): boolean => {
    const style = getComputedStyle(el);
    if (style.display === 'none' || style.visibility === 'hidden') return true;
    const r = rectOf(el);
    if (r.width <= 0 || r.height <= 0) return true;
    // Visually hidden helpers (.sr-only) are 1x1 and clipped away.
    if (r.width <= 1 && r.height <= 1) return true;
    // A browser lays out the content of a closed <details> on demand, so its
    // boxes measure like visible ones even though nothing is painted.
    let node: Element | null = el;
    while (node !== null) {
      if (node.tagName.toLowerCase() === 'details' && !(node as HTMLDetailsElement).open) {
        const summary = node.querySelector(':scope > summary');
        if (summary === null || !summary.contains(el)) return true;
      }
      node = node.parentElement;
    }
    return false;
  };

  /** Painted: nothing drawn at zero opacity can be seen, so it is not a visual. */
  const isPainted = (el: Element): boolean => Number.parseFloat(getComputedStyle(el).opacity) > 0;

  const inSvg = (el: Element): boolean => el.closest('svg') !== null;

  const parseColor = (value: string): Rgba | null => {
    const trimmed = value.trim();
    const rgb = /^rgba?\(([^)]+)\)$/.exec(trimmed);
    if (rgb !== null) {
      const parts = (rgb[1] ?? '').split(/[\s,/]+/).filter((part) => part !== '');
      if (parts.length < 3) return null;
      const r = Number.parseFloat(parts[0] ?? '');
      const g = Number.parseFloat(parts[1] ?? '');
      const b = Number.parseFloat(parts[2] ?? '');
      const a = parts.length > 3 ? Number.parseFloat(parts[3] ?? '1') : 1;
      if (![r, g, b, a].every((n) => Number.isFinite(n))) return null;
      return { r, g, b, a };
    }
    const hex = /^#([0-9a-f]{6})$/i.exec(trimmed);
    if (hex !== null) {
      const digits = hex[1] ?? '';
      return {
        r: Number.parseInt(digits.slice(0, 2), 16),
        g: Number.parseInt(digits.slice(2, 4), 16),
        b: Number.parseInt(digits.slice(4, 6), 16),
        a: 1,
      };
    }
    return null;
  };

  const channel = (value: number): number => {
    const n = value / 255;
    return n <= 0.04045 ? n / 12.92 : Math.pow((n + 0.055) / 1.055, 2.4);
  };

  /** Splits at top-level commas only; `cubic-bezier(...)` and gradients nest. */
  const splitTopLevel = (value: string): string[] => {
    const parts: string[] = [];
    let depth = 0;
    let current = '';
    for (const character of value) {
      if (character === '(') depth += 1;
      if (character === ')') depth -= 1;
      if (character === ',' && depth === 0) {
        parts.push(current);
        current = '';
        continue;
      }
      current += character;
    }
    parts.push(current);
    return parts.map((part) => part.trim()).filter((part) => part !== '');
  };

  /**
   * A flat single-colour wash — `linear-gradient(c, c)` — is the hover/press
   * overlay doc 06 §2 asks to be measured after compositing, so it is
   * composited rather than reported as unmeasurable. Any other image (a url,
   * a multi-colour gradient) stays unverified.
   */
  const flatWash = (image: string): Rgba | null => {
    const layers = splitTopLevel(image);
    if (layers.length !== 1) return null;
    const match = /^linear-gradient\(([\s\S]+)\)$/.exec(layers[0] ?? '');
    if (match === null) return null;
    const stops = splitTopLevel(match[1] ?? '');
    if (stops.length !== 2) return null;
    const first = parseColor(stops[0] ?? '');
    const second = parseColor(stops[1] ?? '');
    if (first === null || second === null) return null;
    if (first.r !== second.r || first.g !== second.g || first.b !== second.b || first.a !== second.a) return null;
    return first;
  };

  const luminance = (c: Rgba): number =>
    0.2126 * channel(c.r) + 0.7152 * channel(c.g) + 0.0722 * channel(c.b);

  const ratio = (a: Rgba, b: Rgba): number => {
    const la = luminance(a);
    const lb = luminance(b);
    return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
  };

  const over = (top: Rgba, under: Rgba): Rgba => ({
    r: top.r * top.a + under.r * (1 - top.a),
    g: top.g * top.a + under.g * (1 - top.a),
    b: top.b * top.a + under.b * (1 - top.a),
    a: 1,
  });

  /**
   * The two luminance extremes of a set of colours. Contrast is measured
   * against both, because a gradient paints every value between its stops and
   * text has to clear AA wherever it happens to sit.
   */
  const extremes = (colors: Rgba[]): Rgba[] => {
    let darkest = colors[0] as Rgba;
    let lightest = darkest;
    for (const color of colors) {
      if (luminance(color) < luminance(darkest)) darkest = color;
      if (luminance(color) > luminance(lightest)) lightest = color;
    }
    return luminance(darkest) === luminance(lightest) ? [darkest] : [darkest, lightest];
  };

  /**
   * A single-layer gradient's opaque stops. Doc 01's canvas is
   * `linear-gradient(canvasTop, canvas)`, so the audit measures against the
   * lighter and the darker stop and takes the worse ratio instead of refusing
   * to measure the page's own mandated background. Any other image (a url, a
   * multi-layer stack) stays unverified.
   */
  const gradientStops = (image: string): Rgba[] | null => {
    const layers = splitTopLevel(image);
    if (layers.length !== 1) return null;
    const match = /^linear-gradient\(([\s\S]+)\)$/.exec((layers[0] ?? '').trim());
    if (match === null) return null;
    const colors: Rgba[] = [];
    for (const part of splitTopLevel(match[1] ?? '')) {
      const trimmed = part.trim();
      const hex = /^#[0-9a-f]{6}\b/i.exec(trimmed);
      const rgb = /^rgba?\([^)]*\)/.exec(trimmed);
      const parsed = hex !== null ? parseColor(hex[0]) : rgb !== null ? parseColor(rgb[0]) : null;
      if (parsed !== null) colors.push(parsed);
      else if (/^transparent\b/.test(trimmed)) colors.push({ r: 0, g: 0, b: 0, a: 0 });
    }
    const opaque = colors.filter((color) => color.a >= 1);
    return opaque.length === 0 ? null : extremes(opaque);
  };

  const rootStyle = getComputedStyle(document.documentElement);
  const token = (name: string): Rgba | null => parseColor(rootStyle.getPropertyValue(name));

  const hairline = token('--color-hairline');

  interface ResolvedBackground {
    /** One candidate per gradient extreme; a flat background has exactly one. */
    colors: Rgba[];
    base: Element | null;
    unverified: string | null;
  }

  /** Walks up for the nearest opaque background, compositing alpha layers. */
  const resolveBackground = (el: Element): ResolvedBackground => {
    const layers: { colors: Rgba[]; node: Element }[] = [];
    let unverified: string | null = null;
    let node: Element | null = el;
    while (node !== null) {
      const style = getComputedStyle(node);
      // A background image paints above the element's own background colour, so
      // it is pushed first: the list is reversed before compositing.
      if (style.backgroundImage !== 'none') {
        const wash = flatWash(style.backgroundImage);
        if (wash !== null) {
          if (wash.a > 0) layers.push({ colors: [wash], node });
        } else {
          const stops = gradientStops(style.backgroundImage);
          if (stops === null) unverified = `${describe(node)} paints a background image`;
          else layers.push({ colors: stops, node });
        }
      }
      const parsed = parseColor(style.backgroundColor);
      if (parsed !== null && parsed.a > 0) layers.push({ colors: [parsed], node });
      node = node.parentElement;
    }
    let result: Rgba[] | null = null;
    let base: Element | null = null;
    for (const layer of layers.reverse()) {
      if (result === null) {
        const opaque = layer.colors.filter((color) => color.a >= 1);
        if (opaque.length === 0) continue;
        result = extremes(opaque);
        base = layer.node;
        continue;
      }
      const composited: Rgba[] = [];
      for (const under of result) {
        for (const top of layer.colors) {
          composited.push(top.a >= 1 ? top : over(top, under));
        }
      }
      result = extremes(composited);
    }
    if (result === null) {
      result = [{ r: 255, g: 255, b: 255, a: 1 }];
      unverified = unverified ?? `${describe(el)} has no opaque background behind it`;
    }
    return { colors: result, base, unverified };
  };

  // Doc 01: the linen tile is an RGB shadowInk mask over the canvas, capped per
  // theme. It is composited for the worst case rather than ignored.
  const bodyBefore = getComputedStyle(document.body, '::before');
  const linenOpacity = Number.parseFloat(bodyBefore.opacity);
  const linenApplies =
    bodyBefore.backgroundImage !== 'none' && Number.isFinite(linenOpacity) && linenOpacity > 0;
  const maskColor = token('--color-shadowInk');

  const worstBackground = (bg: { color: Rgba; base: Element | null }): Rgba => {
    const onCanvas = bg.base === document.body || bg.base === document.documentElement;
    if (!linenApplies || !onCanvas || maskColor === null) return bg.color;
    return over({ ...maskColor, a: linenOpacity }, bg.color);
  };

  /**
   * The worst contrast of `fg` across every candidate background. A pair over
   * the gradient canvas is measured against both stops, so text has to clear
   * AA at the lightest and the darkest point of the ramp.
   */
  const worstRatio = (fg: Rgba, bg: ResolvedBackground): { measured: number; color: Rgba } => {
    let worst: { measured: number; color: Rgba } | null = null;
    for (const color of bg.colors) {
      const measured = Math.min(
        ratio(fg, color),
        ratio(fg, worstBackground({ color, base: bg.base })),
      );
      if (worst === null || measured < worst.measured) worst = { measured, color };
    }
    return worst as { measured: number; color: Rgba };
  };

  const hasOwnText = (el: Element): boolean =>
    Array.from(el.childNodes).some(
      (node) => node.nodeType === Node.TEXT_NODE && (node.textContent ?? '').trim() !== '',
    );

  const all = Array.from(document.querySelectorAll('body *')).filter((el) => !isHidden(el));
  /** The subset that is actually painted; the visual gates use this. */
  const painted = all.filter(isPainted);

  const INTERACTIVE =
    'a[href], button, input, select, textarea, summary, [role="button"], [role="radio"], [role="checkbox"], [role="switch"], [role="tab"], [role="link"], [role="menuitem"], [tabindex]';

  const arts = painted.filter((el) => {
    const tag = el.tagName.toLowerCase();
    if (tag !== 'svg' && tag !== 'img') return false;
    // A line icon cannot sit under text; only artwork can.
    return rectOf(el).width > 32;
  });

  const overlapsArt = (el: Element): Element | null => {
    const r = rectOf(el);
    for (const art of arts) {
      if (art === el || art.contains(el) || el.contains(art)) continue;
      const a = rectOf(art);
      const w = Math.min(r.right, a.right) - Math.max(r.left, a.left);
      const h = Math.min(r.bottom, a.bottom) - Math.max(r.top, a.top);
      if (w > 1 && h > 1) return art;
    }
    return null;
  };

  let spacingValues = 0;
  let textElements = 0;
  let interactiveCount = 0;
  let concentricPairs = 0;
  let iconCount = 0;

  // ---------------------------------------------------------------- §1 spacing
  for (const el of painted) {
    if (inSvg(el)) continue;
    const style = getComputedStyle(el);
    const record = (prop: string, value: string): void => {
      if (!value.endsWith('px')) return;
      const n = Number.parseFloat(value);
      if (!Number.isFinite(n)) return;
      spacingValues += 1;
      const onGrid = n === 0 || n === 2 || Math.abs(n) % 4 === 0;
      if (!onGrid) spacing.add(`${describe(el)} ${prop} = ${value}`);
    };
    for (const prop of ['padding-top', 'padding-right', 'padding-bottom', 'padding-left']) {
      record(prop, style.getPropertyValue(prop));
    }
    const display = style.display;
    if (display.includes('flex') || display.includes('grid')) {
      record('row-gap', style.getPropertyValue('row-gap'));
      record('column-gap', style.getPropertyValue('column-gap'));
    }
    const parent = el.parentElement;
    const autoCentred = (): boolean => {
      if (parent === null) return false;
      const ml = Number.parseFloat(style.marginLeft);
      const mr = Number.parseFloat(style.marginRight);
      if (!Number.isFinite(ml) || !Number.isFinite(mr) || ml !== mr || ml === 0) return false;
      const ps = getComputedStyle(parent);
      const inner =
        parent.clientWidth -
        Number.parseFloat(ps.paddingLeft) -
        Number.parseFloat(ps.paddingRight);
      const outer = rectOf(el).width;
      return Math.abs(inner - outer - 2 * ml) < 1;
    };
    record('margin-top', style.getPropertyValue('margin-top'));
    record('margin-bottom', style.getPropertyValue('margin-bottom'));
    if (!autoCentred()) {
      record('margin-left', style.getPropertyValue('margin-left'));
      record('margin-right', style.getPropertyValue('margin-right'));
    }
  }

  // ----------------------------------------------------------- §1 tap targets
  for (const el of all) {
    if (!el.matches(INTERACTIVE)) continue;
    if (el.getAttribute('tabindex') === '-1') continue;
    if (el instanceof HTMLInputElement && el.type === 'hidden') continue;
    interactiveCount += 1;
    const r = rectOf(el);
    if (r.width < 47.5 || r.height < 47.5) {
      tapTargets.add(`${describe(el)} is ${r.width.toFixed(1)}x${r.height.toFixed(1)}`);
    }
  }

  // -------------------------------------------------------------- §2 contrast
  for (const el of painted) {
    if (inSvg(el)) continue;
    if (!hasOwnText(el)) continue;
    // WCAG 1.4.3 exempts inactive components, and doc 01 §Color says the
    // disabled face is recessed + mutedInk with a companion text explaining
    // why. Measuring it as functional text would force the disabled face to
    // look as strong as an enabled one.
    if (el.closest('[disabled], [aria-disabled="true"]') !== null) continue;
    textElements += 1;
    const style = getComputedStyle(el);
    const fg = parseColor(style.color);
    const bg = resolveBackground(el);
    if (fg === null) {
      composited.add(`${describe(el)} colour ${style.color} could not be parsed`);
      continue;
    }
    if (Number.parseFloat(style.opacity) < 1) {
      composited.add(`${describe(el)} is drawn at opacity ${style.opacity}`);
      continue;
    }
    const art = overlapsArt(el);
    if (art !== null) {
      composited.add(`${describe(el)} sits over ${describe(art)}`);
      continue;
    }
    if (bg.unverified !== null) {
      composited.add(`${describe(el)}: ${bg.unverified}`);
      continue;
    }
    const measured = worstRatio(fg, bg);
    if (measured.measured < 4.5) {
      contrast.add(
        `${describe(el)} text ${style.color} on rgb(${measured.color.r.toFixed(0)}, ${measured.color.g.toFixed(0)}, ${measured.color.b.toFixed(0)}) = ${measured.measured.toFixed(2)}:1`,
      );
    }
  }

  // Placeholder text is functional text too.
  for (const el of painted) {
    if (!(el instanceof HTMLInputElement || el instanceof HTMLTextAreaElement)) continue;
    const placeholder = el.getAttribute('placeholder');
    if (placeholder === null || placeholder.trim() === '') continue;
    const fg = parseColor(getComputedStyle(el, '::placeholder').color);
    const bg = resolveBackground(el);
    if (fg === null || bg.unverified !== null) continue;
    const measured = worstRatio(fg, bg);
    if (measured.measured < 4.5) {
      contrast.add(`${describe(el)} placeholder ${placeholder} = ${measured.measured.toFixed(2)}:1`);
    }
  }

  // Control edges that carry state need 3:1 against what is behind them.
  for (const el of painted) {
    if (inSvg(el)) continue;
    if (!el.matches('input, textarea, select, button')) continue;
    const style = getComputedStyle(el);
    const parent = el.parentElement;
    if (parent === null) continue;
    const bg = resolveBackground(parent);
    for (const side of ['top', 'right', 'bottom', 'left']) {
      const width = Number.parseFloat(style.getPropertyValue(`border-${side}-width`));
      const color = parseColor(style.getPropertyValue(`border-${side}-color`));
      if (!Number.isFinite(width) || width <= 0 || color === null || color.a === 0) continue;
      // Doc 06: a decorative hairline is excluded from state communication.
      if (
        hairline !== null &&
        Math.abs(color.r - hairline.r) < 1 &&
        Math.abs(color.g - hairline.g) < 1 &&
        Math.abs(color.b - hairline.b) < 1
      ) {
        continue;
      }
      const measured = worstRatio(color, bg);
      if (measured.measured < 3) {
        borders.add(
          `${describe(el)} border-${side} ${style.getPropertyValue(`border-${side}-color`)} on rgb(${measured.color.r.toFixed(0)}, ${measured.color.g.toFixed(0)}, ${measured.color.b.toFixed(0)}) = ${measured.measured.toFixed(2)}:1`,
        );
      }
    }
  }

  // ----------------------------------------------------------------- §3 icons
  const emoji = /\p{Extended_Pictographic}/u;
  for (const el of painted) {
    const tag = el.tagName.toLowerCase();
    if (tag === 'svg') {
      iconCount += 1;
      const hidden = el.getAttribute('aria-hidden') === 'true';
      const role = el.getAttribute('role');
      const label = el.getAttribute('aria-label') ?? el.querySelector('title')?.textContent ?? '';
      if (!hidden && !(role === 'img' && label.trim() !== '')) {
        icons.add(`${describe(el)} is neither aria-hidden nor a named image`);
      }
      const r = rectOf(el);
      // The featured brewer plate is artwork, not a line icon.
      if (r.width <= 32) {
        if (el.getAttribute('viewBox') !== '0 0 24 24') {
          icons.add(`${describe(el)} viewBox is ${el.getAttribute('viewBox') ?? 'missing'}`);
        }
        if (el.getAttribute('stroke-width') !== '1.5') {
          icons.add(`${describe(el)} stroke-width is ${el.getAttribute('stroke-width') ?? 'missing'}`);
        }
        if (Math.round(r.width) !== 18 || Math.round(r.height) !== 18) {
          icons.add(`${describe(el)} renders ${r.width.toFixed(1)}x${r.height.toFixed(1)}, not 18x18`);
        }
      }
      continue;
    }
    if (tag === 'img' && !el.hasAttribute('alt')) {
      icons.add(`${describe(el)} has no alt attribute`);
    }
    if (!inSvg(el) && hasOwnText(el) && emoji.test(el.textContent ?? '')) {
      icons.add(`${describe(el)} contains an emoji or pictograph`);
    }
  }

  // Icon-only controls need an accessible name with the action and its context.
  for (const el of painted) {
    if (!el.matches('button, a[href], [role="button"]')) continue;
    if ((el.textContent ?? '').trim() !== '') continue;
    const name =
      el.getAttribute('aria-label') ??
      (el.getAttribute('aria-labelledby') === null
        ? ''
        : (document.getElementById(el.getAttribute('aria-labelledby') ?? '')?.textContent ?? ''));
    if (name.trim() === '') {
      icons.add(`${describe(el)} is icon-only with no accessible name`);
    } else if (name.trim().split(/\s+/).length < 2) {
      icons.add(`${describe(el)} icon-only name "${name}" carries no context`);
    }
  }

  // ------------------------------------------------------------------ §5 type
  const CLOCK = /^\d{1,2}:\d{2}$/;
  const RATIO = /^\d+(\.\d+)?\s*:\s*\d+(\.\d+)?$/;
  const MEASURE = /^-?\d+(\.\d+)?\s*(g|kg|ml|mL|°C|s|sec|min|%)$/;
  for (const el of painted) {
    if (inSvg(el)) continue;
    if (!hasOwnText(el)) continue;
    const own = Array.from(el.childNodes)
      .filter((node) => node.nodeType === Node.TEXT_NODE)
      .map((node) => (node.textContent ?? '').trim())
      .join(' ')
      .trim();
    const style = getComputedStyle(el);
    const family = style.fontFamily;
    const numeric = style.fontVariantNumeric;
    // Doc 01 §Type: two families. The five display roles — wordmark, display,
    // recipe title, section, card title — are Playfair Display; every other
    // role is Manrope. The first entry is the bundled face, so a rule that
    // reaches for anything else fails here.
    const primary = (family.split(',')[0] ?? '').trim().replace(/^['"]|['"]$/g, '');
    // The nearest type role decides: a link inside a card title inherits the
    // title's serif, but a meta label inside that title sets its own role.
    const role = el.closest(
      '.type-wordmark, .type-display, .type-recipe-title, .type-section, .type-card-title, ' +
        '.type-meta, .type-control, .type-figure, .type-live',
    );
    const isDisplayRole =
      role !== null &&
      role.matches('.type-wordmark, .type-display, .type-recipe-title, .type-section, .type-card-title');
    const expectedFamily = isDisplayRole ? 'playfair' : 'manrope';
    const isExpectedFamily = new RegExp(`^${expectedFamily}$`, 'i').test(primary);
    const isTabular = numeric.includes('tabular-nums');
    if (!isExpectedFamily) {
      type.add(
        `${describe(el)} renders in ${family}, not ${isDisplayRole ? 'Playfair Display' : 'Manrope'}`,
      );
    }
    if (CLOCK.test(own) || RATIO.test(own) || MEASURE.test(own)) {
      if (!isTabular) type.add(`${describe(el)} shows "${own}" with font-variant-numeric ${numeric}`);
    } else if (/\d/.test(own) && !isTabular && el.matches('.type-figure, .type-live, .figure')) {
      // Doc 01: numeric styles must carry tabular lining figures.
      type.add(`${describe(el)} shows digits "${own}" with font-variant-numeric ${numeric}`);
    }
  }

  const varFamilies = (name: string): string[] => {
    // next/font writes `family, "family Fallback", <css fallbacks>`; the first
    // entry is the bundled face.
    const raw = rootStyle.getPropertyValue(name).trim();
    const first = raw.split(',')[0] ?? '';
    return [first.trim().replace(/^['"]|['"]$/g, '')].filter((family) => family !== '');
  };
  /**
   * Every `--font-*` custom property whose value names a family the app does
   * not bundle. Tailwind ships its own `--font-mono` / `--font-serif` theme
   * defaults, which nothing references, so they are not counted here; a
   * retired family coming back, or a new one being introduced, is.
   */
  const strayFontVars = (): string[] =>
    Array.from(document.styleSheets)
      .flatMap((sheet) => {
        try {
          return Array.from(sheet.cssRules);
        } catch {
          return [];
        }
      })
      .flatMap((rule) => (rule instanceof CSSStyleRule ? Array.from(rule.style) : []))
      .filter((prop) => prop.startsWith('--font-'))
      .filter((prop) => {
        if (prop === '--font-manrope' || prop === '--font-playfair' || prop === '--font-sans') return false;
        // The display stack is Playfair's own fallback chain, not a stray.
        if (prop === '--font-display') return false;
        // A weight variable carries no family, and neither does a Tailwind
        // theme default that names no retired face.
        const value = rootStyle.getPropertyValue(prop).toLowerCase();
        if (!/serif|mono/.test(value)) return false;
        return /plex|georgia|times|courier|consolas|menlo/i.test(value);
      });
  const faces = Array.from(document.fonts).map((face) => ({ family: face.family, status: face.status }));
  const usedFamilies = new Set(
    painted
      .filter((el) => !inSvg(el) && hasOwnText(el))
      .map((el) => (getComputedStyle(el).fontFamily.split(',')[0] ?? '').trim().replace(/^['"]|['"]$/g, ''))
      .filter((family) => family !== ''),
  );
  for (const face of faces) {
    if (face.status === 'error') fonts.add(`font face "${face.family}" failed to load`);
  }

  // Doc 01 §Type: the app bundles exactly two families — Playfair Display for
  // the display roles and Manrope for everything else.
  const bundledFamily = (variable: string, family: string): void => {
    const declared = varFamilies(variable);
    if (declared.length === 0) {
      fonts.add(`${family} declares no family through ${variable}`);
      return;
    }
    for (const name of declared) {
      if (name.toLowerCase() !== family.toLowerCase()) {
        fonts.add(`${variable} names "${name}", not ${family}`);
        continue;
      }
      const face = faces.find((candidate) => candidate.family.toLowerCase() === family.toLowerCase());
      if (face === undefined) {
        fonts.add(`${family} family "${name}" is not in document.fonts`);
        continue;
      }
      // An unused face legitimately stays unloaded; a used one must be loaded.
      if (usedFamilies.has(name) && face.status !== 'loaded') {
        fonts.add(`${family} family "${name}" is used but ${face.status}`);
      }
    }
  };
  bundledFamily('--font-manrope', 'manrope');
  bundledFamily('--font-playfair', 'playfair');
  // The retired families must not come back under any variable.
  for (const prop of strayFontVars()) {
    fonts.add(`${prop} declares a family the app no longer bundles`);
  }
  // A face the app never asked for must not reach document.fonts: this is what
  // catches a retired WOFF2 being re-imported through next/font.
  for (const face of faces) {
    if (!/^(manrope|playfair)( fallback)?$/i.test(face.family)) {
      fonts.add(`document.fonts carries "${face.family}", which is neither Manrope nor Playfair Display`);
    }
  }

  // ---------------------------------------------------------------- §6 layout
  const h1Count = document.querySelectorAll('h1').length;
  if (h1Count !== 1) layout.add(`the route has ${h1Count} h1 elements`);

  if (document.documentElement.scrollWidth > window.innerWidth + 0.5) {
    layout.add(
      `document scrollWidth ${document.documentElement.scrollWidth} exceeds innerWidth ${window.innerWidth}`,
    );
  }

  const visibleRect = (el: Element): DOMRect | null => {
    let r = rectOf(el);
    let node: Element | null = el.parentElement;
    while (node !== null && node !== document.body && node !== document.documentElement) {
      const style = getComputedStyle(node);
      if (style.overflowX !== 'visible' || style.overflowY !== 'visible') {
        const c = rectOf(node);
        const left = Math.max(r.left, c.left);
        const top = Math.max(r.top, c.top);
        const right = Math.min(r.right, c.right);
        const bottom = Math.min(r.bottom, c.bottom);
        if (right <= left || bottom <= top) return null;
        r = new DOMRect(left, top, right - left, bottom - top);
      }
      node = node.parentElement;
    }
    return r;
  };

  for (const el of painted) {
    if (inSvg(el)) continue;
    const r = visibleRect(el);
    if (r === null) continue;
    if (r.right > window.innerWidth + 0.5 || r.left < -0.5) {
      layout.add(`${describe(el)} spans ${r.left.toFixed(1)}..${r.right.toFixed(1)} of ${window.innerWidth}`);
    }
  }

  // ------------------------------------------------- §6 sticky bar occlusion
  // Doc 06 §6: a sticky bar must not cover page action or content. Measured at
  // the bottom of the scroll range, where a sticky bar comes to rest.
  const occlusion = makeBucket();
  window.scrollTo(0, document.documentElement.scrollHeight);
  const floating = painted.filter((el) => {
    const position = getComputedStyle(el).position;
    return position === 'sticky' || position === 'fixed';
  });
  const insideFloating = (el: Element): boolean => {
    let node: Element | null = el;
    while (node !== null) {
      const position = getComputedStyle(node).position;
      if (position === 'sticky' || position === 'fixed') return true;
      node = node.parentElement;
    }
    return false;
  };
  for (const layer of floating) {
    const l = rectOf(layer);
    if (l.width <= 0 || l.height <= 0) continue;
    for (const el of painted) {
      if (inSvg(el) || !hasOwnText(el) || insideFloating(el)) continue;
      const r = rectOf(el);
      const w = Math.min(r.right, l.right) - Math.max(r.left, l.left);
      const h = Math.min(r.bottom, l.bottom) - Math.max(r.top, l.top);
      if (w > 1 && h > 1) {
        occlusion.add(`${describe(layer)} covers ${describe(el)} by ${w.toFixed(1)}x${h.toFixed(1)}`);
      }
    }
  }
  window.scrollTo(0, 0);

  // ------------------------------------------------- §6/§7 clipping and radii
  for (const el of painted) {
    if (inSvg(el)) continue;
    if (!hasOwnText(el)) continue;
    if (el instanceof HTMLTextAreaElement || el instanceof HTMLInputElement) continue;
    const style = getComputedStyle(el);
    const clipsY = style.overflowY === 'hidden' || style.overflowY === 'clip';
    const clipsX = style.overflowX === 'hidden' || style.overflowX === 'clip';
    if (clipsY && el.scrollHeight > el.clientHeight + 1) {
      clipping.add(`${describe(el)} clips ${el.scrollHeight - el.clientHeight}px of text vertically`);
    }
    if (clipsX && el.scrollWidth > el.clientWidth + 1) {
      clipping.add(`${describe(el)} clips ${el.scrollWidth - el.clientWidth}px of text horizontally`);
    }
    if (style.textOverflow === 'ellipsis' && el.scrollWidth > el.clientWidth + 1) {
      clipping.add(`${describe(el)} truncates its text with an ellipsis`);
    }
    const clamp = style.getPropertyValue('-webkit-line-clamp');
    if (clamp !== '' && clamp !== 'none' && el.scrollHeight > el.clientHeight + 1) {
      clipping.add(`${describe(el)} clamps its text to ${clamp} lines`);
    }
  }

  // Doc 01 §Radius: rectangular tokens (control 10, card 16, featured 24,
  // overlay 28) plus pill tokens (chip/navBar 999). 4 is the floor for nested
  // insets, 8 is the standard inset, and 12/20 are the legacy steps still used
  // for nested corners.
  const RADIUS_TOKENS = [0, 4, 8, 10, 12, 16, 20, 24, 28, 999];
  for (const el of painted) {
    if (inSvg(el)) continue;
    const style = getComputedStyle(el);
    const radius = Number.parseFloat(style.borderTopLeftRadius);
    if (Number.isFinite(radius) && !RADIUS_TOKENS.includes(radius)) {
      radii.add(`${describe(el)} border-radius ${style.borderTopLeftRadius}`);
    }
    const parent = el.parentElement;
    if (parent === null || parent === document.body) continue;
    const ps = getComputedStyle(parent);
    const outer = Number.parseFloat(ps.borderTopLeftRadius);
    const inner = Number.parseFloat(style.borderTopLeftRadius);
    if (!Number.isFinite(outer) || outer <= 0 || !Number.isFinite(inner) || inner <= 0) continue;
    const pads = [
      Number.parseFloat(ps.paddingTop),
      Number.parseFloat(ps.paddingRight),
      Number.parseFloat(ps.paddingBottom),
      Number.parseFloat(ps.paddingLeft),
    ];
    const inset = pads[0] ?? 0;
    if (!pads.every((pad) => Math.abs(pad - inset) < 0.5)) continue;
    const pr = rectOf(parent);
    const er = rectOf(el);
    const contentLeft = pr.left + Number.parseFloat(ps.borderLeftWidth) + inset;
    const contentTop = pr.top + Number.parseFloat(ps.borderTopWidth) + inset;
    const contentRight = pr.right - Number.parseFloat(ps.borderRightWidth) - inset;
    const contentBottom = pr.bottom - Number.parseFloat(ps.borderBottomWidth) - inset;
    const flush =
      Math.abs(er.left - contentLeft) < 1 &&
      Math.abs(er.top - contentTop) < 1 &&
      Math.abs(er.right - contentRight) < 1 &&
      Math.abs(er.bottom - contentBottom) < 1;
    if (!flush) continue;
    concentricPairs += 1;
    const expected = Math.max(4, outer - inset);
    if (Math.abs(inner - expected) > 0.5) {
      radii.add(
        `${describe(el)} radius ${inner} inside ${describe(parent)} radius ${outer} with inset ${inset}; doc 01 wants ${expected}`,
      );
    }
  }

  // ------------------------------------------------------------ §9 durations
  const ALLOWED_MS = [100, 140, 200];
  const STANDARD_CURVE = 'cubic-bezier(0.2,0,0,1)';
  const LAYOUT_PROPS = ['width', 'height', 'top', 'left', 'right', 'bottom', 'margin', 'padding'];
  const toMs = (duration: string): number =>
    duration.endsWith('ms') ? Number.parseFloat(duration) : Number.parseFloat(duration) * 1000;

  for (const el of painted) {
    if (inSvg(el)) continue;
    const style = getComputedStyle(el);
    const durations = splitTopLevel(style.transitionDuration);
    const properties = splitTopLevel(style.transitionProperty);
    const curves = splitTopLevel(style.transitionTimingFunction);
    const animated = durations.some((duration) => toMs(duration) > 0);
    if (animated) {
      durations.forEach((duration, index) => {
        const ms = toMs(duration);
        if (!Number.isFinite(ms) || ms === 0) return;
        if (!ALLOWED_MS.includes(Math.round(ms))) {
          transitions.add(`${describe(el)} transition-duration ${duration}`);
        }
        const property = properties[index] ?? properties[0] ?? '';
        if (property === 'all' || LAYOUT_PROPS.includes(property)) {
          transitions.add(`${describe(el)} animates the layout property ${property}`);
        }
      });
      for (const curve of curves) {
        if (curve.replace(/\s+/g, '') !== STANDARD_CURVE) {
          transitions.add(`${describe(el)} transition-timing-function ${curve}`);
        }
      }
    }
    const animation = toMs(style.animationDuration);
    if (Number.isFinite(animation) && animation > 0 && !ALLOWED_MS.includes(Math.round(animation))) {
      transitions.add(`${describe(el)} animation-duration ${style.animationDuration}`);
    }
  }

  return {
    counts: {
      elements: all.length,
      textElements,
      interactive: interactiveCount,
      icons: iconCount,
      spacingValues,
      concentricPairs,
    },
    spacing: spacing.finish(),
    tapTargets: tapTargets.finish(),
    contrast: contrast.finish(),
    composited: composited.finish(),
    borders: borders.finish(),
    icons: icons.finish(),
    type: type.finish(),
    fonts: fonts.finish(),
    layout: layout.finish(),
    occlusion: occlusion.finish(),
    clipping: clipping.finish(),
    radii: radii.finish(),
    transitions: transitions.finish(),
  };
}

/**
 * Waits for the page to reach a resting state.
 *
 * A computed style read mid-transition returns an interpolated colour, which is
 * neither the resting value nor a real state: a 140ms border-color transition
 * from the disabled hairline to the control line measures as an invented colour
 * that fails contrast. Doc 06 measures resting states.
 *
 * A single "no animation is running" check is not enough, because a control that
 * is still loading can start its transition a frame later — the favourite button
 * is disabled until the library finishes reading. So this waits for several
 * consecutive animation-free frames, and gives up after 3s rather than hanging
 * on an ambient animation.
 */
async function settle(page: Page): Promise<void> {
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

/**
 * Opens the app at `path`.
 *
 * There is one navy appearance (doc 01 §Color), so nothing is written to
 * storage and the page always renders the same theme: a returning user's
 * stored preference cannot make the audit measure a different surface than the
 * one every platform ships.
 */
async function openAt(page: Page, path: string): Promise<void> {
  await page.goto(path);
  await page.waitForLoadState('networkidle');
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
  await settle(page);
}

function gate(result: AuditResult, key: keyof Omit<AuditResult, 'counts'>): void {
  expect(result[key], `doc 06 ${key}`).toEqual([]);
}

function assertGates(result: AuditResult): void {
  gate(result, 'spacing');
  gate(result, 'tapTargets');
  gate(result, 'contrast');
  gate(result, 'composited');
  gate(result, 'borders');
  gate(result, 'icons');
  gate(result, 'type');
  gate(result, 'fonts');
  gate(result, 'layout');
  gate(result, 'occlusion');
  gate(result, 'clipping');
  gate(result, 'radii');
  gate(result, 'transitions');
}

for (const route of ROUTES) {
  for (const width of WIDTHS) {
    test(`doc 06 audit: ${route.name} at ${width}px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 900 });
      await openAt(page, route.path);
      const result = await page.evaluate(auditPage);

      // A traversal that found nothing would pass vacuously.
      expect(result.counts.elements, 'audited elements').toBeGreaterThan(8);
      expect(result.counts.textElements, 'audited text elements').toBeGreaterThan(3);
      expect(result.counts.interactive, 'audited interactive elements').toBeGreaterThan(1);
      expect(result.counts.spacingValues, 'audited spacing values').toBeGreaterThan(10);

      assertGates(result);
    });
  }
}

/**
 * Doc 01 §Color: one navy appearance. The canvas is `#0B1538` (the bottom
 * band of the gradient) and a glass face is a translucent blue fill, never
 * an opaque surface — native platforms render the same translucent face, so
 * a fully opaque web card would break parity.
 */
test('doc 01 §Color: the canvas is navy and a glass card is a translucent blue face', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/');

  const measured = await page.evaluate(() => {
    const parse = (value: string): { r: number; g: number; b: number; a: number } | null => {
      const match = /^rgba?\(([^)]+)\)$/.exec(value.trim());
      if (match === null) return null;
      const parts = (match[1] ?? '').split(/[\s,/]+/).filter((part) => part !== '');
      if (parts.length < 3) return null;
      return {
        r: Number.parseFloat(parts[0] ?? ''),
        g: Number.parseFloat(parts[1] ?? ''),
        b: Number.parseFloat(parts[2] ?? ''),
        a: parts.length > 3 ? Number.parseFloat(parts[3] ?? '1') : 1,
      };
    };
    const card = document.querySelector('.glass-card');
    return {
      body: parse(getComputedStyle(document.body).backgroundColor),
      card: card === null ? null : parse(getComputedStyle(card).backgroundColor),
    };
  });

  expect(measured.body, 'body background-color').not.toBeNull();
  expect(measured.body?.r, 'body red channel').toBe(11);
  expect(measured.body?.g, 'body green channel').toBe(21);
  expect(measured.body?.b, 'body blue channel').toBe(56);
  expect(measured.body?.a, 'body alpha').toBe(1);

  expect(measured.card, 'first .glass-card background-color').not.toBeNull();
  const card = measured.card;
  if (card === null) return;
  expect(card.a, `card fill alpha ${card.a}`).toBeLessThan(1);
  expect(card.a, `card fill alpha ${card.a}`).toBeGreaterThan(0);
  expect(card.b, `card fill ${card.r},${card.g},${card.b} is blue-dominant`).toBeGreaterThan(card.r);
  expect(card.b, `card fill ${card.r},${card.g},${card.b} is blue-dominant`).toBeGreaterThan(card.g);
});

test('doc 06 audit: the expanded attribution disclosure', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/recipes/philocoffea-iced-v60');
  await page.locator('details').first().evaluate((el) => {
    (el as HTMLDetailsElement).open = true;
  });
  await settle(page);
  const result = await page.evaluate(auditPage);
  expect(result.counts.interactive, 'audited interactive elements').toBeGreaterThan(8);
  assertGates(result);
});

test('doc 06 audit: a live pour-over brew', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/recipes/philocoffea-iced-v60');
  await page.getByRole('button', { name: 'Start guided brew' }).click();
  await expect(page).toHaveURL(/\/brew$/);
  await page.getByRole('button', { name: 'Start', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();
  await settle(page);
  const result = await page.evaluate(auditPage);
  assertGates(result);
});

/**
 * Doc 01 §spacing: the primary navigation is a floating pill bar pinned to the
 * bottom of the viewport, not a row inside the header.
 *
 * This is deliberately a focused test rather than a run of `auditPage`: the
 * per-route audit is red for reasons unrelated to the nav (a known
 * `resolveBackground` defect that refuses to measure any text over the app's
 * gradient canvas, plus a stale `composited` gate that aborts the later gates),
 * so the audit cannot tell this change apart from those. This test measures
 * only the nav, and it fails when the nav is in the header and passes when it
 * floats at the bottom.
 */
test('doc 01 §spacing: the primary nav is a floating pill pinned to the viewport bottom', async ({ page }) => {
  await page.setViewportSize({ width: 400, height: 900 });
  await openAt(page, '/');

  const measured = await page.evaluate(() => {
    const nav = document.querySelector('nav[aria-label="Primary"]');
    if (nav === null) return null;
    const rect = nav.getBoundingClientRect();
    const style = getComputedStyle(nav);
    // The bar is pinned by an ancestor, so the positioning that matters is the
    // nearest fixed/sticky box above the nav, not the nav's own position.
    let pinnedBy: string | null = null;
    for (let node: Element | null = nav; node !== null; node = node.parentElement) {
      const position = getComputedStyle(node).position;
      if (position === 'fixed' || position === 'sticky') {
        pinnedBy = position;
        break;
      }
    }
    return {
      bottom: rect.bottom,
      viewport: window.innerHeight,
      radius: Number.parseFloat(style.borderTopLeftRadius),
      pinnedBy,
      current: Array.from(nav.querySelectorAll('[aria-current="page"]')).map((el) => el.textContent),
      items: Array.from(nav.querySelectorAll('a[href]')).map((el) => {
        const r = el.getBoundingClientRect();
        return { label: el.textContent, height: r.height };
      }),
    };
  });

  expect(measured, 'primary nav').not.toBeNull();
  if (measured === null) return;
  // The nav's own bottom edge sits within 24px of the viewport bottom.
  expect(measured.viewport - measured.bottom, 'distance from the viewport bottom').toBeLessThanOrEqual(24);
  expect(measured.pinnedBy, 'nav is positioned against the viewport').not.toBeNull();
  // Doc 01 §spacing: the primary nav bar is a pill (`navBar` 999).
  expect(measured.radius, 'nav border radius').toBeGreaterThanOrEqual(999);
  // Exactly one destination carries aria-current="page".
  expect(measured.current, 'links with aria-current="page"').toEqual(['Explore']);
  // Doc 01 §spacing: every control keeps the 48px minimum tap height.
  for (const item of measured.items) {
    expect(item.height, `${item.label ?? ''} height`).toBeGreaterThanOrEqual(48);
  }
});

/**
 * Doc 01 §spacing: selection is never colour alone, so the current nav item
 * carries the `check` glyph as well as the `selected` fill, and `/recipes/*`
 * still counts as Explore.
 */
test('doc 01 §Color: the current nav item shows the check glyph, and a recipe route still marks Explore', async ({
  page,
}) => {
  await page.setViewportSize({ width: 400, height: 900 });
  await openAt(page, '/recipes/philocoffea-iced-v60');

  const measured = await page.evaluate(() => {
    const nav = document.querySelector('nav[aria-label="Primary"]');
    if (nav === null) return null;
    const items = Array.from(nav.querySelectorAll('a[href]')).map((el) => {
      const check = el.querySelector('svg');
      const style = getComputedStyle(el);
      return {
        label: el.textContent,
        current: el.getAttribute('aria-current'),
        // The check's box is reserved on every item and only toggled with
        // `visibility`, so selecting never changes an item's width.
        checkVisibility: check === null ? null : getComputedStyle(check).visibility,
        hasCheck: check !== null,
        fill: style.backgroundColor,
        color: style.color,
      };
    });
    return { items, widths: Array.from(nav.querySelectorAll('a[href]')).map((el) => el.getBoundingClientRect().width) };
  });

  expect(measured, 'primary nav').not.toBeNull();
  if (measured === null) return;
  const current = measured.items.filter((item) => item.current === 'page');
  expect(current.map((item) => item.label), 'current nav item').toEqual(['Explore']);
  expect(current[0]?.hasCheck, 'current item carries the check glyph').toBe(true);
  expect(current[0]?.checkVisibility, 'current item check is painted').toBe('visible');
  // Every item reserves the check's box, so the non-current ones hide it rather
  // than removing it.
  for (const item of measured.items) {
    expect(item.hasCheck, `${item.label ?? ''} reserves the check box`).toBe(true);
    if (item.current !== 'page') {
      expect(item.checkVisibility, `${item.label ?? ''} check is hidden, not removed`).toBe('hidden');
    }
  }
});

// Doc 01 §spacing: the breakpoints are 600 and 960 CSS px, not Tailwind's
// defaults, and the page edge and card padding must follow them.
const BREAKPOINTS = [
  { width: 390, edge: 16, card: 16 },
  { width: 599, edge: 16, card: 16 },
  { width: 600, edge: 24, card: 20 },
  { width: 959, edge: 24, card: 20 },
  { width: 960, edge: 32, card: 24 },
  { width: 1024, edge: 32, card: 24 },
  { width: 1440, edge: 32, card: 24 },
] as const;

for (const item of BREAKPOINTS) {
  test(`doc 06 §1: page edge ${item.edge} and card padding ${item.card} at ${item.width}px`, async ({ page }) => {
    await page.setViewportSize({ width: item.width, height: 900 });
    await openAt(page, '/');
    const measured = await page.evaluate(() => {
      const read = (el: Element | null): number | null =>
        el === null ? null : Number.parseFloat(getComputedStyle(el).paddingLeft);
      // A page-level card, not a row inside one and not a dialog: doc 06 §1
      // asks for one card padding within a breakpoint, and nested rows and
      // modal overlays legitimately carry their own tighter insets.
      const cards = Array.from(
        document.querySelectorAll(
          '.glass-card, .glass-raised, .glass-overlay, .glass-featured, .glass-bar',
        ),
      )
        .filter((card) => card.closest('[role="dialog"], dialog') === null)
        .filter((card) => card.parentElement?.closest('.glass-card, .glass-raised, .glass-overlay, .glass-featured, .glass-bar') == null)
        .map((card) => ({ padding: read(card), name: card.className }))
        .filter((card) => card.padding !== null && card.padding > 0);
      return { edge: read(document.querySelector('.page-frame')), cards };
    });
    expect(measured.edge, 'page edge').toBe(item.edge);
    expect(measured.cards.length, 'cards with padding').toBeGreaterThan(0);
    for (const card of measured.cards) {
      expect(card.padding, `card padding on .${card.name}`).toBe(item.card);
    }
  });
}

test.describe('doc 06 §6: the smallest supported width', () => {
  test.use({ viewport: { width: 320, height: 640 } });

  for (const route of ROUTES) {
    test(`${route.name} does not overflow or clip at 320px`, async ({ page }) => {
      await openAt(page, route.path);
      const result = await page.evaluate(auditPage);
      gate(result, 'layout');
      gate(result, 'clipping');
      gate(result, 'tapTargets');
      gate(result, 'spacing');
      gate(result, 'contrast');
    });
  }
});

test.describe('doc 06 §6: 200% zoom', () => {
  // A 1280px window at 200% zoom lays out in 640 CSS px at device pixel ratio 2.
  test.use({ viewport: { width: 640, height: 400 }, deviceScaleFactor: 2 });

  for (const route of ROUTES) {
    test(`${route.name} does not overflow or clip at 200% zoom`, async ({ page }) => {
      await openAt(page, route.path);
      const result = await page.evaluate(auditPage);
      gate(result, 'layout');
      gate(result, 'clipping');
      gate(result, 'tapTargets');
      gate(result, 'spacing');
      gate(result, 'contrast');
    });
  }
});

test('doc 06 §7: a keyboard-focused control shows an unclipped 2px outline and does not reflow the page', async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/');

  interface Box {
    x: number;
    y: number;
    w: number;
    h: number;
    /** Viewport-anchored: measured in client space, not document space. */
    fixed: boolean;
  }

  interface Snapshot {
    boxes: Box[];
    names: string[];
    top: number;
    bottom: number;
    left: number;
    right: number;
    height: number;
  }

  /**
   * Document-space boxes, so a scroll into view is not read as a reflow — except
   * for `position: fixed` content, whose document-space coordinate changes with
   * every scroll without the element ever moving. That content is measured in
   * client space, its own neutral frame.
   */
  const snapshot = async (): Promise<Snapshot> =>
    page.evaluate(() => {
      const anchored = (node: Element | null): boolean => {
        let current: Element | null = node;
        while (current !== null) {
          if (getComputedStyle(current).position === 'fixed') return true;
          current = current.parentElement;
        }
        return false;
      };
      const els = Array.from(document.querySelectorAll('body *'));
      return {
        boxes: els.map((el) => {
          const r = el.getBoundingClientRect();
          const fixed = anchored(el);
          return {
            x: fixed ? r.left : r.left + window.scrollX,
            y: fixed ? r.top : r.top + window.scrollY,
            w: r.width,
            h: r.height,
            fixed,
          };
        }),
        names: els.map((el) => {
          const html = el as HTMLElement;
          const cls = typeof html.className === 'string' ? html.className.trim() : '';
          return `${el.tagName.toLowerCase()}${cls === '' ? '' : `.${cls.split(/\s+/).slice(0, 2).join('.')}`}`;
        }),
        top: window.scrollY,
        bottom: window.scrollY + window.innerHeight,
        left: window.scrollX,
        right: window.scrollX + window.innerWidth,
        height: window.innerHeight,
      };
    });

  /** Off-screen in this snapshot: a reveal helper such as the skip link. */
  const offscreen = (box: Box | undefined, view: Snapshot): boolean => {
    if (box === undefined) return true;
    const top = box.fixed ? 0 : view.top;
    const bottom = box.fixed ? view.height : view.bottom;
    return box.y + box.h <= top || box.y >= bottom || box.x + box.w <= view.left || box.x >= view.right;
  };

  const stops: {
    name: string;
    outlineWidth: number;
    outlineStyle: string;
    outlineOffset: number;
    clipped: boolean;
    resized: boolean;
    revealed: boolean;
    moved: string[];
  }[] = [];

  for (let press = 0; press < 10; press += 1) {
    const before = await snapshot();
    await page.keyboard.press('Tab');

    const focus = await page.evaluate(() => {
      const els = Array.from(document.querySelectorAll('body *'));
      const el = document.activeElement;
      if (!(el instanceof HTMLElement) || !els.includes(el)) return null;
      const style = getComputedStyle(el);
      const rect = el.getBoundingClientRect();
      const outlineWidth = Number.parseFloat(style.outlineWidth);
      const outlineOffset = Number.parseFloat(style.outlineOffset);
      // `getComputedStyle` returns a live object; nothing here blurs the
      // element, and every value is read in one pass.
      const name = `${el.tagName.toLowerCase()}.${el.className.split(/\s+/).slice(0, 2).join('.')}`;
      const grown = {
        left: rect.left - outlineOffset - outlineWidth,
        top: rect.top - outlineOffset - outlineWidth,
        right: rect.right + outlineOffset + outlineWidth,
        bottom: rect.bottom + outlineOffset + outlineWidth,
      };
      let clipped = grown.left < 0 || grown.right > window.innerWidth;
      let node: Element | null = el.parentElement;
      while (node !== null && node !== document.body) {
        const s = getComputedStyle(node);
        if (s.overflowX !== 'visible' || s.overflowY !== 'visible') {
          const c = node.getBoundingClientRect();
          if (
            grown.left < c.left - 0.5 ||
            grown.right > c.right + 0.5 ||
            grown.top < c.top - 0.5 ||
            grown.bottom > c.bottom + 0.5
          ) {
            clipped = true;
          }
        }
        node = node.parentElement;
      }
      return {
        index: els.indexOf(el),
        name,
        outlineWidth,
        outlineStyle: style.outlineStyle,
        outlineOffset,
        clipped,
        subtree: els.map((candidate) => candidate === el || el.contains(candidate)),
      };
    });

    const after = await snapshot();
    if (focus === null) {
      stops.push({
        name: 'none',
        outlineWidth: 0,
        outlineStyle: 'none',
        outlineOffset: 0,
        clipped: true,
        resized: false,
        revealed: false,
        moved: [],
      });
      continue;
    }

    expect(before.boxes.length, 'DOM size changed between snapshots').toBe(after.boxes.length);
    const previous = before.boxes[focus.index];
    const current = after.boxes[focus.index];
    // Doc 06 §7: the focus border must not shift geometry. An element that was
    // parked off-screen (the skip link) is allowed to be revealed by focus.
    const revealed = previous !== undefined && previous.y + previous.h <= 0;
    const resized =
      previous !== undefined &&
      current !== undefined &&
      (Math.abs(current.w - previous.w) > 0.5 || Math.abs(current.h - previous.h) > 0.5);
    const moved: string[] = [];
    for (let i = 0; i < after.boxes.length; i += 1) {
      if (focus.subtree[i] === true) continue;
      const a = before.boxes[i];
      const b = after.boxes[i];
      // A helper that is parked off-screen in either snapshot cannot reflow
      // visible content; the skip link unparks and parks again as focus moves.
      if (a === undefined || b === undefined) continue;
      if (offscreen(a, before) || offscreen(b, after)) continue;
      if (
        Math.abs(a.x - b.x) > 0.5 ||
        Math.abs(a.y - b.y) > 0.5 ||
        Math.abs(a.w - b.w) > 0.5 ||
        Math.abs(a.h - b.h) > 0.5
      ) {
        moved.push(`${after.names[i] ?? `element ${i}`} ${a.x.toFixed(1)},${a.y.toFixed(1)} → ${b.x.toFixed(1)},${b.y.toFixed(1)}`);
      }
    }

    stops.push({
      name: focus.name,
      outlineWidth: focus.outlineWidth,
      outlineStyle: focus.outlineStyle,
      outlineOffset: focus.outlineOffset,
      clipped: focus.clipped,
      resized,
      revealed,
      moved: moved.slice(0, 5),
    });
  }

  expect(stops.length, 'keyboard stops').toBe(10);
  for (const stop of stops) {
    if (stop.name === 'none') continue;
    expect(stop.outlineStyle, `${stop.name} outline style`).not.toBe('none');
    expect(stop.outlineWidth, `${stop.name} outline width`).toBeGreaterThanOrEqual(2);
    expect(stop.outlineOffset, `${stop.name} outline offset`).toBeGreaterThanOrEqual(2);
    expect(stop.clipped, `${stop.name} outline clipped`).toBe(false);
    expect(stop.resized, `${stop.name} changed size on focus`).toBe(false);
    expect(stop.moved, `${stop.name} focus reflowed other content`).toEqual([]);
  }
});

test('doc 06 §2: the primary button holds AA with the hover and press overlays composited', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 900 });
  for (const theme of THEMES) {
    // The recipe detail page carries the primary action ("Start guided brew").
    await openAt(page, '/recipes/philocoffea-iced-v60');
    const measured = await page.evaluate(() => {
      interface Rgba {
        r: number;
        g: number;
        b: number;
        a: number;
      }
      const parse = (value: string): Rgba | null => {
        const trimmed = value.trim();
        const rgb = /^rgba?\(([^)]+)\)$/.exec(trimmed);
        if (rgb !== null) {
          const parts = (rgb[1] ?? '').split(/[\s,/]+/).filter((part) => part !== '');
          if (parts.length < 3) return null;
          return {
            r: Number.parseFloat(parts[0] ?? ''),
            g: Number.parseFloat(parts[1] ?? ''),
            b: Number.parseFloat(parts[2] ?? ''),
            a: parts.length > 3 ? Number.parseFloat(parts[3] ?? '1') : 1,
          };
        }
        // Custom properties keep their authored form; the build minifies
        // `rgb(41 28 22 / 0.06)` to the 8-digit hex `#291c160f`.
        const hex = /^#([0-9a-f]{6})([0-9a-f]{2})?$/i.exec(trimmed);
        if (hex === null) return null;
        const digits = hex[1] ?? '';
        const alpha = hex[2];
        return {
          r: Number.parseInt(digits.slice(0, 2), 16),
          g: Number.parseInt(digits.slice(2, 4), 16),
          b: Number.parseInt(digits.slice(4, 6), 16),
          a: alpha === undefined ? 1 : Number.parseInt(alpha, 16) / 255,
        };
      };
      const channel = (value: number): number => {
        const n = value / 255;
        return n <= 0.04045 ? n / 12.92 : Math.pow((n + 0.055) / 1.055, 2.4);
      };
      const luminance = (c: Rgba): number =>
        0.2126 * channel(c.r) + 0.7152 * channel(c.g) + 0.0722 * channel(c.b);
      const ratio = (a: Rgba, b: Rgba): number => {
        const la = luminance(a);
        const lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
      };
      const over = (top: Rgba, under: Rgba): Rgba => ({
        r: top.r * top.a + under.r * (1 - top.a),
        g: top.g * top.a + under.g * (1 - top.a),
        b: top.b * top.a + under.b * (1 - top.a),
        a: 1,
      });

      const button = document.querySelector('.btn-primary');
      if (button === null) return null;
      const style = getComputedStyle(button);
      const root = getComputedStyle(document.documentElement);
      const fg = parse(style.color);
      const base = parse(style.backgroundColor);
      const hover = parse(root.getPropertyValue('--hover-overlay'));
      const press = parse(root.getPropertyValue('--press-overlay'));
      if (fg === null || base === null || hover === null || press === null) return null;
      return {
        rest: ratio(fg, base),
        hover: ratio(fg, over(hover, base)),
        pressed: ratio(fg, over(press, base)),
      };
    });

    expect(measured, `primary button in ${theme}`).not.toBeNull();
    if (measured === null) continue;
    expect(measured.rest, `${theme} rest`).toBeGreaterThanOrEqual(4.5);
    expect(measured.hover, `${theme} hover`).toBeGreaterThanOrEqual(4.5);
    expect(measured.pressed, `${theme} pressed`).toBeGreaterThanOrEqual(4.5);
  }
});

test('doc 06 §2: the documented baseline ratios still hold', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 900 });
  for (const theme of THEMES) {
    await openAt(page, '/');
    const measured = await page.evaluate(() => {
      interface Rgba {
        r: number;
        g: number;
        b: number;
        a: number;
      }
      const parse = (value: string): Rgba | null => {
        const trimmed = value.trim();
        const rgb = /^rgba?\(([^)]+)\)$/.exec(trimmed);
        if (rgb !== null) {
          const parts = (rgb[1] ?? '').split(/[\s,/]+/).filter((part) => part !== '');
          if (parts.length < 3) return null;
          return {
            r: Number.parseFloat(parts[0] ?? ''),
            g: Number.parseFloat(parts[1] ?? ''),
            b: Number.parseFloat(parts[2] ?? ''),
            a: parts.length > 3 ? Number.parseFloat(parts[3] ?? '1') : 1,
          };
        }
        // Custom properties keep their authored form; the build minifies
        // `rgb(41 28 22 / 0.06)` to the 8-digit hex `#291c160f`.
        const hex = /^#([0-9a-f]{6})([0-9a-f]{2})?$/i.exec(trimmed);
        if (hex === null) return null;
        const digits = hex[1] ?? '';
        const alpha = hex[2];
        return {
          r: Number.parseInt(digits.slice(0, 2), 16),
          g: Number.parseInt(digits.slice(2, 4), 16),
          b: Number.parseInt(digits.slice(4, 6), 16),
          a: alpha === undefined ? 1 : Number.parseInt(alpha, 16) / 255,
        };
      };
      const channel = (value: number): number => {
        const n = value / 255;
        return n <= 0.04045 ? n / 12.92 : Math.pow((n + 0.055) / 1.055, 2.4);
      };
      const luminance = (c: Rgba): number =>
        0.2126 * channel(c.r) + 0.7152 * channel(c.g) + 0.0722 * channel(c.b);
      const ratio = (a: Rgba, b: Rgba): number => {
        const la = luminance(a);
        const lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
      };
      const root = getComputedStyle(document.documentElement);
      const token = (name: string): Rgba | null => parse(root.getPropertyValue(name));
      const accentInk = token('--color-accentInk');
      const raised = token('--color-raised');
      const canvas = token('--color-canvas');
      const accentFill = token('--color-accentFill');
      const onAccent = token('--color-onAccent');
      if (
        accentInk === null ||
        raised === null ||
        canvas === null ||
        accentFill === null ||
        onAccent === null
      ) {
        return null;
      }
      // Doc 01's raised face is translucent glass: its real colour is the token
      // composited over the canvas, so that is what the ratio is measured on.
      const face = {
        r: raised.r * raised.a + canvas.r * (1 - raised.a),
        g: raised.g * raised.a + canvas.g * (1 - raised.a),
        b: raised.b * raised.a + canvas.b * (1 - raised.a),
        a: 1,
      };
      return {
        accentOnRaised: ratio(accentInk, face),
        buttonText: ratio(onAccent, accentFill),
      };
    });

    // Doc 06 §2 baseline for the navy glass palette: accent-on-raised ≈5.03;
    // button text ≈8.75. The face is measured composited, because the raised
    // token is a translucent glass fill, not an opaque surface.
    expect(measured, `tokens in ${theme}`).not.toBeNull();
    if (measured === null) continue;
    expect(measured.accentOnRaised, `${theme} accent on raised`).toBeCloseTo(5.03, 1);
    expect(measured.buttonText, `${theme} button text`).toBeCloseTo(8.75, 1);
  }
});

test('doc 06 §5: clock digits keep their box across 00:08, 00:11, 09:59 and 10:00', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/recipes/philocoffea-iced-v60');
  await page.getByRole('button', { name: 'Start guided brew' }).click();
  await expect(page).toHaveURL(/\/brew$/);
  await page.getByRole('button', { name: 'Start', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();

  const measured = await page.evaluate(() => {
    const CLOCKS = ['00:08', '00:11', '09:59', '10:00'];
    const measure = (
      family: string | null,
    ): {
      digits: number[];
      clocks: { width: number; left: number; right: number }[];
      ch: number;
    } => {
      const probe = document.createElement('span');
      probe.className = 'type-live';
      probe.style.position = 'absolute';
      probe.style.visibility = 'hidden';
      probe.style.whiteSpace = 'pre';
      if (family !== null) probe.style.fontFamily = family;
      document.body.appendChild(probe);
      const read = (text: string): { width: number; left: number; right: number } => {
        probe.textContent = text;
        const r = probe.getBoundingClientRect();
        return { width: r.width, left: r.left, right: r.right };
      };
      const digits = '0123456789'.split('').map((digit) => read(digit).width);
      const clocks = CLOCKS.map((text) => read(text));
      const ch = read('0').width;
      probe.remove();
      return { digits, clocks, ch };
    };

    const stackProbe = document.createElement('span');
    stackProbe.className = 'type-live';
    document.body.appendChild(stackProbe);
    const stack = getComputedStyle(stackProbe)
      .fontFamily.split(',')
      .map((entry) => entry.trim())
      .filter((entry) => entry !== '');
    stackProbe.remove();

    const clock = document.querySelector('.type-live');

    return {
      stack,
      bundled: measure(null),
      // next/font injects a metric-adjusted face directly behind the bundled
      // one, so it is what a slow or failed load actually falls back to.
      metricFallback: measure(stack.slice(1).join(', ')),
      // The chain left once the bundled face and its metric fallback are gone.
      systemFallback: measure(stack.slice(2).join(', ')),
      clockBox: clock === null ? null : clock.getBoundingClientRect().width,
    };
  });

  // Doc 01 §Type: the numeric chain is the bundled Manrope first, and ends in
  // the sans-serif generic. No monospace or serif may appear anywhere in it.
  const unquoted = measured.stack.map((entry) => entry.replace(/^['"]|['"]$/g, ''));
  expect(unquoted[0], 'first entry in the stack').toBe('manrope');
  expect(measured.stack[measured.stack.length - 1], 'last entry in the stack').toBe('sans-serif');
  // No monospace generic and no serif face may appear anywhere in the chain.
  for (const entry of unquoted) {
    if (entry === 'sans-serif') continue;
    expect(entry, `stack entry "${entry}"`).not.toMatch(/mono|serif/i);
  }

  for (const [label, set] of [
    ['bundled Manrope', measured.bundled],
    ['next/font metric fallback', measured.metricFallback],
    ['system sans-serif', measured.systemFallback],
  ] as const) {
    // Doc 06 §5: 00:08 / 00:11 / 09:59 / 10:00 must not shift box or edges.
    expect(new Set(set.clocks.map((c) => c.width.toFixed(2))).size, `${label} clock widths`).toBe(1);
    expect(new Set(set.clocks.map((c) => c.left.toFixed(2))).size, `${label} left edges`).toBe(1);
    expect(new Set(set.clocks.map((c) => c.right.toFixed(2))).size, `${label} right edges`).toBe(1);
  }

  // Doc 01: font fallback must retain equal cell widths. This holds for the
  // bundled face and for next/font's metric-adjusted fallback, which is what
  // actually paints while Manrope loads. It cannot hold for the bare system
  // `sans-serif` generic: the platform face behind it is outside the app's
  // control and may ship no `tnum` table, so a single digit can be narrower.
  // The clock-box assertions above still cover that stage.
  for (const [label, set] of [
    ['bundled Manrope', measured.bundled],
    ['next/font metric fallback', measured.metricFallback],
  ] as const) {
    expect(new Set(set.digits.map((w) => w.toFixed(2))).size, `${label} digit advances`).toBe(1);
  }

  // Doc 01: reserve at least 5ch for mm:ss on the live clock itself.
  expect(measured.clockBox, 'live clock element').not.toBeNull();
  expect(measured.clockBox ?? 0, 'live clock reserved width').toBeGreaterThanOrEqual(
    5 * measured.bundled.ch - 0.5,
  );
});

test('doc 01 §Glass: reduced transparency swaps every glass face for an opaque one', async ({ page, browserName }) => {
  // Only Chromium can be asked to emulate this media feature; the other engines
  // cannot answer the question, so they skip rather than pass vacuously.
  test.skip(browserName !== 'chromium', 'only Chromium can emulate prefers-reduced-transparency');
  const cdp = await page.context().newCDPSession(page);
  await cdp.send('Emulation.setEmulatedMedia', {
    features: [{ name: 'prefers-reduced-transparency', value: 'reduce' }],
  });
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/');

  const measured = await page.evaluate(() => {
    const card = document.querySelector('.glass-card');
    if (card === null) return null;
    const style = getComputedStyle(card);
    const parts = /^rgba?\(([^)]+)\)$/.exec(style.backgroundColor.trim());
    const alpha = parts === null ? 1 : Number.parseFloat((parts[1] ?? '').split(/[\s,/]+/)[3] ?? '1');
    return {
      applies: window.matchMedia('(prefers-reduced-transparency: reduce)').matches,
      alpha,
      blur: style.backdropFilter,
    };
  });

  expect(measured, 'a glass card on the explore page').not.toBeNull();
  expect(measured?.applies, 'the emulated media query reaches the page').toBe(true);
  expect(measured?.alpha, 'glass-card background alpha under reduced transparency').toBe(1);
  expect(measured?.blur, 'glass-card backdrop-filter under reduced transparency').toBe('none');
});

test('doc 06 §9: reduced motion removes every transition and animation', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/');
  const offenders = await page.evaluate(() => {
    const out: string[] = [];
    for (const el of Array.from(document.querySelectorAll('body *'))) {
      const style = getComputedStyle(el);
      for (const duration of [style.transitionDuration, style.animationDuration]) {
        for (const part of duration.split(',')) {
          const value = part.trim();
          const ms = value.endsWith('ms') ? Number.parseFloat(value) : Number.parseFloat(value) * 1000;
          if (Number.isFinite(ms) && ms > 1) {
            out.push(`${el.tagName.toLowerCase()}.${String((el as HTMLElement).className).slice(0, 40)} ${value}`);
          }
        }
      }
    }
    return out;
  });
  expect(offenders).toEqual([]);
});

test('doc 06 §9: the modal enters in 200ms with a 4-unit rise', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 900 });
  await openAt(page, '/my-recipes');
  await page.getByRole('link', { name: 'Add recipe' }).first().click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();

  const measured = await page.evaluate(() => {
    const el = document.querySelector('dialog[open]');
    if (el === null) return null;
    const style = getComputedStyle(el);
    const keyframes = el.getAnimations().flatMap((animation) => {
      const effect = animation.effect;
      if (effect === null || !(effect instanceof KeyframeEffect)) return [];
      return effect.getKeyframes();
    });
    return {
      duration: style.animationDuration,
      timing: style.animationTimingFunction,
      keyframes: keyframes.map((frame) => ({
        offset: frame.offset ?? null,
        transform: typeof frame.transform === 'string' ? frame.transform : null,
      })),
    };
  });

  expect(measured, 'open dialog').not.toBeNull();
  if (measured === null) return;
  expect(measured.duration).toBe('0.2s');
  expect(measured.timing.replace(/\s+/g, '')).toBe('cubic-bezier(0.2,0,0,1)');
  const from = measured.keyframes.find((frame) => frame.offset === 0);
  expect(from?.transform, 'entry transform').toBe('translateY(4px)');
});
