# Navy glass across Android, iOS and web — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make Android, iOS and web render one identical interface — the dark navy glass look in `sample.jpeg` — with no light mode.

**Architecture:** Doc 01 is the design authority, so the change starts there: one navy palette, one glass material, one navigation shape, one theme. Each platform then replaces its own token source with the shared values and deletes its light-mode branch. Type scale, spacing scale and breakpoints are unchanged. **All three platforms blur at `blur(24px)` with no saturation boost** — per the owner's final ruling ("Match sample.jpeg") after the glass-colour investigation. This supersedes both earlier decisions ("native gets no blur" and "all three blur + saturate"): measurement showed `saturate(180%)` alone moved the web face ΔE76 18.85–28.04 from the reference while the unfiltered face measured ΔE76 1.50, so saturate is the defect and blur alone is colour-neutral. Parity is verified against the reference's measured per-face hex targets (header `#13417C`, `surface` `#1F3871`, `raised` `#1D3163`, pill `#1F2E59`, canvas `#0D2E5C`), not against the token arithmetic.

**Tech Stack:** Web — Next.js, Tailwind v4, CSS custom properties in `web/src/app/globals.css`, Playwright audit in `web/tests/e2e/audit.spec.ts`. Android — Compose, `CuppaColors`/`CuppaElevation`/`CuppaShape` tokens, JUnit + instrumented tests. iOS — SwiftUI, `UserDefaults` settings, XCTest.

**Spec:** `docs/01-DESIGN-SYSTEM.md` (amended in Task 1), plus `docs/02-DATA-SCHEMA.md` and `docs/05-IOS-SPEC-AND-CLOUD-BUILD.md` for the settings change.

## Global Constraints

- Never change recipe weights, times or source labels. This plan touches presentation only.
- Never commit `.env.local`, `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`, `android/.kotlin/`, or a stray empty `.github/workflows/ios-build.yml`.
- Leave `docs/superpowers/plans/2026-12-07-android-storage.md` untouched.
- Android: TDD, pinned exact dependency versions, no DI framework, no new Gradle dependencies without approval.
- One writer per tree; stop if files change unexpectedly under you. The working tree currently holds an unrelated uncommitted hardcoded-strings lane (`HardcodedCopyTest.kt`, `BrewScreen.kt`, `StorageNotice.kt`, `LibraryScreen.kt`, `RecipeDetailScreen.kt`, `strings.xml`) — never stage it.
- The normative token values are the ones below. Where a value says "verify", the implementer must compare the rendered screen against `sample.jpeg` and adjust within the stated range.

### Normative tokens (measured from `sample.jpeg`)

| Token | Value | Source |
|---|---|---|
| `canvas` | `#0B1538` | measured, bottom band |
| `canvasTop` | `#123167` | measured, top band; the canvas is a vertical gradient between the two |
| `ambientPoolA` | `rgb(49 103 163 / 0.55)` at 18% 4% | measured glow peak `#3167A3` |
| `ambientPoolB` | `rgb(64 200 255 / 0.16)` at 92% 92% | existing cyan pool, kept |
| `surface` (glass fill) | `rgb(90 140 255 / 0.20)` | measured card face `#1C2E5A` over `#0C1536` |
| `raised` (strong glass) | `rgb(90 140 255 / 0.32)` | derived from the brighter hero card face |
| `overlay` | `rgb(16 26 60 / 0.72)` | modal face, must stay opaque enough for AA |
| `recessed` | `rgb(255 255 255 / 0.08)` | inset / neutral control fill / disabled face / skeleton. Added by controller ruling after Task 1: web and Android both reference this token for disabled buttons, skeletons, segmented tracks and neutral hover, so it cannot be dropped. |
| `surfaceOpaque` | `#1C2E5A` | web-only fully opaque stand-in for a `surface` face, used by the web reduced-transparency / no-`backdrop-filter` fallbacks. Measured, not invented: it is the plan's own composite of a `surface` face over the navy canvas. Android and iOS never use it — they always render the translucent face. Added by controller ruling after Task 1's review. |
| `raisedOpaque` | `#253B76` | web-only opaque stand-in for a `raised` face. Derived by controller-verified composite of `raised` `rgb(90 140 255 / 0.32)` over `#0C1536`. |
| `overlayOpaque` | `#0F193A` | web-only opaque stand-in for an `overlay` face. Derived by controller-verified composite of `overlay` `rgb(16 26 60 / 0.72)` over `#0C1536`. |
| `selectedOpaque` | `#2A4282` | web-only opaque stand-in for a `selected` control fill. Composite of `selected` `rgb(90 140 255 / 0.38)` over `#0C1536`. Needed because a selected chip's `selected` fill otherwise beats the bare-class fallback selectors on specificity and keeps a translucent fill while losing its blur. |
| Opaque-fallback backdrop | `#0C1536` | The backdrop all three `*Opaque` values are composited over. Normative for any future recomputation: recompute all three together over this backdrop, never individually, or the set drifts apart. It is not a palette token; it is the backdrop the plan records for the `#1C2E5A` card-face measurement, sitting between `canvas` `#0B1538` and the darker gradient bottom. |
| `glassLine` (rim) | `rgb(150 200 255 / 0.40)`, verify 0.30–0.50 | bright rim in the sample; not measurable to one value |
| `glassSpecTop` | `inset 0 1px 0 rgb(255 255 255 / 0.22)` | 1-unit top highlight |
| `ink` | `#FFFFFF` | measured title |
| `secondaryInk` | `#DFECFC` | measured body |
| `mutedInk` | `#7D8FB5` | measured label |
| `accentInk` | `#5CBAFF` | measured bright accent |
| `accentFill` | `#5CBAFF` | same accent for filled primary controls |
| `onAccent` | `#06122E` | dark navy label on the bright accent; must clear 4.5:1 |
| `selected` | `rgb(90 140 255 / 0.38)` | selected chip measured `#B6D1E4` over glass |
| `controlLine` | `rgb(150 200 255 / 0.55)` | required input boundary, must clear 3:1 |
| `hairline` | `rgb(150 200 255 / 0.18)` | decorative divider |
| `errorInk` | `#FF8A80` | carried over from the current dark palette |
| `successInk` | `#8FD6A0` | carried over |
| `shadowInk` | `#000000` | shadows only |
| `modalWash` | `rgb(3 6 18 / 0.64)` | wash behind modals |
| Textures | linen 0, fiber 0 | no paper texture under glass |
| `mutedInk` | `#B6C4DE` | **Controller ruling after Task 2, superseding the measured `#7D8FB5`.** The sample's `#7D8FB5` fails AA almost everywhere once composited: 2.45:1 on a `raised` glass face, 2.94:1 on a `surface` face, 3.89:1 on bare canvas top, reaching 5.49:1 only at the darkest canvas bottom. It is used at 48 small-label sites (12px meta), so it must clear 4.5:1. `#B6C4DE` is the closest value to the sample's hue that clears 4.5:1 on the worst glass face (`#294E98`) and everywhere lighter. Lightening the ink, not darkening the glass, is the fix: no face alpha from 0.32 down to 0.05 brings `#7D8FB5` to 4.5:1. |

Glass material, identical on all three: translucent fill, 1-unit rim, 1-unit top specular, downward shadow. **All three platforms blur at `blur(24px)` with no saturation boost** — web via `backdrop-filter`, Android via `RenderEffect`/`BlurEffect`, iOS via `UIBlurEffect`/material. A saturation boost is BANNED (measured sole cause of the reference divergence); native must match blur only. Parity is verified against the reference's measured per-face hex targets, not token arithmetic.

Radii: `control` 10, `card` 16, `featured` 24, `overlay` 28 (unchanged from web today), plus two new pill tokens `chip` and `navBar` at 999. This amends doc 01's "no pills except round icon targets" rule: the sample's filter chips and tab bar are pills.

### Font families — controller ruling after Task 2, superseding the plan's "type unchanged"

The plan's "Type scale … unchanged" covered **sizes only**. Comparing font *families* against `sample.jpeg` shows the app does not match the sample at all:

- **Figures: Manrope 500, not IBM Plex Mono.** In the sample the numbers (`15g`, `150ml`, `2:45`, `95°C`) are set in the same proportional sans as the labels. Doc 01 currently mandates Plex Mono for Figure, Live and Numeric inline, and all three platforms implement it (web `.type-figure` / `.type-live` / `--font-mono`; Android `CuppaFonts.Plex`; iOS `IBMPlexMono-Medium`). Switch Figure, Live and Numeric inline to Manrope 500. Keep `font-variant-numeric: tabular-nums lining-nums` (web) / `fontFeatureSettings "'tnum' 1, 'lnum' 1"` (Android) / `.monospacedDigit()` (iOS) so timer digits do not jitter and the `1` does not push layout — the sample's numerals are proportional but the running timer still needs stable cell widths.
- **Titles: Manrope, not Playfair Display.** In the sample the recipe title, the section heads and the `Cuppa` wordmark are all in the sans face; there is no serif anywhere in the screenshot. Doc 01's "the serif display face and the brewer art stay" is overturned. Wordmark, Display, Recipe title, Section and Card title all become Manrope at the **same weights and sizes** doc 01 already lists — only the family changes.
- **IBM Plex Mono and Playfair Display are no longer bundled** on any platform, unless a task finds a remaining use. If they are dropped, remove the font assets and their `next/font/local` / `R.font.*` / `UIAppFonts` entries so no dead font ships.
- **Sizes, line heights, tracking, the spacing scale, breakpoints (600 / 960), tap target 48 and the motion table are all unchanged.**
- Doc 01 must be amended before any platform task implements this, so the three platforms do not diverge on the family.

## Review Focus

- **A stored `light` or `system` theme on an existing install.** The setting is being removed, so a user who chose Light yesterday must still open the app today, on all three platforms, with no crash and no corrupt-settings fallback that silently discards their other settings. Pin with a test that reads a settings blob containing `theme: "light"` and asserts sound/haptics/backgroundCues survive.
- **Contrast after removing the light scheme.** The audit currently proves AA by testing both themes; with one theme the safety net is thinner. Every text/background pair on a glass face must be measured as composited, worst case, and the audit must fail if any pair drops below 4.5:1 (3:1 for focus and control edges).
- **`prefers-reduced-transparency` and `forced-colors` on web, and Increase Contrast on iOS.** With one dark scheme these still must fall back to an opaque surface rather than an unreadable translucent one. Pin with a test that forces the media query and asserts an opaque background.
- **A user who relied on light mode for daylight readability.** Removing it is the owner's decision, but the app must not become unreadable outdoors: the accent on canvas and the muted label on glass must both clear AA at their real composited values.
- **Android API 24–25.** Blur is now required on all three platforms, so this IS a capability gap: `RenderEffect`/`BlurEffect` needs API 31+. Decide and document the API 24–30 path explicitly (a pre-blurred/downsampled backdrop or an explicit fallback), because silently dropping the blur there breaks the shared material on those devices. No saturation is involved, so nothing to reproduce there. Pin with the instrumented suite on the API 24 emulator, not only on the Redmi.
- **The audit is structurally blind over the gradient canvas.** `resolveBackground` in `web/tests/e2e/audit.spec.ts` marks any pair sitting over a non-flat `background-image` as `unverified` and pushes it into the `composited` bucket. Doc 01's mandated canvas is a `linear-gradient`, so **every text pair on the page becomes unmeasurable** and the audit fails by refusing to measure rather than by finding a real failure. That blindness is how the `mutedInk` AA failure above reached a commit. Task 12 must make the audit able to measure over the gradient (sample the gradient's worst-case stop, or composite against the darkest and lightest stops and take the worse ratio) — otherwise the plan's own "the audit must fail if any pair drops below 4.5:1" requirement is unenforceable and every later AA claim is unverified.

---

## Precondition: the working tree has a second writer

`SettingsRoute.kt` and `res/values/strings.xml` carry uncommitted edits from the hardcoded-strings lane, and Task 7 also edits `SettingsRoute.kt`. One writer per tree is a standing rule, so before starting:

- [ ] Confirm the hardcoded-strings lane has either landed or been stashed, so `git status` shows no changes to `SettingsRoute.kt` or `strings.xml` that are not this plan's.
- [ ] If it has not landed, implement this plan in a worktree (`git worktree add`) and move the session there, so the two lanes never write the same file.

Stop and report if the tree changes unexpectedly at any point.

---

## File Structure

| File | Responsibility after this plan |
|---|---|
| `docs/01-DESIGN-SYSTEM.md` | The single design authority: one navy palette, one glass material, pill radii, no light/dark split |
| `web/src/app/globals.css` | Web token source: the navy palette, glass material, pill radii, gradient canvas |
| `web/src/platform/storage.ts` | `Settings` without `theme`; tolerant reader for a stored `theme` |
| `web/src/platform/settings-store.ts` | Resolved-theme plumbing deleted |
| `web/src/components/settings/SettingsScreen.tsx` | Appearance section removed |
| `web/src/components/shell/PrimaryNav.tsx` | Floating pill tab bar, pinned to the bottom |
| `web/src/components/shell/Shell.tsx` | Header holds the wordmark only; nav moves to the bottom pill |
| `android/.../ui/theme/Color.kt` | One `CuppaColors`; `LightCuppaColors` deleted |
| `android/.../ui/theme/Elevation.kt` | One `CuppaElevation`; `LightElevations` deleted |
| `android/.../ui/theme/Shape.kt` | Radii plus the two new pill tokens |
| `android/.../ui/theme/Theme.kt` | Always the navy scheme; `isSystemInDarkTheme` gone |
| `android/.../ui/components/CuppaCard.kt` | Glass face: translucent fill, rim, top specular, **blur behind it (no saturate)** |
| `android/.../ui/components/CanvasBackdrop.kt` | **New.** The gradient canvas and glow pools, drawn once behind the shell |
| `android/.../ui/navigation/Shell.kt` | Floating pill nav bar replaces `NavigationBar` and `NavigationRail` |
| `android/.../data/preferences/SettingsStore.kt` | `ThemeSetting` deleted; stored token tolerated |
| `android/.../ui/settings/SettingsRoute.kt` | Theme row removed |
| `ios/Cuppa/Design/CuppaTheme.swift` | **New.** The palette, type and shapes for SwiftUI |
| `ios/Cuppa/Design/CuppaGlass.swift` | **New.** The glass face modifier and canvas backdrop, **blur behind it (no saturate)** |
| `ios/Cuppa/App/CuppaApp.swift` | Pill tab bar replaces `TabView`; the one dark scheme is pinned, so a system light setting cannot leak in |
| `ios/Cuppa/Features/Settings/SettingsView.swift` | Appearance picker removed; stored `cuppa.theme.v1` tolerated |
| `web/tests/e2e/audit.spec.ts` | Single-theme audit, opaque-fallback assertions |
| `android/app/src/test/java/.../ThemeTokensTest.kt` | Pins the navy tokens, radii and single scheme |
| `android/app/src/test/java/.../SettingsStoreTest.kt` | Stored `theme` token tolerated, other settings survive |

---

### Task 1: Amend doc 01 into a single navy glass authority

**Files:**
- Modify: `docs/01-DESIGN-SYSTEM.md:11-57` (Color), `:59-75` (Type), `:77-81` (Spacing/shape), `:84-112` (Tactile surfaces)

**Interfaces:**
- Produces: the normative token table this plan's later tasks implement verbatim. Every later task cites "doc 01 §Color" rather than repeating values.

- [ ] **Step 1: Replace the Color section**

Delete the two-scheme light/dark table and the 2026-12-09 Liquid Glass amendment. Replace with one table whose values are exactly the Global Constraints token table above (canvas, canvasTop, surface, raised, overlay, ink, secondaryInk, mutedInk, accentInk, accentFill, onAccent, selected, controlLine, hairline, errorInk, successInk, shadowInk, modalWash, glassLine, glassSpecTop, ambientPoolA, ambientPoolB, textures 0/0). State in one sentence that the app has one appearance and does not follow the system light/dark setting.

- [ ] **Step 2: Amend the radii rule**

In Spacing/shape, replace "No pills except round icon targets if visually necessary" with: `control` 10, `card` 16, `featured` 24, `overlay` 28, and two pill tokens `chip` and `navBar` at 999, noting that filter chips and the primary nav bar are pills by product request.

- [ ] **Step 3: Replace the Tactile surfaces section**

One elevation table (E0–E3) with the navy shadow values; state that the glass face is a translucent fill plus 1-unit rim plus 1-unit top specular, that **all three platforms blur at `blur(24px)` with no saturation boost**, and that parity is verified against the reference's measured per-face hex targets rather than the token arithmetic — because the recipe alone does not guarantee identical rendering. Include the measured backdrop-dependence finding and the rule that a floating face must have a controlled fill.

- [ ] **Step 4: Verify the doc has no light-mode claim left**

Run: `Select-String -Path docs/01-DESIGN-SYSTEM.md -Pattern "Light hex","Dark hex","prefers-color-scheme","light/dark"`
Expected: no matches.

- [ ] **Step 5: Commit**

```bash
git add docs/01-DESIGN-SYSTEM.md
git commit -m "docs(01): one navy glass palette, one glass material, no light mode"
```

---

### Task 2: Web palette and glass material

**Files:**
- Modify: `web/src/app/globals.css:16-129` (the `@theme` block and `:root[data-theme='dark']`), `:163-187` (ambient layers), `:598-620` (glass classes)
- Test: `web/tests/e2e/audit.spec.ts`

**Interfaces:**
- Consumes: doc 01 §Color and §Tactile surfaces from Task 1.
- Produces: CSS custom properties `--color-*`, `--glass-*`, `--radius-chip`, `--radius-navBar`, `--ambient`; and the class contract `.glass-card`, `.glass-raised`, `.glass-overlay`, `.glass-featured`, `.glass-bar`, `.glass-pill`, `.glass-chip`, `.glass-chip[aria-pressed='true']`.

- [ ] **Step 1: Write the failing audit assertion**

In `web/tests/e2e/audit.spec.ts`, add a test that reads the computed `background-color` of `body` and of the first `.glass-card`, and asserts `body` resolves to `rgb(11, 21, 56)` and that the card's fill has an alpha below 1 and a blue-dominant hue. Run it and confirm it fails.

- [ ] **Step 2: Replace the token block**

Delete `:root[data-theme='dark']` entirely. In `@theme`, set every `--color-*` to its doc 01 navy value, set `--glass-fill`, `--glass-fill-strong`, `--glass-fill-overlay`, `--glass-line`, `--glass-spec-top` and the `--glass-shadow*` values to the doc 01 glass values, add `--radius-chip: 999px` and `--radius-navBar: 999px`, and set both texture opacities to 0.

- [ ] **Step 3: Make the canvas a gradient with glow pools**

Change the `html`/`body` background to `linear-gradient(180deg, #123167 0%, #0B1538 100%)` and keep the `body::before` ambient layer using the new `--ambient` (pool A at 18% 4%, pool B at 92% 92%).

- [ ] **Step 4: Add the chip and pill classes**

Add `.glass-pill` (fill `--glass-fill-strong`, rim, specular, radius `--radius-navBar`) and `.glass-chip` / `.glass-chip[aria-pressed='true']` (unselected fill `--glass-fill`; selected fill `--color-selected` with `color: var(--color-ink)`). Keep every existing glass class on the same fill/rim/specular recipe.

- [ ] **Step 5: Keep the opaque fallbacks**

Confirm the `@media (prefers-reduced-transparency: reduce)`, `forced-colors` and `@supports not (backdrop-filter: …)` blocks still override every glass class, including the two new ones, to an opaque surface. Add one if any is missing.

- [ ] **Step 6: Run the audit**

Run the project's audit command for `audit.spec.ts` in `web/`.
Expected: the new assertions pass and no contrast bucket fails.

- [ ] **Step 7: Commit**

```bash
git add web/src/app/globals.css web/tests/e2e/audit.spec.ts
git commit -m "feat(web): navy glass palette, gradient canvas, pill tokens"
```

---

### Task 2b: Doc 01 mandates the sans-only type families

> **Added by the controller after Task 2.** The plan said "type unchanged"; that covered sizes only. Comparing families against `sample.jpeg` showed the app matches neither: figures are a proportional sans in the sample but Plex Mono in the app, and titles are sans in the sample but Playfair serif in the app. The user approved switching both to Manrope. Doc 01 must say so before Tasks 5 and 9 copy from it.

**Files:**
- Modify: `docs/01-DESIGN-SYSTEM.md` — the Type table (lines 55-67) and the navy glass amendment (line 15).

**Interfaces:**
- Produces: the normative font-family assignment that Tasks 2c, 5 and 9 implement. Later tasks cite "doc 01 §Type" rather than repeating families.

**Steps:**

- [ ] **Step 1: Rewrite the Type table's families.** Change the family column for Wordmark, Display, Recipe title, Section and Card title from `Playfair Display` to `Manrope`, keeping each row's existing weight, size, line-height and tracking. Change Figure, Live and Numeric inline from `IBM Plex Mono` to `Manrope`. Keep the weights (500 for figure/live, 500/600 for titles as currently listed) and every numeric value in the table byte-for-byte — only the family column changes.

- [ ] **Step 2: Correct the amendment sentence.** Line 15 says "The serif display face and the brewer art stay." Replace with a statement that the sample has no serif: titles, wordmark and figures are all the sans face, and the brewer art stays. There must be no surviving claim that a serif face is in use.

- [ ] **Step 3: Fix the font-bundling and numeric prose.** Line 67 names the three bundled families, the Android `FontFamily(...)` construction, the SwiftUI `.custom(...)` names, and says "numeric values remain in Plex" and "fallbacks Georgia, system-ui, ui-monospace respectively". Update it so: Manrope is the only bundled family if no other use remains; the Android construction names only `R.font.manrope_*`; the SwiftUI names are `Manrope-Regular` / `Manrope-Medium` / `Manrope-SemiBold`; fallbacks are `system-ui` then `sans-serif`; and numeric values remain in Manrope with the tabular-figure mechanism stated per platform. Keep the requirement that a font fallback retains equal cell widths, and keep "reserve at least `5ch` for `mm:ss`" and "do not animate digit widths".

- [ ] **Step 4: Verify no serif or mono claim survives.**
  Run: `Select-String -Path docs/01-DESIGN-SYSTEM.md -Pattern "Playfair","Plex","serif","monospace","mono"`
  Expected: no match that asserts a font currently in use. A match that says a family is no longer bundled is fine; a match that still assigns a family to a role is a failure. Read each hit and judge it.

- [ ] **Step 5: Commit**
  ```bash
  git add docs/01-DESIGN-SYSTEM.md
  git commit -m "docs(01): sans-only type families, matching the sample"
  ```

---

### Task 2c: Web fonts become sans-only

> **Added by the controller after Task 2**, following Task 2b's doc 01 amendment. Task 2 already replaced the palette; this replaces the families so web matches the sample.

**Files:**
- Modify: `web/src/app/globals.css` — `--font-display` / `--font-sans` / `--font-mono` (lines 100-102) and the `.type-*` rules that reference them.
- Modify: `web/src/app/layout.tsx` — the `next/font/local` imports and the `className` on `<html>`.
- Test: `web/tests/unit/tokens.test.ts`

**Interfaces:**
- Consumes: doc 01 §Type from Task 2b.
- Produces: `--font-sans` as the only family in use; every `.type-*` rule resolving to it. No `--font-display` or `--font-mono` reference survives.

**Steps:**

- [ ] **Step 1: Write the failing test.** In `web/tests/unit/tokens.test.ts`, assert that no `--font-display`, `--font-mono`, `--font-playfair` or `--font-plex-mono` declaration survives in `globals.css`, and that `--font-sans` resolves to Manrope with a `system-ui, sans-serif` fallback. Run it and confirm it fails.

- [ ] **Step 2: Point every type rule at the sans family.** In `globals.css`, delete `--font-display` and `--font-mono` and repoint every rule that used them (`.type-figure` line 454, `.type-live` line 462, `.type-wordmark` 174, display 402, recipe title 410, section 418, card title 426, numeric 738, and any other) to `var(--font-sans)`. Keep `font-variant-numeric: tabular-nums lining-nums` on every numeric rule — the sample's figures are proportional sans but a running timer must not jitter, and the `1` must not push layout. Keep every size, weight, line-height and letter-spacing byte-for-byte.

- [ ] **Step 3: Drop the unused font imports.** In `layout.tsx`, remove the `playfair` and `plexMono` `next/font/local` declarations, their `--font-playfair` / `--font-plex-mono` variable names, and their entries in the `<html>` `className`. Keep `manrope` and its variable. Delete the WOFF2 files for the dropped families and any `@font-face` or preload referencing them.

- [ ] **Step 4: Run the tests.** Run `npx vitest run` in `web/` and `npm run typecheck`. Expected: all pass, including the new Step 1 assertions.

- [ ] **Step 5: Commit**
  ```bash
  git add web/src/app/globals.css web/src/app/layout.tsx web/tests/unit/tokens.test.ts
  git commit -m "feat(web): sans-only type, matching the sample"
  ```

---

### Task 2d: Apply the `mutedInk` contrast ruling

> **Added by the controller.** The `mutedInk` ruling was recorded in this plan's token table after Task 2, but was never propagated to doc 01 or to web's CSS — both still carry the sample's measured `#7D8FB5`, which fails AA at 48 small-label sites. This task propagates it. Tasks 5 and 9 already carry the new value in their briefs.

**Files:**
- Modify: `docs/01-DESIGN-SYSTEM.md` — the `mutedInk` row in the Color table.
- Modify: `web/src/app/globals.css` — `--color-mutedInk`.
- Modify: `web/tests/unit/tokens.test.ts` — the `mutedInk` expectation.

**Interfaces:**
- Consumes: the `mutedInk` row in this plan's Global Constraints token table.
- Produces: `mutedInk` = `#B6C4DE` on web and in doc 01, so Tasks 5 and 9 match.

**Steps:**

- [ ] **Step 1: Update doc 01.** Change the `mutedInk` row's value from `#7D8FB5` to `#B6C4DE`. Extend its usage note to record why: the sample's measured `#7D8FB5` composites to 2.45:1 on a `raised` glass face, 2.94:1 on a `surface` face and 3.89:1 on the canvas top, clearing 4.5:1 only at the canvas bottom, and it is used at 48 small-label sites; `#B6C4DE` is the closest value to the sample's hue that clears 4.5:1 on the worst glass face. Do not change any other token.

- [ ] **Step 2: Update web.** In `globals.css`, set `--color-mutedInk: #B6C4DE`. In `tokens.test.ts`, change the `mutedInk` expectation to `#B6C4DE`.

- [ ] **Step 3: Verify no stale value survives as a token.**
  Run: `Select-String -Path docs/01-DESIGN-SYSTEM.md,web/src/app/globals.css,web/tests/unit/tokens.test.ts -Pattern "7D8FB5"`
  Expected: the only match is doc 01's `mutedInk` usage note, which Step 1 requires to name the old value as the reason for the change. A match in a value position — doc 01's value cell, `--color-mutedInk`, or the test expectation — is a bug.

- [ ] **Step 4: Run the unit tests.** Run `npx vitest run` in `web/`. Expected: all pass.

- [ ] **Step 5: Commit**
  ```bash
  git add docs/01-DESIGN-SYSTEM.md web/src/app/globals.css web/tests/unit/tokens.test.ts
  git commit -m "fix(web,docs): mutedInk to #B6C4DE so small labels clear AA"
  ```

---

### Task 2e: Update the font consumers Task 2c missed

> **Added by the controller after Task 2c.** Task 2c deleted the Playfair and Plex WOFF2 files and their CSS variables, but two consumers outside its file list still reference them. Both now break: `npm run og:card` throws ENOENT, and several `audit.spec.ts` font assertions fail.

**Files:**
- Modify: `web/scripts/make-og-card.mjs`
- Modify: `web/tests/e2e/audit.spec.ts`
- Delete: `web/src/assets/fonts/OFL-IBMPlexMono.txt`, `web/src/assets/fonts/OFL-PlayfairDisplay.txt` (licences for families no longer bundled)

**Interfaces:**
- Consumes: the sans-only world from Task 2b and 2c.
- Produces: an OG card rendered in Manrope, and an audit whose font assertions describe the sans-only world.

**Steps:**

- [ ] **Step 1: Update the audit's font assertions.** In `web/tests/e2e/audit.spec.ts`:
  - The `type` bucket around lines 511-519 requires digits to render in Plex (`const isPlex = /plex/i.test(family)`, and `if (!isPlex) type.add(...)` / `else if (isTabular && !isPlex && /\d/.test(own))`). Rewrite it for the sans-only world: every text element, digits included, must resolve to the Manrope family, and numeric elements must still carry `tabular-nums`. Keep the bucket and keep it able to fail — a font regression must still be caught.
  - The token-pair list around lines 542-544 asserts `--font-playfair` / `Playfair Display` and `--font-plex-mono` / `IBM Plex Mono` exist. Replace with an assertion that only `--font-manrope` / `Manrope` is declared, and that no other family variable exists.
  - The numeric-chain test around lines 1368-1374 asserts the stack's last entry is `monospace` and names `bundled Plex` / `system monospace`. Update it to the sans chain: the stack must end in `sans-serif` and the bundled face must be Manrope. Read the surrounding `measured` construction before editing, and keep the test's intent — that the numeric chain resolves to the intended bundled face with a sane system fallback.

- [ ] **Step 2: Update the OG card script.** In `web/scripts/make-og-card.mjs`, remove the `playfair` and `plexMono` `b64(...)` reads (lines 24-27) and their `@font-face` blocks (lines 43-53 and the Plex equivalent). The card must render entirely in the bundled Manrope. Check the rest of the script for any `font-family` naming the removed faces and repoint it. Keep the card's layout, dimensions, copy and the brewer icon unchanged — only the font changes.

- [ ] **Step 3: Remove the orphaned licences.** Delete `OFL-IBMPlexMono.txt` and `OFL-PlayfairDisplay.txt` from `web/src/assets/fonts/`. Keep `OFL-Manrope.txt` — Manrope is still bundled, so its licence must ship.

- [ ] **Step 4: Verify.** Run `npx vitest run` and `npm run typecheck` in `web/`. Run `npm run og:card` and confirm it completes without ENOENT and that the output card uses Manrope. Run the audit's font-related tests and confirm the rewritten assertions pass.

- [ ] **Step 5: Commit**
  ```bash
  git add web/scripts/make-og-card.mjs web/tests/e2e/audit.spec.ts web/src/assets/fonts
  git commit -m "fix(web): sans-only font assertions and OG card"
  ```

---

### Task 2f: OG card adopts the navy glass palette

> **Added by the controller after Task 2e.** Task 2e correctly fixed only the font, per its brief. But the OG card is still rendered in the old light palette (`canvas '#F0F3F8'`, `ink '#0B1220'`, `accentInk '#0B57C2'`) — it is the social preview image for a site that is now navy-only, so it advertises an appearance the app no longer has. The plan never covered the card's colours.

**Files:**
- Modify: `web/scripts/make-og-card.mjs`
- Modify: `web/src/app/opengraph-image.png` (regenerated by the script)

**Interfaces:**
- Consumes: doc 01 §Color from Task 1, and the Manrope-only font setup from Task 2e.
- Produces: an OG card in the navy glass palette, so the social preview matches the app.

**Steps:**

- [ ] **Step 1: Repaint the card in the navy palette.** In `web/scripts/make-og-card.mjs`, replace the hardcoded colours with doc 01's navy values: `canvas` `#0B1538`, `canvasTop` `#123167`, `ink` `#FFFFFF`, `secondaryInk` `#DFECFC`, `mutedInk` `#B6C4DE`, `accentInk` `#5CBAFF`. Paint the background as the same vertical gradient the app uses (`linear-gradient(180deg, #123167 0%, #0B1538 100%)`). Keep the card's dimensions (1200x630), layout, copy and brewer icon unchanged — only colours change.

- [ ] **Step 2: Check legibility against the new background.** With a dark canvas, any element that was dark-on-light must be re-checked: the rule/divider (`hairline` `rgb(150 200 255 / 0.18)`), the small muted text (currently `#55647A`, which will be unreadable on navy — use `mutedInk` `#B6C4DE`), and the accent. Every text pair on the card must clear 4.5:1 against the composited background, measured the same way the app's own palette was. Report the ratios you computed.

- [ ] **Step 3: Regenerate and inspect.** Run `npm run og:card`, then open `web/src/app/opengraph-image.png` and confirm by eye that it reads as the same navy glass world as the app: gradient canvas, white ink, bright accent, legible small text. Confirm the output is still 1200x630.

- [ ] **Step 4: Commit**
  ```bash
  git add web/scripts/make-og-card.mjs web/src/app/opengraph-image.png
  git commit -m "feat(web): OG card in the navy glass palette"
  ```

---

### Task 3: Web settings lose the theme choice

**Files:**
- Modify: `web/src/platform/storage.ts:27-32`, `:127-137`
- Modify: `web/src/platform/settings-store.ts`
- Modify: `web/src/components/settings/SettingsScreen.tsx:48-53`
- Modify: `web/src/app/layout.tsx`
- Test: the project's existing storage/settings unit test file

**Interfaces:**
- Consumes: nothing from earlier tasks.
- Produces: `Settings { sound: boolean }` with no `theme`; `readSettings` tolerates and discards a stored `theme`.

- [ ] **Step 1: Write the failing test**

Assert that `readSettings` on a stored blob `{ theme: 'light', sound: false }` returns `{ kind: 'ok', value: { sound: false } }`, and that a blob `{ theme: 'light', sound: 'x' }` is still `corrupt`. Run and confirm the first case fails.

- [ ] **Step 2: Remove `theme` from the type and default**

In `storage.ts`, change `Settings` to `{ sound: boolean }` and `DEFAULT_SETTINGS` to `{ sound: true }`. In `readSettings`, ignore `theme` and validate only `sound`.

- [ ] **Step 3: Delete the resolved-theme plumbing**

In `settings-store.ts`, delete `ResolvedTheme`, `resolvedTheme`, `apply`, `defaultApply`, `systemDark`, the `setTheme` method and every `dataset.theme` write. The store keeps only `sound`.

- [ ] **Step 4: Remove the Appearance section**

Delete the Appearance section from `SettingsScreen.tsx` and any `data-theme` or theme script from `layout.tsx`.

- [ ] **Step 5: Run the unit tests**

Run the project's web unit test command for the storage and settings tests.
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add web/src/platform/storage.ts web/src/platform/settings-store.ts web/src/components/settings/SettingsScreen.tsx web/src/app/layout.tsx web/tests
git commit -m "feat(web): drop the theme setting, tolerate a stored theme"
```

---

### Task 3b: Update the e2e specs Task 3's deletion stranded

> **Added by the controller after Task 3.** Task 3 removed the theme setting end to end from `web/src` (verified: no `data-theme`, `dataset.theme`, `resolvedTheme`, `setTheme`, `ResolvedTheme` or `systemDark` survives anywhere in the tree). Two e2e specs outside its brief still assert the deleted world and now fail for the wrong reason. Task 12 owns only `audit.spec.ts`, so these belong to no task.

**Files:**
- Modify: `web/tests/e2e/settings.spec.ts`
- Modify: `web/tests/e2e/shell.spec.ts`

**Interfaces:**
- Consumes: the sans-only, navy-only, theme-less web from Tasks 2-3.
- Produces: an e2e suite whose theme-adjacent assertions describe the world that now exists.

**Steps:**

- [ ] **Step 1: Fix `settings.spec.ts`.** The test `theme choice persists and applies immediately` (lines 5-18) is testing a setting that no longer exists: it asserts `html[data-theme]` is `light` on load, clicks `Dark` and `System` radios, asserts persistence, and expects a "Currently showing the … theme" hint. Replace it with a test that asserts the theme choice is **gone**: `/settings` renders no Appearance/theme control, `html` carries no `data-theme` attribute, and the settings screen still renders. Do not simply delete the test — a test that proves the setting is absent is the guard against it creeping back.

- [ ] **Step 2: Fix `shell.spec.ts`.** The test `theme bootstrap applies the stored theme before paint` (lines 79-86) writes `{ theme: 'dark', sound: true }` into localStorage and asserts `html[data-theme=dark]` plus `color-scheme: dark`. Both are now false: `layout.tsx` no longer writes either. Replace it with a test that proves the opposite intent — a **stored** `theme` must be tolerated and must NOT produce a `data-theme` attribute or a `color-scheme` change, and the app must still render. This is the e2e half of Task 3's backwards-compatibility guarantee, which today is only covered by a unit test.

- [ ] **Step 3: Verify.** Run the two specs with Playwright and confirm they pass. Confirm no other e2e spec references `data-theme` or a theme radio. Run `npx vitest run` and `npm run typecheck` to confirm nothing else moved.

- [ ] **Step 4: Commit**
  ```bash
  git add web/tests/e2e/settings.spec.ts web/tests/e2e/shell.spec.ts
  git commit -m "test(web): e2e specs assert the theme setting is gone"
  ```

---

### Task 4: Web floating pill tab bar

**Files:**
- Modify: `web/src/components/shell/PrimaryNav.tsx`
- Modify: `web/src/components/shell/Shell.tsx`
- Modify: `web/src/app/globals.css` (only if the pill placement needs a rule)
- Test: `web/tests/e2e/audit.spec.ts`

**Interfaces:**
- Consumes: `.glass-pill`, `.glass-chip`, `--radius-navBar` from Task 2.
- Produces: `PrimaryNav` rendering a bottom-pinned pill bar with `aria-current="page"` on the active item and a glowing active pill.

- [ ] **Step 1: Write the failing test**

Assert that the primary nav's bounding box bottom is within 24px of the viewport bottom at 400px width, that its computed border radius is at least 999px, and that exactly one link carries `aria-current="page"`. Run and confirm it fails.

- [ ] **Step 2: Move the nav out of the header**

In `Shell.tsx`, remove `<PrimaryNav />` from the header row and render it after `<PageOutlet>` inside a `fixed inset-x-0 bottom-0 z-30` wrapper that centres the pill. Add bottom padding to the page frame so content is never hidden under the bar.

- [ ] **Step 3: Restyle the bar and items**

`PrimaryNav.tsx` keeps its `LINKS`, `aria-label="Primary"` and active-route logic, and uses `.glass-pill` for the bar. Each item becomes a pill: the selected state uses `--color-selected` plus the accent glow, the inactive state uses `--color-secondaryInk`. Every item stays at least 48px tall.

- [ ] **Step 4: Run the audit at every width**

Run the audit at 400, 700 and 1100px.
Expected: PASS, and no content element's bottom overlaps the bar.

- [ ] **Step 5: Commit**

```bash
git add web/src/components/shell/PrimaryNav.tsx web/src/components/shell/Shell.tsx web/src/app/globals.css web/tests/e2e/audit.spec.ts
git commit -m "feat(web): floating pill tab bar"
```

---

### Task 4c: Remove the saturation boost and retune the canvas to the reference

> **Added by the controller after the glass-colour investigation, on the owner's ruling "Match sample.jpeg".** Doc 01 now bans a saturation boost on a glass face (commit `b4451c4`), but `web/src/app/globals.css` still ships it. Separately, the bare canvas is ΔE76 8.67 from the reference with no glass on it at all, so the palette itself — not the filter — needs retuning.

**Files:**
- Modify: `web/src/app/globals.css`
- Modify: `docs/01-DESIGN-SYSTEM.md` (the canvas rows, if the retune changes a token)
- Modify: `web/tests/unit/tokens.test.ts` (pin the new values)
- Test: `web/tests/e2e/audit.spec.ts`

**Interfaces:**
- Consumes: doc 01's banned-saturation rule and measured per-face targets from `b4451c4`; the reference measurements in `.superpowers/sdd/glass-colour-investigation.md`.
- Produces: a web glass face with `blur(24px)` and no saturation boost, and a canvas whose measured colour is within ΔE76 2 of the reference.

**Steps:**

- [ ] **Step 1: Remove the saturation boost.** Drop `saturate(var(--glass-saturate))` from both `backdrop-filter` declarations (around lines 653-654) and delete the `--glass-saturate` token (line 81). Keep `blur(var(--glass-blur))` at 24px. Check every other `backdrop-filter` in the file — the nav pill, chips and any overlay may declare their own.

- [ ] **Step 2: Measure the reference canvas properly before retuning.** The investigation's `#0D2E5C` came from one point in a JPEG. Sample the reference at many points across bare-canvas regions — between cards, page margins, above and below the content — and report the **median** and the spread. JPEG compression and any screen-capture artifacts mean a single pixel is not trustworthy. Say plainly if the spread is too wide to define a target, and if so, pick the region that most clearly represents the app backdrop and justify it.

- [ ] **Step 3: Retune the canvas tokens.** Adjust `canvas` and `canvasTop` so the rendered gradient matches the reference's measured canvas within **ΔE76 2**, measured on a real render, not computed by hand. Keep the gradient direction and the two ambient pools; only the values move. Record old → new for each token and the resulting measured value.
  - Note the reference's top band is *not* a glass header — the reference has no glass header — so do not map the reference's top band onto the app's glass bar. Compare the app's bare canvas to the reference's bare canvas, and the app's glass faces to the reference's card faces.

- [ ] **Step 4: Re-verify every face against the targets.** Measure the rendered app and report the ΔE76 against doc 01's per-face targets: header `#13417C`, `surface` card `#1F3871`, `raised` `#1D3163`, nav pill `#1F2E59`, canvas `#0D2E5C`. Every face must be within ΔE76 2, or state which cannot be and why.
  - The nav pill is expected to still fail this, because its colour is backdrop-dependent — that is Task 4b's job, not yours. Measure it, report it, and leave the fill alone.

- [ ] **Step 5: Confirm contrast improved, not regressed.** Compute the contrast of every text colour against its face at the new values, and compare to the pre-change numbers. Removing saturate was measured to *improve* contrast (`ink` on the unfiltered card 10.84:1 vs 10.03:1), so a regression means something else moved. Report the table.

- [ ] **Step 6: Verify.** Run `npx vitest run` and `npm run typecheck` in `web/`. Update `tokens.test.ts` to pin the new canvas values and to assert no `saturate(` survives in any `backdrop-filter`. Run the audit and confirm **no new failure** versus the pre-existing baseline — it is already red from the known gradient-blindness defect assigned to Task 12. Do not chase green and do not edit any assertion to hide a failure.

- [ ] **Step 7: Commit**
  ```bash
  git add web/src/app/globals.css docs/01-DESIGN-SYSTEM.md web/tests/unit/tokens.test.ts web/tests/e2e/audit.spec.ts
  git commit -m "fix(web): drop the saturation boost and match the reference canvas"
  ```

---

### Task 4b: Pin the nav pill's colour so it is not backdrop-dependent

> **Added by the controller after the glass-colour investigation, at the owner's request ("but fix the pill").** Measurement showed the nav pill's colour depends on what scrolls beneath it: it floats over the bottom canvas edge, over card content and over the cyan `ambientPoolB` region, so the 24px blur mixes those into it. The pill measured ΔE76 **23.0** between blurred (`#34518D`) and unfiltered (`#4A70CF`), and its contrast therefore changed with page content. A floating chrome element must have a controlled fill.

**Files:**
- Modify: `web/src/app/globals.css` (the `.glass-pill` / `.nav-bar-anchor` region)
- Modify: `docs/01-DESIGN-SYSTEM.md` if a new token is needed
- Test: `web/tests/e2e/audit.spec.ts`

**Interfaces:**
- Consumes: `.glass-pill` from Task 2, the nav bar from Task 4, the measured values from the glass-colour investigation.
- Produces: a nav pill whose measured colour is stable regardless of what is behind it, and whose text clears AA at that colour.

**Steps:**

- [ ] **Step 1: Measure the pill's current variance.** With the app rendered, scroll each route to top, middle and end, and over a card and over bare canvas. Record the pill's measured fill colour and the computed contrast of the item text (`secondaryInk` `#DFECFC` inactive, `ink` `#FFFFFF` active) at each. This is the baseline that proves the problem and later proves the fix. Record the spread as a ΔE76 range.

- [ ] **Step 2: Choose a controlled fill.** Give the pill enough of its own opacity that scrolling content cannot change its measured colour. Options: raise its fill alpha, or give it a dedicated `navBar` token composited to a controlled value. State the arithmetic if you add a token, and add it to doc 01 alongside the other faces so Tasks 5 and 9 can copy it.
  - **Constraint:** the result must keep the pill recognisably glass — translucent with a rim and specular — not become a flat opaque bar. The user chose glass; this is a legibility and stability fix, not a return to opaque chrome.
  - **Constraint:** every text colour on the pill must clear **4.5:1** at the worst case over every route and scroll position. `secondaryInk` on the current unfiltered pill was 3.89:1, which fails; the fix must make the pill's own fill carry that.

- [ ] **Step 3: Verify the colour is now stable.** Re-run Step 1's measurement. The spread across routes and scroll positions must be small enough that the pill reads as one colour — report the new ΔE76 range and the worst-case contrast ratio. Confirm the pill still shows a visible backdrop refraction (glass), and that the 1-unit rim and top specular are intact.

- [ ] **Step 4: Check the fallback blocks.** `.glass-pill` appears in the three opaque-fallback blocks and the `forced-colors` block. Confirm your change leaves each consistent: the fallback must still take the pill's own opaque face, and `forced-colors` must still hand over to system colours.

- [ ] **Step 5: Verify.** Run `npx vitest run` and `npm run typecheck` in `web/`. Run the audit and confirm **no new failure** versus the pre-existing baseline — the audit is already red from the known gradient-blindness defect assigned to Task 12, so do not chase green and do not edit any assertion to hide a failure.

- [ ] **Step 6: Commit**
  ```bash
  git add web/src/app/globals.css docs/01-DESIGN-SYSTEM.md web/tests/e2e/audit.spec.ts
  git commit -m "fix(web): pin the nav pill's colour against its backdrop"
  ```

---

### Task 5: Android tokens become one navy scheme

**Files:**
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Color.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Elevation.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Shape.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Theme.kt`
- Test: `android/app/src/test/java/com/cuppa/coffee/ui/theme/ThemeTokensTest.kt`

**Interfaces:**
- Consumes: doc 01 §Color and §Tactile surfaces from Task 1.
- Produces: `CuppaColors` (single instance `NavyCuppaColors`), `CuppaElevation` (single instance `NavyElevations`), `CuppaShape.chip` / `CuppaShape.navBar`, and `CuppaTheme` with no `darkTheme` parameter.

- [ ] **Step 1: Write the failing token test**

Rewrite `ThemeTokensTest` to assert the navy values from the Global Constraints table on `NavyCuppaColors`, assert `NavyElevations` against doc 01's single elevation table, and assert `CuppaShape.control == 10.dp`, `card == 16.dp`, `featured == 24.dp`, `overlay == 28.dp`, and `chip`/`navBar` both `RoundedCornerShape(percent = 50)`. Add a test that `LocalCuppaIsDark` resolves `true`. Run and confirm it fails to compile.

- [ ] **Step 2: Replace the palettes**

In `Color.kt`, delete `LightCuppaColors` and rename `DarkCuppaColors` to `NavyCuppaColors` with the doc 01 navy values, adding the `glassLine`, `glassSpecTop`, `ambientPoolA`, `ambientPoolB` and `canvasTop` fields the glass face and backdrop need. In `Elevation.kt`, delete `LightElevations` and rename `DarkElevations` to `NavyElevations`; make `CuppaHighlight` expose one alpha.

- [ ] **Step 3: Add the pill radii**

In `Shape.kt`, set `control` 10, `card` 16, `featured` 24, `overlay` 28, and add `chip` and `navBar` as `RoundedCornerShape(percent = 50)`. Update the doc comment to say pills are allowed for chips and the nav bar.

- [ ] **Step 4: Make the theme single-scheme**

In `Theme.kt`, delete the `darkTheme` parameter and the `isSystemInDarkTheme()` import, always build one `darkColorScheme` from `NavyCuppaColors`, and provide `LocalCuppaIsDark` as a constant `true`.

- [ ] **Step 5: Make the type sans-only** (added by the controller; doc 01 §Type from Task 2b)

In `Type.kt`, repoint every `playfair(...)` call and every `Plex` use to Manrope. The wordmark, display, recipe title, section and card title currently build with `CuppaFonts.Playfair`; the figure, live and numeric styles build with `CuppaFonts.Plex`. Change the family to `CuppaFonts.Manrope` and keep every size, line height, weight and tracking value unchanged — only the family changes. Keep `fontFeatureSettings = "'tnum' 1, 'lnum' 1"` on every numeric style so timer digits do not jitter.

If no style references `Playfair` or `Plex` afterwards, delete both `FontFamily` declarations and remove the `playfair_display_*` and `ibm_plex_mono_*` font resources from `res/font/` so no dead font ships. If a use remains that you cannot repoint, keep the family and report it.

Assert in `ThemeTokensTest` that no style in `CuppaTypography` resolves to a family other than Manrope.

- [ ] **Step 6: Run the unit tests**

Run: `.\gradlew.bat :app:testDebugUnitTest --console=plain` in `android/`
Expected: `ThemeTokensTest` passes. Read the XML results under `android/app/build/test-results/testDebugUnitTest/` for true counts — PowerShell can report a misleading exit code when Gradle writes to stderr.

- [ ] **Step 7: Commit**

```bash
git add android/app/src/main/java/com/cuppa/coffee/ui/theme android/app/src/test/java/com/cuppa/coffee/ui/theme/ThemeTokensTest.kt
git commit -m "feat(android): one navy token set, pill radii, sans-only type, no light scheme"
```

---

### Task 6: Android glass face and gradient canvas

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/CanvasBackdrop.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/components/CuppaCard.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/navigation/Shell.kt` (to place the backdrop)
- Test: `android/app/src/androidTest/java/com/cuppa/coffee/ui/components/CuppaCardTest.kt` (create if absent)

**Interfaces:**
- Consumes: `NavyCuppaColors`, `NavyElevations`, `CuppaShape` from Task 5.
- Produces: `CanvasBackdrop(modifier: Modifier = Modifier)` and a `CuppaCard` rendering a translucent glass face.

- [ ] **Step 1: Write the failing instrumented test**

Assert that the backdrop's top colour differs from its bottom colour and that a `CuppaCard` reports a fill alpha below 1. Run and confirm it fails.

- [ ] **Step 2: Add the backdrop**

`CanvasBackdrop` fills the box with `Brush.verticalGradient(listOf(canvasTop, canvas))` and draws the two glow pools as radial gradients clipped to the box, drawn once behind the shell.

- [ ] **Step 3: Make `CuppaCard` a glass face**

Replace the opaque fill with the translucent glass fill, keep the 1-unit rim at `glassLine`, keep the 1-unit top specular at `glassSpecTop`, and keep the downward shadows from `NavyElevations`. **Add blur behind the face** — `blur(24px)` — via `RenderEffect`/`BlurEffect` on API 31+ with an explicit documented path for API 24–30. **Do not add any saturation boost** (banned by doc 01). Verify the rendered face against the reference's measured per-face hex targets rather than the token arithmetic. Remove the linen and fiber texture calls.

- [ ] **Step 4: Place the backdrop behind the shell**

In `Shell.kt`, draw `CanvasBackdrop()` as the first child of the outer `BoxWithConstraints` so every screen sits on it, and set the Scaffold's `containerColor` to `Color.Transparent`.

- [ ] **Step 5: Run the instrumented suite**

Run: `.\gradlew.bat :app:connectedDebugAndroidTest --console=plain` in `android/`
Expected: PASS on the connected device.

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/java/com/cuppa/coffee/ui/components android/app/src/main/java/com/cuppa/coffee/ui/navigation/Shell.kt android/app/src/androidTest
git commit -m "feat(android): glass card face and gradient canvas"
```

---

### Task 7: Android settings lose the theme choice

**Files:**
- Modify: `android/app/src/main/java/com/cuppa/coffee/data/preferences/SettingsStore.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/settings/SettingsRoute.kt`
- Test: `android/app/src/test/java/com/cuppa/coffee/data/preferences/SettingsStoreTest.kt`

**Interfaces:**
- Consumes: nothing from earlier tasks.
- Produces: `Settings` without `theme`; a `SettingsStore` that ignores a stored `theme` token and keeps `sound`, `haptics` and `backgroundCues`.

- [ ] **Step 1: Write the failing test**

Write `theme = "light"`, `sound = false`, `haptics = false` and `backgroundCues = true` into the DataStore, collect `settings`, and assert the emitted value is `Settings(sound = false, haptics = false, backgroundCues = true)`. Add a second case with an unrecognised theme token asserting it does not throw. Run and confirm it fails to compile.

- [ ] **Step 2: Delete the theme setting**

In `SettingsStore.kt`, delete `ThemeSetting`, the `theme` field, `setTheme`, `themeOf` and the `KEY_THEME` read. Keep the key declaration unused-free by removing it too; an existing token in a user's file is simply never read.

- [ ] **Step 3: Remove the Theme row**

In `SettingsRoute.kt`, delete the `Text("Theme")` line, its `Segmented(ThemeSetting.entries, …)` call and the `ThemeSetting` import.

- [ ] **Step 4: Run the tests**

Run: `.\gradlew.bat :app:testDebugUnitTest --console=plain` in `android/`
Expected: `SettingsStoreTest` passes.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/cuppa/coffee/data/preferences/SettingsStore.kt android/app/src/main/java/com/cuppa/coffee/ui/settings/SettingsRoute.kt android/app/src/test/java/com/cuppa/coffee/data/preferences/SettingsStoreTest.kt
git commit -m "feat(android): drop the theme setting, tolerate a stored theme"
```

---

### Task 8: Android floating pill nav bar

**Files:**
- Modify: `android/app/src/main/java/com/cuppa/coffee/ui/navigation/Shell.kt` (`PrimaryNavBar`, `PrimaryNavRail`)
- Test: `android/app/src/androidTest/java/com/cuppa/coffee/ui/navigation/ShellTest.kt`

**Interfaces:**
- Consumes: `CuppaShape.navBar`, `NavyCuppaColors.selected` from Task 5; the glass face from Task 6.
- Produces: a single `PrimaryNavBar` used at every width; the rail is deleted.

- [ ] **Step 1: Write the failing instrumented test**

Assert that the primary nav's bottom edge sits within 24dp of the window bottom at 400dp width and that its shape is a full pill, then assert the same at 1100dp width. Assert exactly one item is selected. Run and confirm it fails.

- [ ] **Step 2: Replace the bar and delete the rail**

Delete `PrimaryNavRail`, the `useRail` branch and the `NavigationRail`/`NavigationRailItem` imports. Build one pill bar: a glass face with `CuppaShape.navBar`, centred and inset from the screen edges, each item at least 48dp, the active item using `selected` plus an accent glow. Draw it with the project's own modifiers rather than `NavigationBarItemDefaults` so the rim and pill stay under this plan's control.

- [ ] **Step 3: Keep the insets correct**

The bar must clear the navigation-bar inset, and the content area must keep bottom padding so no screen's last element hides under the pill. Confirm the existing status-bar padding on the wordmark is unchanged.

- [ ] **Step 4: Run the instrumented suite**

Run: `.\gradlew.bat :app:connectedDebugAndroidTest --console=plain` in `android/`
Expected: PASS, including the existing header-clearance tests.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/cuppa/coffee/ui/navigation/Shell.kt android/app/src/androidTest/java/com/cuppa/coffee/ui/navigation/ShellTest.kt
git commit -m "feat(android): floating pill nav bar at every width"
```

---

### Task 9: iOS tokens and glass face

**Files:**
- Create: `ios/Cuppa/Design/CuppaTheme.swift`
- Create: `ios/Cuppa/Design/CuppaGlass.swift`
- Modify: every view under `ios/Cuppa/Features/`, and `ios/Cuppa/App/CuppaApp.swift`
- Test: `ios/CuppaTests/CuppaThemeTests.swift` (new)

**Interfaces:**
- Consumes: doc 01 §Color and §Tactile surfaces from Task 1.
- Produces: `enum CuppaPalette` with the navy tokens as `Color`; `enum CuppaType` with the existing face/size pairs; `enum CuppaShapes` with `control`/`card`/`featured`/`overlay`/`chip`/`navBar`; `struct CuppaGlass: ViewModifier` with `.cuppaGlass(_:)`; `.canvasBackdrop()`.

- [ ] **Step 1: Write the failing test**

Assert `CuppaPalette.canvas` resolves to `#0B1538`, `ink` to `#FFFFFF`, `accentInk` to `#5CBAFF` and `mutedInk` to `#B6C4DE` by reading each colour's components, and assert `CuppaShapes.chip` is a full capsule. Run with `xcodebuild test` and confirm it fails to compile.

> `mutedInk` is `#B6C4DE`, not the sample's measured `#7D8FB5` — see the Global Constraints token table for the contrast ruling.

- [ ] **Step 2: Create the palette, type and shapes**

`CuppaTheme.swift` holds `CuppaPalette`, `CuppaType` and `CuppaShapes` with the doc 01 values. Colours are declared as sRGB `Color(red:green:blue:)` so they match the hex exactly, with no dynamic-colour resolution and no asset-catalog colours.

- [ ] **Step 3: Create the glass modifier**

`CuppaGlass.swift` provides a `ViewModifier` applying the translucent fill, the 1pt rim at `glassLine`, the 1pt top specular and the downward shadow, plus `.canvasBackdrop()` for the gradient canvas and two glow pools. It must also blur the backdrop behind the face — `blur(24px)`, matching web — via `UIBlurEffect`/material, with **no saturation boost** (banned by doc 01; measured as the sole cause of the reference divergence). Verify the iOS face against the reference's measured per-face hex targets, not the token arithmetic.

- [ ] **Step 4: Apply the tokens across the views**

Replace the `.foregroundStyle(.red)` error texts with `CuppaPalette.errorInk`, `.foregroundStyle(.secondary)` with `CuppaPalette.mutedInk`, and the ad-hoc `.font(.title)`/`.headline`/`.caption` calls with `CuppaType` equivalents. Give every card, the featured plate, the chips and the settings groups the glass modifier. Keep every existing accessibility modifier untouched.

- [ ] **Step 4b: Make the type sans-only** (added by the controller; doc 01 §Type from Task 2b)

Repoint every `PlayfairDisplay-*` and `IBMPlexMono-*` font reference to Manrope. `CuppaType` must expose only Manrope faces: `Manrope-Regular`, `Manrope-Medium`, `Manrope-SemiBold`. The wordmark, recipe title and section heads currently use `.custom("PlayfairDisplay-SemiBold", …)` / `PlayfairDisplay-Medium`; `RecipeDetail.swift:32` uses `.custom("IBMPlexMono-Medium", …)` with `.monospacedDigit()`. Change the family name and keep every size, `relativeTo:` and weight unchanged. Keep `.monospacedDigit()` on every numeric text so timer digits do not jitter.

Update the `UIAppFonts` entries in doc 05 / the project so only the Manrope TTFs are bundled, and remove the Playfair and Plex font files and their Info.plist entries. If a view still needs a serif or mono face that you cannot repoint, keep it and report it.

Extend `CuppaThemeTests` to assert that no `CuppaType` face resolves to a family other than Manrope.

- [ ] **Step 5: Run the iOS tests**

Run: `xcodebuild test -scheme Cuppa -destination 'platform=iOS Simulator,…'`
Expected: PASS, including the existing copy and font tests.

- [ ] **Step 6: Commit**

```bash
git add ios/Cuppa/Design ios/Cuppa/Features ios/Cuppa/App ios/CuppaTests
git commit -m "feat(ios): navy palette, glass face, sans-only type and shapes"
```

---

### Task 10: iOS settings lose the theme choice

**Files:**
- Modify: `ios/Cuppa/Features/Settings/SettingsView.swift`
- Modify: `ios/Cuppa/App/CuppaApp.swift`
- Modify: `docs/05-IOS-SPEC-AND-CLOUD-BUILD.md`
- Test: `ios/CuppaTests/SettingsTests.swift` (create if absent)

**Interfaces:**
- Consumes: `CuppaPalette` from Task 9.
- Produces: no `cuppa.theme.v1` read and no `.preferredColorScheme`; a stored theme value is ignored.

- [ ] **Step 1: Write the failing test**

Write `cuppa.theme.v1 = "Light"` into a test `UserDefaults` suite, build the root view, and assert the key's presence changes no resolved colour and that the app applies no colour-scheme override. Run and confirm it fails.

- [ ] **Step 2: Remove the picker and the override**

Delete the Appearance `Picker` and its `@AppStorage("cuppa.theme.v1")` binding from `SettingsView.swift`. Delete the theme `@AppStorage` property and the `.preferredColorScheme(…)` line from `CuppaApp.swift`. Do not delete the stored key, so an existing install simply ignores it.

- [ ] **Step 3: Update doc 05**

In `docs/05-IOS-SPEC-AND-CLOUD-BUILD.md`, remove `cuppa.theme.v1` from the `UserDefaults` keys list and note that a stored theme value is ignored.

- [ ] **Step 4: Run the iOS tests**

Run: `xcodebuild test -scheme Cuppa -destination 'platform=iOS Simulator,…'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add ios/Cuppa/Features/Settings/SettingsView.swift ios/Cuppa/App/CuppaApp.swift ios/CuppaTests docs/05-IOS-SPEC-AND-CLOUD-BUILD.md
git commit -m "feat(ios): drop the theme setting, tolerate a stored theme"
```

---

### Task 11: iOS floating pill tab bar

**Files:**
- Modify: `ios/Cuppa/App/CuppaApp.swift`
- Test: `ios/CuppaTests/CuppaThemeTests.swift`

**Interfaces:**
- Consumes: `CuppaGlass`, `CuppaShapes.navBar`, `CuppaPalette.selected` from Task 9.
- Produces: a custom pill tab bar replacing `TabView`, with "Return to brew" still above it.

- [ ] **Step 1: Write the failing test**

Assert the tab bar's bottom edge is within 24pt of the safe area's bottom, that its corner radius is a full capsule, and that exactly one tab is selected. Run and confirm it fails.

- [ ] **Step 2: Replace `TabView`**

Build a `ZStack` with the selected tab's `NavigationStack` content and a bottom-pinned pill bar carrying the same three destinations and labels (`Explore`/book, `My recipes`/books.vertical, `Settings`/gearshape). Each item is at least 48pt tall and the active one uses `CuppaPalette.selected` with the accent glow. Keep `Return to brew` in a `safeAreaInset` above the bar.

- [ ] **Step 3: Keep the brew sheet and notifications working**

Verify the `.sheet(isPresented: $brew.presented)` brew sheet, the `CuppaOpenBrew` notification handler and the scene-phase reconcile still fire exactly as before.

- [ ] **Step 4: Run the iOS tests**

Run: `xcodebuild test -scheme Cuppa -destination 'platform=iOS Simulator,…'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add ios/Cuppa/App/CuppaApp.swift ios/CuppaTests
git commit -m "feat(ios): floating pill tab bar"
```

---

### Task 12: Cross-platform verification and handoff

**Files:**
- Modify: `web/tests/e2e/audit.spec.ts`
- Modify: `docs/06-UNSLOP-QA-CHECKLIST.md`
- Modify: `docs/01-DESIGN-SYSTEM.md` (only to record final tuned values)
- Modify: `MEMORY.md`

**Interfaces:**
- Consumes: every earlier task.
- Produces: the evidence record and the updated queue.

- [ ] **Step 1: Collapse the audit to one theme**

In `web/tests/e2e/audit.spec.ts`, change `THEMES` to a single `'navy'` value and update `openAt` to stop writing a theme. Keep every contrast bucket and every width. Add an assertion that under `prefers-reduced-transparency: reduce` the first `.glass-card` background alpha is 1.

- [ ] **Step 1b: Make the audit able to measure over the gradient canvas** (added by the controller)

`resolveBackground` currently marks any pair over a non-flat `background-image` as `unverified` and pushes it into the `composited` bucket. Doc 01's canvas is a `linear-gradient`, so today **every text pair is unmeasurable** and the audit fails by refusing to measure — which is how the `mutedInk` AA failure reached a commit unnoticed. This step is what makes the plan's "the audit must fail if any pair drops below 4.5:1" requirement enforceable at all.

Teach `resolveBackground` to handle a vertical gradient backdrop: when it meets a `linear-gradient` it cannot flatten, parse its stops and composite the pair against **both the lightest and the darkest** stop, then keep the **worse** (lower) ratio. A multi-stop gradient is fine; an image `url(...)` still stays unverified. Extend the `flatWash` sibling logic rather than replacing it — the hover/press overlay compositing must keep working.

Then assert the measurement is real, not vacuous: add a test that a deliberately low-contrast pair on the gradient canvas is reported with its actual ratio and fails the gate, and a test that `mutedInk` `#B6C4DE` on a `raised` glass face over the canvas top clears 4.5:1. If the audit cannot be made to measure over the gradient, say so explicitly in the report rather than leaving the buckets unverified — an audit that cannot measure is not a passing audit.

- [ ] **Step 2: Run every gate**

Run, in order: the web audit; `.\gradlew.bat :app:lintDebug :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest --console=plain`; `xcodebuild test -scheme Cuppa …`.
Expected: web audit PASS; lint 0 errors; unit tests green except the unrelated `HardcodedCopyTest` if that lane is still uncommitted; instrumented PASS on the Redmi and on the API 24 emulator.

- [ ] **Step 3: Compare against the sample on the real phone**

Install the debug build on `2fab58ef`, open the home and recipe screens, and compare side by side with `sample.jpeg`: canvas gradient, glow pools, card translucency and rim, title/body/label colours, the chip selected state, the pill nav bar, and the **typeface** (sans-only titles, wordmark and figures). Adjust `glassLine` and `selected` inside the ranges the Global Constraints table allows, and record the final values in doc 01.

Do not retune `mutedInk` back toward the sample's `#7D8FB5`: it was ruled to `#B6C4DE` on contrast grounds and that ruling holds. If the phone shows the label grey reading visibly paler than the sample, note it in the report as an accepted accessibility trade-off rather than reverting it.

- [ ] **Step 4: Update doc 06 and MEMORY**

Add the single-theme audit coverage to `docs/06-UNSLOP-QA-CHECKLIST.md`. In `MEMORY.md`, record that the app now has one navy glass appearance on all three platforms, that light mode and the theme setting were removed by owner decision, and that leftover theme keys are tolerated rather than deleted.

- [ ] **Step 5: Commit**

```bash
git add web/tests/e2e/audit.spec.ts docs/06-UNSLOP-QA-CHECKLIST.md docs/01-DESIGN-SYSTEM.md MEMORY.md
git commit -m "test: single-theme audit; docs: record navy glass parity"
```

