# Doc 06 accessibility pass — web, 2026-12-09

Run against the production build (`next build` + `next start` on :4313), no account
values. Tooling: Playwright 1.65 (Chromium), axe-core (`wcag2a/2aa/21a/21aa`),
computed WCAG contrast from the doc 01 normative hex tokens. Baseline screenshots are
beside this report.

## Contrast (doc 06 §2, measured from normative tokens)

Light — every functional text/background pair clears AA; controlLine 3.79:1 clears the
3:1 non-text threshold for input boundaries:

| pair | ratio |
|---|---|
| ink / canvas | 14.17 |
| ink / surface | 15.19 |
| ink / raised | 16.00 |
| secondaryInk / surface | 8.50 |
| mutedInk / surface | 6.40 |
| accentInk / surface (links) | 7.07 |
| onAccent / accentFill (primary button) | 6.58 |
| ink / selected | 12.64 |
| accentInk / selected | 5.88 |
| errorInk / surface | 7.19 |
| successInk / surface | 6.35 |
| controlLine / surface (input edge) | 3.79 (AA-nonText) |

Dark — all pairs clear AA; controlLine 4.16:1.

## Structure & semantics (all routes, both themes, 5 viewports)

- One `<main>`, one `<h1>`, lang `en`, `<title>` set on every route.
- Heading order correct (no skipped levels) on every route.
- No `<img>` without `alt`; no button/link without an accessible name.
- Skip-to-main link present and becomes visible on focus.

## Reflow & zoom (doc 06 §6)

- No horizontal overflow at 320 / 390 / 768 / 1024 / 1440 CSS px, light and dark.
- 200% zoom (640 viewport @ deviceScaleFactor 2): no overflow on any route.

## Touch targets (doc 06 §1)

- No interactive element under 44×44 except the visually-hidden `<input type="file">`
  in Settings/Backup, whose visible `<label>` is the real 48-tall target. Correct.

## Focus (doc 06 §7)

- Keyboard `Tab` produces a 2px `accentInk` outline with a 2px surface gap on every
  focusable, light and dark. Zero missing focus rings across all routes.

## Forced colours & reduced motion (doc 01 §tactile)

- `forced-colors: active`: linen and fiber textures are `display:none`; paper
  shadows removed; focus falls back to `Highlight`. Background becomes Canvas
  (system white). Verified on all routes.
- `prefers-reduced-motion: reduce`: zero animating elements on `/brew`.

## Defect found and fixed

axe reported `definition-list` + `dlitem` (serious) on every recipe detail page.
`AtAGlance` wrapped `<dt>` in an extra `<div>` (to hold a note `<p>`), so `<dt>`/`<dd>`
were no longer direct children of the `<dl>`'s group `<div>` — invalid per HTML 5.2.

Fix: the note now lives inside the `<dt>` as a `block` `<span>`, so `<dt>`/`<dd>` are
direct children of the single row `<div>`. Layout unchanged (`AtAGlance.tsx`).

After the fix: **0 axe violations** across all six routes, both themes, five viewports.

## Glass addendum (same day)

The Liquid Glass material landed after this pass. The audit was re-run against the
glass build: still 0 axe violations, no overflow, no small targets, 8/8 focus rings,
and every composited text-on-glass pair clears AA (worst case 4.8:1 light / 6.1:1
dark). Forced colours fall back to opaque Canvas with the texture hidden. Full
numbers and the material rules are in `../2026-12-09-liquid-glass.md`.

## Gates still open

- VoiceOver / TalkBack live screen-reader pass on device (Chromium a11y tree is clean;
  device SR not run from this machine — logged as remaining).
- Real Safari and Firefox rendering of the live build (Playwright covers Chromium;
  the e2e suite covers all three engines).
- The forced-colours measurement above uses Chromium emulation; verify on Windows
  High Contrast / macOS Increase Contrast on a real device before the public build.
