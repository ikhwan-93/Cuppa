# Web Phase 1 release gates — 2026-12-07

Branch `phase-1-release-gates`, plus the follow-up branch `mobile-and-wake-lock`
(§8). Scope: `web/` only (Phase 1). Native platforms are Phase 2 and were not
touched.

**This is not a completed audit.** Everything below is what was measured on this
machine. The passes that need a person, a device, an account or a real browser
are listed under [Remaining](#remaining) and are not claimed anywhere else.

## 1 · Commands and results

Run in `web/` on the final tree of `mobile-and-wake-lock`, which contains all of
`phase-1-release-gates`.

| Command | Result |
| --- | --- |
| `npm run lint` | exit 0, no errors, no warnings |
| `npm run typecheck` | exit 0 |
| `npm test` | 16 files, 336 tests passed |
| `npm run build` | exit 0, 27 static pages (8 routes + 18 prerendered recipes) |
| `npx playwright test` | 386 passed, 1 skipped, 0 failed, 0 flaky — 129 each on chromium and firefox, 128 on webkit |
| `npx playwright test -c playwright.screenshots.config.ts` | 42 passed, 42 PNGs written |
| `node scripts/check-source-links.mjs --browser` | 20 links, 0 dead, exit 0 |

The audit spec (`tests/e2e/audit.spec.ts`) is 57 tests per engine: 28 route
audits (7 routes × 390/1440 × light/dark), 7 breakpoint page-edge and
card-padding cases, 7 routes at 320 px, 7 routes at 200 % zoom, and 8 named
gates (focus outline, composited primary button, baseline ratios, clock digits,
reduced motion, modal entry, expanded attribution, live pour-over brew).
`tests/e2e/touch.spec.ts` adds 11 touch-emulated tests per engine and
`tests/e2e/wake-lock.spec.ts` adds 6.

### Node 22 gate

`web/package.json` declares `engines.node: "22.x"`, and the machine's system Node
is v24.19.0, so the declared engine was exercised separately.

- Downloaded `node-v22.23.5-win-x64.zip` from `https://nodejs.org/dist/latest-v22.x/`
  into `C:\Users\Ikhwan\AppData\Local\Temp\opencode\node22` and extracted it there.
  The system install was not touched.
- Ran with `node v22.23.5` and `npm 10.9.9`.
- Evidence the scripts really ran under it: in the environment npm passes to
  scripts, the extracted directory is at index 8 of `PATH` and
  `C:\Program Files\nodejs` is at index 31.
- `npm install` was **not** run; the existing `node_modules` was reused.

| Command | Result on Node v22.23.5 | Result on system Node v24.19.0 |
| --- | --- | --- |
| `npm run lint` | exit 0, no findings | exit 0, no findings |
| `npm run typecheck` | exit 0 | exit 0 |
| `npm test` | 15 files, 329 tests passed | 15 files, 329 tests passed |
| `npm run build` | exit 0, 27 static pages | exit 0, 27 static pages |

Build routes under Node 22: `/`, `/_not-found`, `/brew`, `/my-recipes`,
`/my-recipes/edit`, `/my-recipes/new`, `/my-recipes/view`, `/settings` as static
content, and `/recipes/[id]` prerendered for all 18 catalog recipes.

The only warning in either run is the Vite `configLoader: 'native'` notice about
`vitest.config.ts` being ESM syntax in a CommonJS-loaded file; it appears on both
Node versions and changes no result.

## 2 · Gate status against doc 06

Status meanings: **measured** = asserted by a test that fails on a real defect;
**reviewed** = looked at by the agent on captured images; **remaining** = needs a
person, a device, an account or a real browser.

| Gate | Status | What was measured | Not covered |
| --- | --- | --- | --- |
| §0 Capture and triage | measured + reviewed | Production build, 42 screenshots across 15 scenarios, 5 widths (320/390/768/1024/1440) on the two layout-critical screens, both themes on 7 scenarios, 200 % zoom measured per route | Real Safari and Firefox, OS text sizes, screen reader, real devices |
| §1 Spacing | measured | 4-unit grid on computed gaps, paddings and margins (layout-derived auto centring excluded), 48×48 touch targets, page edges 16/24/32 per breakpoint, card padding per breakpoint, no clipping below 390 | Separators and focus outlines occluded by hit-target expansion are only covered where the sticky-bar check reaches them |
| §2 Color, contrast and material | measured | WCAG sRGB luminance on flat pairs in both themes, hover and press overlays composited, baseline ratios, 3:1 control edges, placeholder text, no hue-wash or glow | Worst textured spot on the linen canvas, forced-colors, high-contrast |
| §3 Icons | measured | 18-unit geometry and 1.5 stroke in a 24 box, no emoji, accessible names on icon-only controls, 48 px hit region, decorative art hidden from accessibility | — |
| §4 Copy | remaining | Individual strings are asserted where a test needs them (for example “Check drawdown”, “Stop at target weight”) | The full copy pass needs the owner's eyes |
| §5 Type and digits | measured | Loaded families, `tabular-nums lining-nums` on numeric styles, equal digit advances in the bundled face, next/font's metric fallback and the system chain, identical width and edges for `00:08`/`00:11`/`09:59`/`10:00`, at least `5ch` reserved on the live clock | A dedicated `30:00` assertion was not written; the 5ch reservation covers it |
| §6 Layout | measured | 1/2/3 columns at the documented breakpoints, featured split, live 7:5, sticky bar occlusion measured at the bottom of the scroll range, no horizontal overflow 320–1440, modal focus and keyboard operability | Android Back and iOS dismissal (Phase 2) |
| §7 Details and state | measured | Concentric radii pairs, per-state surfaces, focus outline 2+2 and uncut, no geometry shift and no reflow on focus, confirmation dialogs | IME and assistive-technology passes |
| §8 Visuals | reviewed | One visual moment per screen on the captured subset, no filler visuals, no stock photography in the timer | Licensing review of visual and font assets, and the template test, need the owner |
| §9 Micro-interactions | measured | Transition timings, modal entry 200 ms with a 4-unit rise, reduced motion removes movement, no ambient loop | Audible cues on a device, frame timing on a low-end phone, screen-reader announcement counts |
| Catalog/parity | measured | 18 entries, unique ids, all validate, stock cannot be edited or deleted, deep links and unknown slugs route correctly, 20 source links checked | The two Barista Hustle links need a human check |
| Scaling | measured | Doc 00 goldens, 0.1 ties, boundary doses, out-of-range and partial drafts, collapsed targets, optional fields, restore base, stale preview cannot Start | — |
| Timing | measured | 44,999/45,000 ms cue boundary, idempotent ticks, delayed ticks, pause, early and automatic finish, reset, navigate away and back, restore without repeated cues, wall-clock jumps, invalid snapshots | Android and iOS notification behaviour (Phase 2) |
| Data loss prevention | measured | Add/edit/duplicate/delete, favorites after reload, dirty navigation, unsupported versions, duplicate JSON keys, malformed UTF-8, >2 MiB, forbidden fields, import twice, quota and denied files, unreadable storage preserved | Cross-device Web → Android → iOS → Web round trip |
| Production | remaining | — | Fresh Vercel preview, static recipe route smoke test on it |

## 3 · Defects found and fixed

Each was found by a gate that failed first.

1. **Breakpoints disagreed with doc 01.** Tailwind's `sm`/`lg` cutoffs are
   640/1024, doc 01 says 600/960, so `sm:p-5` and `lg:p-6` were inactive between
   600–639 and 960–1023. Added `--breakpoint-sm: 600px` and
   `--breakpoint-lg: 960px` to `@theme`. Measured card padding is now 16 / 20 /
   24 below 600, 600–959 and 960+.
2. **Inline text links were shorter than 48 px.** The wordmark, card titles, the
   featured title, provenance and error-summary links, back links and the storage
   notice measured 32 px tall. A new `.text-link` keeps the link inline-level and
   gives it a 48×48 minimum.
3. **The segmented radio did not cover its option in WebKit.** A radio is a
   replaced element, so `inset: 0` left it at its intrinsic 12×12; it also kept
   the UA 50 % pill radius. Added `width`/`height: 100%` and
   `border-radius: var(--radius-control)`. The red test was the WebKit
   tap-target gate on `explore`, `editor-new` and `settings`.
4. **A dose typed before the recipe page hydrated was ignored.** The field kept
   the typed value while the pour targets still described the base dose —
   measured with delayed hydration: field `15`, bloom scale target `60 g` (the
   30 g base). `RecipeDetail` now adopts whatever the field holds on mount.
   The editor fields and the segmented radios were measured the same way and
   already handled it. This defect is what the WebKit `detail.spec.ts` failure
   was; it was previously written off as a flake and is now fixed with a test
   that fails without the fix.

## 4 · Audit corrections that made the gates stricter

These changed the audit, not the app. Each was a measurement error.

- **Resting states only.** A computed style read mid-transition returns an
  interpolated colour that is neither a resting value nor a real state; a
  140 ms border-color transition measured as `rgb(100, 80, 68)` at 2.36:1 on the
  dark canvas. The audit now waits for several consecutive animation-free frames,
  because a control that is still loading can start its transition a frame after
  a single check passes.
- **Painted, not merely rendered.** Chromium lays out the content of a closed
  `<details>` on demand and reports boxes for a zero-opacity element, so the
  visual gates run over the painted subset.
- **Live style objects.** `getComputedStyle` returns a live object; every value
  is now read before any state change.
- **Composited overlays.** A flat single-colour `linear-gradient(c, c)` is the
  hover/press overlay doc 06 §2 asks to be measured after compositing, so it is
  composited and measured. `url(...)` and multi-colour gradients stay
  unverified.
- **Minified tokens.** The build minifies `rgb(41 28 22 / 0.06)` to the 8-digit
  hex `#291c160f`, so the token parser reads `#rrggbb` and `#rrggbbaa`.
- **Focus geometry.** Doc 06 §7 says the focus border must not shift geometry,
  so the test asserts the focused control does not change size and that no
  visible element reflows, using document-space boxes. An element parked
  off-screen (the skip link) may be revealed by focus.
- **Clock digits.** The test measures what doc 01 states — equal digit advances
  in three faces, identical width and edges across the four compared times, and
  at least `5ch` reserved on the live clock element. An earlier assertion that
  the rendered string must be at least 5ch wide was a misreading.
- **Vacuity thresholds.** The audit requires audited elements > 8, text > 3,
  interactive > 1 and spacing values > 10, which guards against an empty
  traversal without failing routes that legitimately render little.

## 5 · Findings for the owner (not edited)

- **Brew schedule fold.** The schedule is a 384 px scroll container
  (`max-h-96 overflow-y-auto`). The active step can sit below its fold: in
  `brew-action-cue` and `brew-finished` the “Current step” marker is not visible
  without scrolling inside the list. The active plate above the list does show
  the current step and its instruction, so the cue itself is visible. Whether the
  queue should scroll the active row into view is a design decision.
- **Error summary height.** The editor's error summary lists one link per invalid
  field, and each link now carries the 48 px hit area doc 06 requires, so an
  empty form produces a summary about 500 px tall at 390 px. Nothing is clipped.
- **Metric fallback colon.** next/font injects a `"plexMono Fallback"` face
  directly behind the bundled one. Its digits are equal (35.11 px each) but its
  colon is narrower (17.55 px). Clock widths and edges are identical across the
  four compared times in every face, so the box does not shift; this is recorded
  rather than treated as a defect.
- **Two Barista Hustle source links** return a Cloudflare 520 to a real browser.
  See `docs/superpowers/reports/2026-12-07-source-links.md`. Doc 06 accepts a
  link that is flagged for editorial action; a human should confirm before any
  catalog edit.

## 6 · Screenshots

`docs/superpowers/screenshots/2026-12-07/` — 42 PNGs, 6.23 MB, named
`<scenario>__<width>__<theme>.png`.

| Scenario | Widths and themes |
| --- | --- |
| `explore-unfiltered` | 320, 390, 768, 1024, 1440 light; 390 and 1440 dark |
| `explore-iced-pourover` | 390 light |
| `explore-favorites-empty` | 390 light |
| `detail-japanese-iced-21-7` | 320, 390, 768, 1024, 1440 light; 390 and 1440 dark |
| `detail-iced-spanish-latte-19-5` | 390 and 1440, light and dark |
| `brew-pour-cue` | 390 and 1440, light and dark |
| `brew-action-cue` | 390 light |
| `brew-paused` | 390 light |
| `brew-finished` | 390 and 1440, light and dark |
| `editor-new` | 390 light |
| `editor-invalid` | 390 and 1440, light and dark |
| `editor-edit` | 390 light |
| `settings-import-preview` | 390 and 1440, light and dark |
| `my-recipes` | 390 light |
| `storage-corrupt` | 390 light |

Capture notes: brew states come from real seeded session snapshots, so those four
scenarios show “Session restored from this browser.”, which is the app's real
behaviour for a restored session. Full-page captures scroll to the end of the
document first, because Chromium paints a sticky element at the current scroll
offset when it captures beyond the viewport; the pinned behaviour itself is
covered by the audit's sticky-occlusion gate.

Reviewed by the agent: `explore-unfiltered` (390 light, 320 light, 1440 dark),
`detail-japanese-iced-21-7` (390 light, 1440 dark),
`detail-iced-spanish-latte-19-5` (1440 dark), `brew-pour-cue` (390 dark),
`brew-action-cue` (390 light), `brew-finished` (1440 light),
`editor-invalid` (390 light), `settings-import-preview` (390 light),
`storage-corrupt` (390 light), `my-recipes` (390 light). The rest were captured
but not individually inspected.

## 7 · Known limitations of this tooling

- Playwright's WebKit and Firefox are not Safari and Firefox. They catch engine
  differences, not the shipping browsers' behaviour.
- The e2e server log records only failed requests, so an absent log line proves
  nothing about a successful request.
- The capture and audit configs both bind port 3100 and must never run at the
  same time.

## 8 · Mobile and wake-lock pass (`mobile-and-wake-lock`)

The owner asked for the screen to stop dimming during a brew and for the web app
to be mobile friendly. No test had ever run in a touch context, so "mobile
friendly" was unmeasured before this pass.

### Screen wake lock

`web/src/platform/wake-lock.ts` requests a screen wake lock while the session is
`running` or `paused` and this tab is not an observer, on any route, and
releases it otherwise. It re-acquires the lock when the page becomes visible
again, because the browser releases it when the tab is hidden. A refusal or an
unsupported browser shows nothing, writes nothing and leaves the brew unchanged;
there is no setting. `docs/03-WEB-SPEC.md` now records it as an owner-requested
addition beyond the original spec.

Measured: 7 unit tests for the keeper and 6 e2e tests per engine with a stubbed
`navigator.wakeLock` — empty and ready states request nothing, a running brew
requests once, pause adds nothing, finish and reset each release once, an
observing tab requests nothing, and a refusing stub produces no console output
and no visible text.

**Not measured:** that a real phone's screen actually stays lit. The tests
assert the requests, not the hardware.

### Defects found and fixed

5. **A tapped control kept its hover surface.** Five hand-written `:hover` rules
   were ungated (`btn-primary`, `btn-neutral`, `btn-quiet`, `btn-destructive`
   and `segmented-option`); Tailwind's own `hover:` utilities were already
   gated. Measured on the favourite button: resting `rgb(250, 245, 235)`, after
   a tap `rgb(238, 229, 215)`. All five now sit inside `@media (hover: hover)`.
6. **Safe-area insets were dead code.** No `viewport` export meant no
   `viewport-fit=cover`, so every `env(safe-area-inset-*)` was zero on a notched
   phone: the sticky brew bar's bottom padding did nothing and the page edges
   ignored the notch in landscape. The viewport now opts in and `.page-frame`
   pads by `max(16px, inset)` per side. Zoom stays fully available.
7. **A pull-to-refresh could reload the page mid-pour.** Nothing set
   `overscroll-behavior`. `html[data-brew-live]` now sets
   `overscroll-behavior-y: contain` while a brew is live and leaves the
   affordance alone everywhere else.
8. **Two quick taps could zoom the page.** No control set `touch-action`.
   `.btn`, `.text-link` and `.segmented-option` now use `manipulation`, which
   removes double-tap zoom and keeps panning and pinch-zoom.
9. **The system tap flash sat on top of doc 01's press feedback.**
   `-webkit-tap-highlight-color: transparent` on `.btn` and `.text-link` only.

### Gate corrections in this pass

- **A structural hover gate was vacuous twice.** The first walk descended only
  into `@media`, and the app's component rules live in `@layer`; the second
  treated every rule with `cssRules` as a group, but Chromium exposes
  `cssRules` on a `CSSStyleRule` for CSS nesting, so no selector was ever read.
  The walk now checks `selectorText` before descending. It lists exactly the
  five ungated rules before the fix and nothing after.
- **Tap-target size must be layout size.** Doc 01's press feedback scales a
  control to 0.98 while it is held, so the bounding box of a just-tapped Pause
  button measured 47.30 px for a 48.26 px control. The gate measures
  `offsetWidth`/`offsetHeight`. The hit area is 2 % smaller for the ~100 ms of a
  press; that follows from doc 01's specified feedback and is recorded, not
  changed.
- **A resting colour must not be read from a disabled control.** The favourite
  button is disabled until the library finishes reading and carries the
  `recessed` surface, so the gate waits for it to be enabled first.
- **Playwright's WebKit build does not implement `overscroll-behavior`.** The
  computed-style gate skips there and the `data-brew-live` attribute contract is
  asserted on every engine. Real Safari supports the property from 16.0; a
  device check is in Remaining.

## Remaining

Nothing below was verified, and no part of this report should be read as
covering it.

- **Vercel preview** — no account or project exists yet; the fresh-preview and
  static recipe route smoke test are owner actions.
- **The owner's visual review of the UI on their own machine.**
- **A real phone confirming the screen stays awake during a brew** — the wake
  lock was asserted at the API level only.
- **Real Safari and real Firefox** — Playwright WebKit and Firefox were used.
- **Real iOS Safari safe-area insets** — `viewport-fit=cover` is asserted in the
  markup; the inset values themselves need a notched device.
- **Pull-to-refresh containment felt on a device** — the computed style is
  asserted where the engine supports it; Playwright's WebKit does not.
- **Screen-reader session** — VoiceOver, NVDA and TalkBack were not run.
- **Audible audio on a device** — cue playback was never heard.
- **OS text size and forced-colors on a real OS.**
- **Cross-device round trip** — Web → Android → iOS → Web was not run; the
  native apps do not exist yet.
- **Accounts and recipe sync** — the owner asked for their own recipes to follow
  them to another device. Doc 00 says V1 has no accounts or sync and doc 03
  forbids API routes, a database and environment variables, so this is a spec
  change plus a backend, not a feature. It is parked until the owner supplies
  Supabase credentials; nothing in the app depends on it.
- **Copy (§4) and visuals (§8) judgement passes.**
- **The logo decision** — `shared/brand/icon.jpg` stays stored-only; no doc
  requires a favicon or logo, and its design fit is still open.
- **Git identity** — the repo-local identity `ikhwan-93` /
  `ikhwan-93@users.noreply.github.com` was derived from the repository URL and
  has not been confirmed.
- **Native platforms** — Android and iOS are Phase 2 and have not started.
