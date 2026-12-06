# Mobile-friendly web and screen wake lock — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep the screen awake while a brew is live, and close the touch/mobile defects that no test currently measures.

**Architecture:** A new platform adapter (`src/platform/wake-lock.ts`) follows the existing `src/platform/audio.ts` pattern — injected dependencies, feature detection, never throws, no storage, no UI. It is driven from the existing `AppProviders` effect so it holds on every route. The CSS defects are fixed in `src/app/globals.css` and `src/app/layout.tsx`, and a new touch-emulated Playwright spec measures behaviour that desktop-pointer contexts cannot.

**Tech Stack:** Next.js 16.5.0 App Router, React 19.3.1, strict TypeScript 5.9.3, Tailwind 4.3.5, Vitest 5.1.2, Playwright (chromium/firefox/webkit), Screen Wake Lock API.

**Spec:** `docs/03-WEB-SPEC.md` (brew screen, storage, visibility), `docs/01-DESIGN-SYSTEM.md` (48 px targets, press feedback, gesture timings), `docs/06-UNSLOP-QA-CHECKLIST.md` (§0 capture, §1 targets, §7 state). Approved design in conversation 2026-12-07; the wake lock is a user-requested addition beyond doc 03 and Task 4 records it in the spec.

## Global Constraints

- Phase 1 touches `web/` only. No native code.
- No API routes, server actions, environment variables, `output: 'export'`, `vercel.json`, service worker, runtime network or telemetry.
- TDD: every production change needs a test that failed first. A fix without a red test is not verified.
- The wake lock is silent best-effort: no UI, no setting, no storage write, no console output, and a refusal must leave the brew unchanged.
- Zoom must stay available: no `maximum-scale`, no `user-scalable=no`.
- Do not alter recipe weights, times or source labels (doc 06).
- `shared/recipes.json` stays the single catalog source and is never written by tooling.
- Run gates in `web/`: `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npx playwright test`. The screenshot config (`playwright.screenshots.config.ts`) binds the same port 3100 and must never run concurrently with the functional config.

## Review Focus

Inputs the spec implies but no existing test exercises, each pinned by a task below:

1. **A browser refuses the wake lock** (battery saver, untrusted page) — the brew must be unaffected and nothing shown. Task 1.
2. **No Screen Wake Lock support at all** (iOS Safari before 16.4) — no throw, no UI. Task 1.
3. **The tab is hidden and becomes visible again mid-brew** — the browser releases the sentinel, so it must be re-acquired. Task 1.
4. **Two tabs on the same brew** — the observing tab must not take a second lock. Task 1.
5. **A tap on a touch device leaves a sticky `:hover` surface** — the tapped control must return to its resting surface. Task 2.

Two further conditions are pinned directly in Task 3 steps: zoom stays available, and pull-to-refresh containment applies only while a brew is live.

---

### Task 1: Screen wake lock while a brew is live

**Files:**
- Create: `web/src/platform/wake-lock.ts`
- Create: `web/tests/unit/wake-lock.test.ts`
- Modify: `web/src/components/providers/AppProviders.tsx` (the `useEffect` at lines 95–158)
- Test: `web/tests/e2e/wake-lock.spec.ts`

**Interfaces:**
- Consumes: `BrewState` from `@/platform/brew-store` (`phase: 'empty' | 'ready' | 'running' | 'paused' | 'finished'`, `ownership: 'none' | 'owner' | 'observer'`), `brew.subscribe` / `brew.getState` already used in `AppProviders`.
- Produces:

```ts
export interface WakeLockSentinelLike {
  readonly released: boolean;
  release(): Promise<void>;
  addEventListener(type: 'release', listener: () => void): void;
}
export interface WakeLockRequester {
  request(type: 'screen'): Promise<WakeLockSentinelLike>;
}
export interface ScreenWakeLockOptions {
  requester?: WakeLockRequester | null;
  isVisible?: () => boolean;
  onVisibility?: (listener: () => void) => () => void;
}
export interface ScreenWakeLock {
  setActive(active: boolean): void;
  dispose(): void;
}
export function createScreenWakeLock(options?: ScreenWakeLockOptions): ScreenWakeLock;
```

Defaults when an option is omitted: `requester` is `navigator.wakeLock` when present, otherwise `null`; `isVisible` is `document.visibilityState === 'visible'`; `onVisibility` subscribes to `document` `'visibilitychange'` and returns an unsubscribe. Both DOM defaults must be guarded by `typeof document === 'undefined'` so server rendering never touches them.

- [ ] **Step 1: Write the failing unit test**

`web/tests/unit/wake-lock.test.ts`, following `web/tests/unit/audio.test.ts` (hand-written fake, no DOM). Cases:

- `setActive(true)` requests `'screen'` exactly once; a second `setActive(true)` does not request again.
- `setActive(false)` calls `release()` on the held sentinel and a later `setActive(true)` requests again.
- A `release` event on the sentinel marks it unheld; with `active` still true and a visible event, it re-requests.
- A request that rejects is swallowed: no throw, `setActive(false)` afterwards does not call `release()` on a sentinel that was never held.
- `requester: null` makes every method a no-op without throwing.
- `dispose()` releases a held sentinel and removes the visibility listener (the fake counts removals).
- A request while `isVisible()` is false does not request; the following visible event does.

- [ ] **Step 2: Run it to verify it fails**

Run: `npm test -- wake-lock` in `web/`. Expected: FAIL, module not found.

- [ ] **Step 3: Implement `createScreenWakeLock` in `web/src/platform/wake-lock.ts`**

Hold `active`, `sentinel` and a `pending` flag. `setActive(true)` requests only when `active` was already true is *not* a reason to skip — request when `active && sentinel === null && !pending && isVisible()`. Attach a `release` listener that clears `sentinel`. Wrap `request()` and `release()` in `try`/`catch` and swallow promise rejections. Never touch storage, the DOM or the console.

- [ ] **Step 4: Run the unit test to verify it passes**

Run: `npm test -- wake-lock`. Expected: PASS.

- [ ] **Step 5: Write the failing e2e test**

`web/tests/e2e/wake-lock.spec.ts`. Install the fake before app code with `page.addInitScript`, defining `navigator.wakeLock` via `Object.defineProperty(navigator, 'wakeLock', { configurable: true, value: fake })` and recording into `window.__wakeLog = { requests: [], releases: [] }`. Start a brew the way `web/tests/e2e/brew.spec.ts` does (`goto('/recipes/hoffmann-ultimate-v60')` → `Start guided brew` → `Start`).

Cases:

- Empty `/brew` with no snapshot: zero requests.
- Ready state, before `Start`: zero requests.
- After `Start`: exactly one request; `Pause` adds none; `Finish brew` records exactly one release.
- `Reset` (confirm in the dialog) releases.
- A second page in the same context observing the session: its own log stays empty.
- A fake whose `request` rejects: no console error or warning (use `watchConsole` from `tests/e2e/helpers.ts`), the brew still runs, and no visible text mentions the screen or waking.

- [ ] **Step 6: Run it to verify it fails**

Run: `npx playwright test wake-lock --reporter=list`. Expected: FAIL on the running-brew case (zero requests recorded).

- [ ] **Step 7: Wire the keeper into `AppProviders`**

Inside the existing `useEffect`, create the keeper, then call `keeper.setActive(want)` immediately and on every brew change via a second `brew.subscribe`. `want` is `(state.phase === 'running' || state.phase === 'paused') && state.ownership !== 'observer'`. Dispose it in the effect cleanup.

- [ ] **Step 8: Run the e2e test and the gates**

Run: `npx playwright test wake-lock --reporter=list` → PASS. Then `npm run lint`, `npm run typecheck`, `npm test` → all clean.

- [ ] **Step 9: Commit**

```bash
git add web/src/platform/wake-lock.ts web/tests/unit/wake-lock.test.ts web/tests/e2e/wake-lock.spec.ts web/src/components/providers/AppProviders.tsx
git commit -m "Keep the screen awake while a brew is running or paused"
```

---

### Task 2: Touch input behaviour

**Files:**
- Modify: `web/src/app/globals.css` (`.btn-*` hover rules at lines 189–232, `.btn` at 150–177, `.text-link`, `.segmented-input`)
- Test: `web/tests/e2e/touch.spec.ts`

**Interfaces:**
- Consumes: nothing from Task 1.
- Produces: CSS behaviour only; no exported symbols.

- [ ] **Step 1: Write the failing touch spec**

`web/tests/e2e/touch.spec.ts` with `test.use({ hasTouch: true, viewport: { width: 390, height: 844 } })` — `isMobile` is deliberately omitted because Playwright does not support it in Firefox, and `hasTouch` is what the gates need. Cases:

- **Sticky hover:** on `/recipes/hoffmann-ultimate-v60`, read the favourite button's computed `background-color`, tap it with `page.tap()`, and assert the computed `background-color` and `background-image` are unchanged from the resting values (`.btn-neutral:hover` sets `recessed`; the resting value is `surface`).
- **`touch-action`:** computed `touch-action` is `manipulation` on a primary button, on a `.text-link`, and on a segmented option on `/settings`.
- **No auto-zoom on focus:** every `input`, `textarea` and `select` on `/my-recipes/new`, `/settings` and a recipe detail page has computed `font-size` ≥ 16px.
- **Brew controls:** while running, the `Pause` and `Finish brew` buttons each measure at least 48×48.

- [ ] **Step 2: Run it to verify it fails**

Run: `npx playwright test touch --reporter=list`. Expected: FAIL on sticky hover and `touch-action`.

If the sticky-hover case does **not** fail on any engine, the behavioural assertion is vacuous there: replace it with a structural assertion that the four `.btn-*:hover` rules sit inside an `@media (hover: hover)` block, read from `document.styleSheets`. Record which happened in the ledger.

- [ ] **Step 3: Fix the CSS**

- Wrap the four `.btn-primary:hover`, `.btn-neutral:hover`, `.btn-quiet:hover`, `.btn-destructive:hover` rules in `@media (hover: hover)`. Leave the `:active` rules and the focus rules untouched, and leave Tailwind's own `hover:` utilities alone — they are already gated in the built CSS.
- Add `touch-action: manipulation` to `.btn`, `.text-link` and the segmented option label.
- Add `-webkit-tap-highlight-color: transparent` to `.btn` and `.text-link` only.

- [ ] **Step 4: Run the touch spec and the gates**

Run: `npx playwright test touch --reporter=list` → PASS. Then `npm run lint`, `npm run typecheck`, `npm run build`, `npx playwright test audit.spec --reporter=list` → all clean. The audit's composited hover/press gate must still pass: desktop contexts still match `(hover: hover)`.

- [ ] **Step 5: Commit**

```bash
git add web/src/app/globals.css web/tests/e2e/touch.spec.ts
git commit -m "Stop tap targets keeping a hover surface and allow no double-tap zoom"
```

---

### Task 3: Viewport, safe areas and pull-to-refresh containment

**Files:**
- Modify: `web/src/app/layout.tsx` (add `export const viewport`)
- Modify: `web/src/app/globals.css` (`.page-frame`, new `html[data-brew-live]` rule)
- Modify: `web/src/components/providers/AppProviders.tsx` (set and clear `data-brew-live` on `<html>`)
- Test: `web/tests/e2e/touch.spec.ts` (extend)

**Interfaces:**
- Consumes: `brew.subscribe` / `brew.getState` in `AppProviders`.
- Produces: `data-brew-live="true"` on `document.documentElement` while `phase` is `running` or `paused` and this tab is not an observer; the attribute is removed otherwise.

- [ ] **Step 1: Write the failing tests**

Extend `web/tests/e2e/touch.spec.ts`:

- **Viewport meta:** the `meta[name="viewport"]` content contains `width=device-width`, `initial-scale=1` and `viewport-fit=cover`, and contains neither `user-scalable=no` nor `maximum-scale`.
- **Containment:** with no session, computed `overscroll-behavior-y` on `document.documentElement` is `auto`; while a brew is running it is `contain`; after `Finish brew` it is `auto` again.
- **Page edges:** `.page-frame` computed `padding-left` and `padding-right` are at least 16px at 390px.

- [ ] **Step 2: Run it to verify it fails**

Run: `npx playwright test touch --reporter=list`. Expected: FAIL on the viewport meta and containment cases.

- [ ] **Step 3: Implement**

- In `web/src/app/layout.tsx` add `export const viewport: Viewport = { width: 'device-width', initialScale: 1, viewportFit: 'cover' }`, importing `Viewport` from `next`. No `maximumScale`, no `userScalable`.
- In `web/src/app/globals.css`, change `.page-frame` `padding-inline: 16px` to `padding-inline: max(16px, env(safe-area-inset-left)) max(16px, env(safe-area-inset-right))` and keep the 600/960 breakpoints above it, and add `html[data-brew-live] { overscroll-behavior-y: contain; }`.
- In `AppProviders`, a third `brew.subscribe` (or extend Task 1's) sets or removes the attribute on `document.documentElement`; the cleanup removes it.

- [ ] **Step 4: Run the tests and the gates**

Run: `npx playwright test touch --reporter=list` → PASS. Then `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npx playwright test --reporter=list` → all clean.

- [ ] **Step 5: Commit**

```bash
git add web/src/app/layout.tsx web/src/app/globals.css web/src/components/providers/AppProviders.tsx web/tests/e2e/touch.spec.ts
git commit -m "Enable safe-area insets and contain pull-to-refresh during a brew"
```

---

### Task 4: Spec, report and full gate

**Files:**
- Modify: `docs/03-WEB-SPEC.md` (the brew/visibility paragraph)
- Modify: `docs/superpowers/reports/2026-12-07-web-release-gates.md`
- Modify: `.superpowers/sdd/2026-12-07-phase-1-release-gates/progress.md` (git-ignored; local ledger only)

**Interfaces:**
- Consumes: results from Tasks 1–3.
- Produces: nothing consumed by later work.

- [ ] **Step 1: Record the wake lock in the spec**

Add one sentence to the `docs/03-WEB-SPEC.md` paragraph on the live clock and visibility: while a session is running or paused and this tab is not an observer, request a screen wake lock best-effort, re-acquire it when the page becomes visible, release it otherwise, and show nothing if it is refused or unsupported. No setting, no storage write.

- [ ] **Step 2: Re-capture the screenshots**

Run `npx playwright test -c playwright.screenshots.config.ts --reporter=list` → 42 passed. Commit any PNG that changed; if none changed, record that the CSS changes are invisible at rest.

- [ ] **Step 3: Update the report**

In `docs/superpowers/reports/2026-12-07-web-release-gates.md`: add the new commands and counts, the new gates, the defects fixed (sticky hover, missing `viewport-fit=cover`, pull-to-refresh, double-tap zoom, tap highlight), and extend **Remaining** with a real device confirming the screen stays awake, real iOS Safari, and the feel of pull-to-refresh containment. Keep the statement that the audit is not complete.

- [ ] **Step 4: Append the ledger**

Add Task 1–4 lines and every `Ruling:` to `.superpowers/sdd/2026-12-07-phase-1-release-gates/progress.md`, including which sticky-hover assertion the engines actually exercised.

- [ ] **Step 5: Full gate**

Run in `web/`: `npm run lint && npm run typecheck && npm test && npm run build && npx playwright test`. Record exact counts.

- [ ] **Step 6: Commit**

```bash
git add docs/03-WEB-SPEC.md docs/superpowers/reports/2026-12-07-web-release-gates.md docs/superpowers/screenshots/2026-12-07
git commit -m "docs: record the wake lock and the touch gates"
```
