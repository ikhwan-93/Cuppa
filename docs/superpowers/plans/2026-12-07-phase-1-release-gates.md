# Phase 1 Release Gates Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Close every doc 06 gate for `web/` that can be measured or automated on this machine, and record the ones that need a human, a device or an account as explicitly remaining.

**Architecture:** No product behaviour changes are planned. Work is (a) widening the existing Playwright suite to Firefox and WebKit, (b) a repeatable screenshot capture config, (c) a new measurable-audit spec that asserts doc 06 §1/§2/§3/§5/§7 properties against the rendered DOM, (d) a dev-time source-link checker for the 20 catalog URLs, (e) a real Node 22 run of the gate, (f) a dated report. Defects the audit finds are fixed under TDD in the task that finds them; each fix gets a regression test.

**Tech Stack:** Next.js 16.5.0, React 19.3.1, TypeScript 5.9.3, Tailwind 4.3.5, Vitest 5.1.2, Playwright 1.65.2, Node 22 (declared) / v24.19.0 (local).

**Spec:** `docs/06-UNSLOP-QA-CHECKLIST.md`, with `docs/00-ARCHITECTURE.md`, `docs/01-DESIGN-SYSTEM.md`, `docs/03-WEB-SPEC.md` as the authorities it points at.

## Global Constraints

- Phase 1 is `web/` only. `android/` and `ios/` must not be created or edited.
- No API routes, server actions, env vars, `output: 'export'`, `vercel.json`, service worker, or runtime network in the app. Dev-time tooling (Playwright, a link checker run by hand) may use the network; shipped app code may not.
- Pinned exact versions in `package.json`; no `latest`. Adding a dev dependency requires a lockfile update in the same commit.
- `shared/recipes.json` stays the single catalog source; the link checker reads it and never writes it.
- Curated ids are permanent; a dead source link is **flagged**, never silently replaced or removed.
- Screenshots must never contain real user recipes; only seeded catalog data and the fixture custom recipe.
- `shared/brand/icon.jpg` stays stored-only: no doc requires a favicon or logo, and its design fit is an open decision in `shared/brand/README.md`.
- Report claims must match executed evidence; skipped gates are logged as remaining, never as passes.

## Review Focus

1. **WebKit behaves like Safari, not like Chromium** — `dialog` focus restore, `navigator.locks`, `AudioContext` resume, `performance.now()` anchoring. A Chromium-only pass says nothing about them; the suite must actually execute on WebKit.
2. **Firefox storage and lock semantics** — `storage` event fan-out and `navigator.locks.request` availability differ from Chromium; multi-tab tests must run there too.
3. **A source link that 403s a bot but works for a human** (Cloudflare, bot protection) — the checker must record status plus the evidence it used, and classify "blocked" separately from "dead".
4. **Seeded state for captures** — favorites, a custom recipe and a corrupt-storage warning cannot be reached quickly by clicking; seeding `localStorage` before load must be exact or the screenshots lie.
5. **200% zoom and 320 px** — clipped text, overlapping controls and horizontal overflow appear only there; the audit must include them rather than only the comfortable widths.
6. **Node 22 is declared, v24 was used** — a green run on the wrong major is not evidence for the declared engine.

---

### Task 1: Firefox and WebKit end-to-end projects

**Files:**
- Modify: `web/playwright.config.ts:16-18`
- Test: `web/tests/e2e/*.spec.ts` (existing, unmodified unless a real defect appears)

**Interfaces:**
- Consumes: existing `testDir: './tests/e2e'`, `baseURL` on port 3100, `webServer` running `npm run build && npm run start -- --port 3100`.
- Produces: three named projects — `chromium`, `firefox`, `webkit` — selectable with `npx playwright test --project=<name>`.

- [ ] **Step 1: Add the two projects**

Add `{ name: 'firefox', use: { ...devices['Desktop Firefox'] } }` and `{ name: 'webkit', use: { ...devices['Desktop Safari'] } }` alongside the existing chromium entry. Keep `fullyParallel`, `retries` and `webServer` unchanged.

- [ ] **Step 2: Install the browsers**

Run: `npx playwright install firefox webkit`
Expected: both browsers download; exit 0.

- [ ] **Step 3: Run each project separately and record the result**

Run: `npx playwright test --project=firefox` then `npx playwright test --project=webkit`
Expected: a pass/fail count per project. A failure is a finding, not a plan error.

- [ ] **Step 4: For each failure, decide defect vs. environment**

A failure is a **defect** when the app behaves differently from doc 00/03 on that engine; fix it in `web/src` and add a regression assertion to the owning spec. It is an **environment** failure when the harness cannot support the engine (for example WebKit's `navigator.locks` is unavailable and the app's documented fallback is what is being exercised); record it in the report with the observed message. Do not weaken an assertion to make a browser pass.

- [ ] **Step 5: Re-run all three projects**

Run: `npx playwright test`
Expected: every project green, or an explicitly recorded environment limitation with evidence.

- [ ] **Step 6: Commit**

```bash
git add web/playwright.config.ts web/tests/e2e web/src
git commit -m "test: run the end-to-end suite on Firefox and WebKit"
```

---

### Task 2: Measurable doc 06 audit spec

**Files:**
- Create: `web/tests/e2e/audit.spec.ts`
- Modify: `web/src/**` only if the audit finds a real defect (then also the owning e2e spec)

**Interfaces:**
- Consumes: routes `/`, `/recipes/japanese-iced-v60`, `/recipes/iced-spanish-latte`, `/my-recipes`, `/brew`, `/settings`; theme via `data-theme` on `<html>`; the token custom properties in `web/src/app/globals.css`.
- Produces: assertions named after the doc 06 section they enforce, so a failure names its gate.

- [ ] **Step 1: Write the failing audit spec**

For each audited route, at 390 px and 1440 px, in light and dark, assert:

- **§1 spacing:** every computed `padding-*`, `gap`, `row-gap`, `column-gap` and `margin-*` on visible elements is a multiple of 4, except the documented `2` hairline/optical exception. Interactive elements (`a[href], button, input, select, textarea, [role=button], [role=radio], [role=checkbox], [role=switch], [tabindex]`) have a bounding box of at least 48 × 48.
- **§2 contrast:** for every visible text node, resolve the nearest opaque ancestor background and compute the WCAG ratio with the doc 06 formula; require ≥ 4.5 for text and ≥ 3 for `controlLine`-class borders and focus outlines. Report any element whose background chain contains alpha, a gradient or a texture as `composited-unverified` rather than passing it silently.
- **§3 icons:** every icon-only control has a non-empty accessible name; decorative SVG/img is `aria-hidden` or `alt=""`.
- **§5 type:** every element whose text is a clock, ratio or measurement uses the Plex family and `font-variant-numeric` including `tabular-nums`; `document.fonts` reports the three bundled families as loaded.
- **§6 layout:** `document.documentElement.scrollWidth <= innerWidth` at 320 px and at 200% zoom (emulate with `deviceScaleFactor: 2` plus a 640 px viewport, or a CSS zoom of 2 on the root); exactly one `h1`; no element with a fixed height clips its own text.
- **§7 details:** a keyboard-focused interactive element shows an outline of at least 2 px that is not clipped by an ancestor's `overflow: hidden`.

- [ ] **Step 2: Run it and confirm it fails or passes for a stated reason**

Run: `npx playwright test audit.spec.ts --project=chromium`
Expected: each assertion either passes or fails with a message naming the element and the measured value.

- [ ] **Step 3: Fix real defects, one at a time**

For each failure that is a genuine violation of doc 01/03, change the smallest thing in `web/src` that fixes it, and add a targeted assertion to the owning e2e spec. Record the measured before/after value for the report. Do not relax the audit to make it pass.

- [ ] **Step 4: Run the audit on all three projects**

Run: `npx playwright test audit.spec.ts`
Expected: green on chromium, firefox and webkit, or a recorded engine limitation.

- [ ] **Step 5: Commit**

```bash
git add web/tests/e2e/audit.spec.ts web/src web/tests/e2e
git commit -m "test: assert the measurable doc 06 gates against the rendered page"
```

---

### Task 3: Screenshot capture for doc 06 §0

**Files:**
- Create: `web/playwright.screenshots.config.ts`
- Create: `web/tests/screenshots/capture.spec.ts`
- Create: `docs/superpowers/screenshots/2026-12-07/` (output, committed)

**Interfaces:**
- Consumes: the production server on port 3100; `localStorage` keys `cuppa.library.v1`, `cuppa.settings.v1`, `cuppa.session.v1`; the fixture recipe `VALID_CUSTOM_RECIPE` shape from `web/tests/e2e/helpers.ts`.
- Produces: one PNG per scenario/width/theme, named `<scenario>__<width>__<theme>.png`.

- [ ] **Step 1: Write the capture config**

A second Playwright config with `testDir: './tests/screenshots'`, `workers: 1`, `reporter: 'list'`, the same `baseURL` and `webServer` as the main config, and a single `chromium` project. Run it with `npx playwright test -c playwright.screenshots.config.ts` so it never mixes with the functional suite.

- [ ] **Step 2: Write the capture spec**

Scenarios, seeded through `addInitScript` before navigation where state is needed:

1. `explore-unfiltered` — `/` with no params.
2. `explore-iced-pourover` — `/?category=pour-over&temp=iced`.
3. `explore-favorites-empty` — `/?favorites=1` with an empty favorites list.
4. `detail-japanese-iced-21-7` — `/recipes/japanese-iced-v60` with the dose input set to `21.7`.
5. `detail-iced-spanish-latte-19-5` — `/recipes/iced-spanish-latte` with the dose set to `19.5`.
6. `brew-pour-cue` — a running pour-over session showing the current pour target.
7. `brew-action-cue` — a running session positioned on an action stage.
8. `brew-paused` — a paused session.
9. `brew-finished` — a finished session showing assembly and the completion actions.
10. `editor-new`, `editor-invalid`, `editor-edit` — the full-page editor in each state.
11. `settings-import-preview` — `/settings` with a valid backup file chosen and the preview open.
12. `my-recipes` — the seeded custom recipe list.
13. `storage-corrupt` — the "Couldn't load your saved data" warning with corrupt bytes present.

Widths: 390 and 1440 for every scenario, both themes (26 × 2 = 52 is too many — capture 390 and 1440 in both themes for scenarios 1, 4, 5, 6, 9, 10-invalid and 11; capture the rest at 390 light only). Additionally capture 320, 768 and 1024 for `explore-unfiltered` and `detail-japanese-iced-21-7` in light.

- [ ] **Step 3: Run the capture and verify the files**

Run: `npx playwright test -c playwright.screenshots.config.ts`
Expected: every listed PNG exists under `docs/superpowers/screenshots/2026-12-07/`, non-zero size.

- [ ] **Step 4: Look at the captures**

Open a representative subset (compact and expanded, light and dark) and check them against doc 01: one visual moment per screen, no clipped text, no overlap, correct column counts. Record findings in the report; do not edit the UI from this task — findings that need a visual change go to Task 5's report as remaining, unless they are a defect covered by Task 2.

- [ ] **Step 5: Commit**

```bash
git add web/playwright.screenshots.config.ts web/tests/screenshots docs/superpowers/screenshots
git commit -m "docs: capture doc 06 baseline screenshots for web Phase 1"
```

---

### Task 4: Catalog source-link check

**Files:**
- Create: `web/scripts/check-source-links.mjs`
- Create: `docs/superpowers/reports/2026-12-07-source-links.md`
- Read only: `shared/recipes.json`

**Interfaces:**
- Consumes: `shared/recipes.json` — 18 entries, 20 `provenance.sources[].url` values.
- Produces: a markdown table of `recipe id | title | publisher | url | status | evidence`, and a non-zero exit code when any link is dead.

- [ ] **Step 1: Write the checker**

A Node script that reads `shared/recipes.json`, collects every `provenance.sources[].url`, and for each one issues a `GET` with a desktop browser `User-Agent`, `redirect: 'follow'`, and a 20 s timeout, recording the final status and final URL. Classify:

- `ok` — final status 200–299.
- `redirect` — final status 200–299 after at least one redirect (record the chain target).
- `blocked` — 401/403/429 or a Cloudflare interstitial; the link may be fine for a human.
- `dead` — 404/410, DNS failure, TLS failure or timeout.

Never write to `shared/recipes.json`.

- [ ] **Step 2: Run it**

Run: `node scripts/check-source-links.mjs`
Expected: a table and an exit code. `blocked` links are not failures; `dead` links are.

- [ ] **Step 3: Write the report**

`docs/superpowers/reports/2026-12-07-source-links.md` with the table, the date, the User-Agent used, and a short list of links needing editorial action. Doc 06 accepts "resolve **or** are flagged for editorial action"; a flagged link is an accepted outcome, an unexamined one is not.

- [ ] **Step 4: Commit**

```bash
git add web/scripts/check-source-links.mjs docs/superpowers/reports/2026-12-07-source-links.md
git commit -m "chore: check the 20 catalog source links and record the result"
```

---

### Task 5: Node 22 gate run

**Files:**
- Create: `docs/superpowers/reports/2026-12-07-web-release-gates.md` (started here, finished in Task 6)

**Interfaces:**
- Consumes: `web/package.json` `engines.node: "22.x"`.
- Produces: evidence that the declared engine runs the gate.

- [ ] **Step 1: Fetch a Node 22 build without touching the system install**

Download `https://nodejs.org/dist/latest-v22.x/`'s Windows x64 zip into `C:\Users\Ikhwan\AppData\Local\Temp\opencode\node22`, extract it, and confirm `node --version` reports `v22.x`.

- [ ] **Step 2: Run the gate with that Node first on PATH**

With the extracted `node` and its `npm` first on `PATH`, in `web/`, run in order: `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`.
Expected: the same results as on v24, or a recorded difference. Do not run `npm install` under Node 22 — the existing `node_modules` is reused.

- [ ] **Step 3: Record the result**

Write the Node 22 version and the four results into the new report. If the download or run is impossible, record that as remaining with the reason; do not claim the engine was verified.

- [ ] **Step 4: Commit**

```bash
git add docs/superpowers/reports/2026-12-07-web-release-gates.md
git commit -m "docs: record the Node 22 gate run"
```

---

### Task 6: Final gate, report and push

**Files:**
- Modify: `docs/superpowers/reports/2026-12-07-web-release-gates.md`
- Modify: `docs/superpowers/reports/2026-12-06-web-qa.md` (supersede note only)

**Interfaces:**
- Consumes: results from Tasks 1–5.
- Produces: the dated gate report and a pushed `main`.

- [ ] **Step 1: Run the complete gate on the local Node**

Run, in `web/`: `npm run lint && npm run typecheck && npm test && npm run build && npx playwright test`
Expected: all green; record exact counts (files, tests, pages, per-project e2e results).

- [ ] **Step 2: Write the gate report**

`docs/superpowers/reports/2026-12-07-web-release-gates.md` containing: commands and results; per-gate status against doc 06 §0–§9 and the domain gates; measured findings with before/after values; screenshots index; and an explicit **Remaining** section listing: Vercel preview (owner action), the owner's PC visual review, real Safari and Firefox (Playwright WebKit/Firefox are not those browsers), screen-reader session, audible audio on a device, OS text-size and forced-colors on a real OS, cross-device Web → Android → iOS → Web round trip, and the logo decision. No badge claiming the audit is complete.

- [ ] **Step 3: Add the supersede note to the earlier report**

Prepend one line to `docs/superpowers/reports/2026-12-06-web-qa.md` pointing at the new report for cross-browser, screenshot and audit evidence.

- [ ] **Step 4: Commit and push**

```bash
git add docs/superpowers/reports
git commit -m "docs: Phase 1 web release-gate report"
git push
```

- [ ] **Step 5: Notify the owner**

Send one phone notification summarising what closed and what still needs them, then stop.

---

## Self-review

**Spec coverage.** Doc 06 §0 capture → Task 3. §1 spacing, §2 contrast/material, §3 icons, §5 type, §6 layout, §7 details → Task 2 (measurable) and Task 3 Step 4 (visual). §4 copy and §8 visuals are judgement passes that need the owner's eyes; they are listed as remaining in Task 6 Step 2. §9 micro-interactions: transition timings are measurable and belong in Task 2's assertion set if the first run shows them unasserted; the audible and reduced-motion-on-device parts are remaining. Domain gates: catalog/parity → Task 4 plus existing unit tests; scaling, timing, data-loss → existing suites re-run in Task 6; production/Vercel → remaining by owner action. Node 22 → Task 5.

**Step scan.** Each step names one action with a checkable result; the audit assertions in Task 2 Step 1 are specified by measurement, not by implementation, so the implementer still chooses the DOM traversal.

**Type consistency.** `VALID_CUSTOM_RECIPE` is referenced from `web/tests/e2e/helpers.ts` and is not redefined; the screenshot config is a separate file with its own `testDir`, so the functional suite's `testDir: './tests/e2e'` is unaffected.

**Review focus.** All six listed inputs have an owning task: WebKit (Task 1), Firefox (Task 1), bot-blocked links (Task 4 Step 1 classification), seeded capture state (Task 3 Step 2), 200%/320 (Task 2 §6 assertion), Node 22 (Task 5).

**Proportion.** The plan adds four files and one config change; it does not restate application code.
