# Liquid Glass redesign — web, 2026-12-09

Branch `hallmark-glass`. Built on top of `main` @ `5a36754` (PR #6 merged), after the
doc 06 accessibility pass (`4b56fc1`). Production build served on `:4313`.

## Hallmark · v2.0.0 (Picks block)

- **Shape** · Featured-spread Explorer, from the existing brew ledger · genre editorial · job: choose a recipe, then brew it
- **Theme** · liquid-glass, by request (warm tone-on-tone, not Apple's cold blue) · fills `.68`/`.84` light, `.62`/`.82` dark · blur 18px, saturate 140%
- **Chrome** · nav: the wordmark and a glass pill · footer: sticky glass brew bar with the primary Start/Next action
- **Hero** · the featured recipe: title left on columns 1–5, monochrome brewer right on 6–12; no eyebrow (removed for Floor 9)
- **Signature** · the brewer's rule under the title, kept at three engraved ticks; the glass fills are the second signature
- **Sections** · Explore (featured + filters + grid) · Recipe (at a glance · pour schedule · scale) · Brew (live target) · My recipes · Settings
- **Material** · real: 10 curated recipes, the brewer SVG, the product's own numbers · pictures: the SVG only · absent: photos, quotes, metrics (none invented)
- **Sweep** · Floor 0 FAIL · Reflex 2 answered · finish checks answered below

## Unslop audit (signs list)

Scope: `/`, `/recipes/hoffmann-ultimate-v60`, `/settings`, `/my-recipes`, `/brew`,
light and dark, 1440 and 390. This is **light slop**: a designed screen with a
few craft defects, so polish mode — the direction is the existing brand, not a new one.

Direction (derived from the product, not from a trend):

- **Product** · a specialty coffee recipe book and bench-side guide for home brewers who weigh what they pour
- **Character** · precise, warm, unhurried
- **World** · a bright home kitchen counter: oat linen, brushed brass, filter paper, glass carafes, morning light
- **Moments** · the featured recipe spread with its line-drawn brewer; the live brew figure in large mono numerals
- **Signature** · the brewer's rule — a brass hairline with three engraved ticks at its right end

| Sign | Where | Fix | Status |
|---|---|---|---|
| Two primary actions on one screen | My recipes empty state: header Add recipe + in-card Add recipe | header action appears only when a list exists; the single empty-state action is primary | fixed |
| Eyebrow above a heading | FeaturedSpread: small "Featured recipe" above the title | removed; the card's position and scale carry it | fixed |
| Dead band above the headline | FeaturedSpread after the eyebrow removal (text was vertically centred against a 540px visual) | grid `items-start`, so the title and visual share a top line | fixed |
| Glass card = white inner highlight + coloured shadow | `.glass-*` specular top + `shadowInk` shadow | kept: this is the requested Liquid Glass material; the shadow is the palette's own `shadowInk`, not a hue glow, and the specular is a 1px hairline | waived (direction) |
| Radial colour washes behind content | `--ambient` two accent pools behind the canvas | kept at ≤7%, tone-on-tone in the palette; they are the substrate the glass refracts, not chrome decoration | waived (direction) |
| Hairline edge plus wide soft shadow | `.glass-*` | answered: edge and diffuse are the two parts of the material; the edge holds the shape on light, the shadow separates it on dark | answered |
| Dark surface sets no text colour | `.glass-*` | added `color: var(--color-ink)` to the base and both fallback blocks | fixed |
| Long clickable label | BrewScreen "Reload to try taking ownership" | "Reload"; the sentence above explains ownership | fixed |
| Straight quotes in prose (x4 files) | JSX attributes such as `name="category"` | false positive — the linter reads attribute quotes as prose; no user-visible text changes | waived |
| Empty states bare in a reading column | `/brew`, `/settings`, `/my-recipes` | empty and settings sections are glass panels; Settings now uses the width in two columns | fixed |

Not found: emoji in the interface, gradient text, `transition-all`, `hover:scale`,
looping animation, uppercase tracked labels, arbitrary spacing values, mixed
number formats (all figures are tabular), invented testimonial/metric/logo.

## Hallmark sloplint

`node scripts/sloplint.mjs src --genre editorial --scope app`

- Before: 9 FAIL, 10 WARN.
- After: **0 FAIL, 6 WARN** — 4 false positives (JSX attribute quotes), 2 answered in the
  table above (glass edge+shadow, one accent fill with neutral/destructive outlined).
- `--render` could not run: `puppeteer-core` is not installed locally. Screenshots were
  taken with the project's Playwright instead (`web/tests/glass-shot.mjs`; the audit
  harness is `web/tests/glass-a11y.mjs`).

## Accessibility re-run against the glass build

Same harness as the doc 06 pass: 6 routes × 5 viewports (320/390/768/1024/1440) × 2 themes.

- **axe-core**: 0 violations.
- Structure: one `<main>`, one `<h1>`, heading order correct, no image without `alt`,
  no unnamed control — on every route.
- Reflow: no horizontal overflow at any viewport; 200% zoom clean.
- Targets: no interactive element under 44×44 (except the `sr-only` file input).
- Focus: 8/8 tab stops show the 2px `accentInk` ring.
- `forced-colors: active`: glass becomes opaque Canvas, `backdrop-filter: none`, linen
  and fiber textures `display:none`.
- `prefers-reduced-motion: reduce`: no positional motion; the glass keeps its material
  (transparency is not motion).
- Composited contrast on glass over the hottest ambient pool (sRGB blend, worst case):
  primary 14.4 light / 13.9 dark; muted 6.1 light / 6.8 dark. Every functional pair ≥ AA.

## Cross-engine caveat

`prefers-reduced-transparency` is a WebKit media feature; Chromium drops the rule, so
the emulation reports "rule not present" while the rule is in the stylesheet and applies
in Safari. Verify on a real Safari build before the public release. Firefox has no
`backdrop-filter` in some configurations and uses the opaque `@supports` fallback.

## Screenshots

`C:\Users\Ikhwan\AppData\Local\Temp\opencode\glass-shots\` (explore, recipe, settings,
brew, my-recipes × 1440/390 × light/dark). Baseline pre-glass shots stay beside the
doc 06 report.
