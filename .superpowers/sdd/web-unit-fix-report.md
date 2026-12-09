# Web navy glass unit — fix report

Worktree: `C:\Users\Ikhwan\.local\share\opencode\worktree\6b85ee\navy-glass`
Files changed: `web/src/app/globals.css`, `web/tests/unit/tokens.test.ts`,
`docs/01-DESIGN-SYSTEM.md`, `docs/superpowers/plans/2026-12-09-navy-glass-parity.md`.

---

## Finding 1 — selected chip keeps a translucent fill in all three opaque fallbacks

**Root cause.** `.glass-chip[aria-pressed='true']` has specificity 0,2,0 and sets
`background-color: var(--color-selected)`. Every fallback selector is a bare class
(0,1,0), so the fallback's `background-color: var(--color-surfaceOpaque)` loses.
The selected chip was therefore the one glass face that kept
`rgb(90 140 255 / 0.38)` while losing only its blur — violating doc 01's Opaque
fallback bullet.

**Fix.** Added `--color-selectedOpaque: #2A4282` to `@theme` (globals.css line 39)
and added a `.glass-chip[aria-pressed='true']` rule with
`background-color: var(--color-selectedOpaque)` to all three fallback blocks, each
at the same 0,2,0 specificity as the pressed rule and placed after it:

| Block | Rule at |
|---|---|
| `@supports not ((backdrop-filter: blur(1px)) or (-webkit-backdrop-filter: blur(1px)))` | globals.css lines 711–714 |
| `@media (prefers-reduced-transparency: reduce)` | globals.css lines 740–743 |
| `@media (prefers-contrast: more)` | globals.css lines 862–865 |

`@media (forced-colors: active)` was deliberately left alone: there system colors
take over and doc 01 forbids fighting them with the palette's own opaque values.

### The chosen value: `selectedOpaque` = `#2A4282`

Computed by **the same method and the same `#0C1536` backdrop** the other three
stand-ins use (plan's token table, "Opaque-fallback backdrop" row — the backdrop
the `#1C2E5A` card-face measurement was taken over). The plan is normative that
all `*Opaque` values are recomputed together over this backdrop, never
individually, so reusing it keeps the set mutually consistent.

`selected` is `rgb(90 140 255 / 0.38)` over `#0C1536` = (12, 21, 54):

| Channel | Backdrop | Fill | Composite | Hex |
|---|---|---|---|---|
| R | 12 | 90 | 12 + 0.38 × (90 − 12) = 41.64 → 42 | `2A` |
| G | 21 | 140 | 21 + 0.38 × (140 − 21) = 66.22 → 66 | `42` |
| B | 54 | 255 | 54 + 0.38 × (255 − 54) = 130.38 → 130 | `82` |

**`#2A4282`.**

Method sanity check against the existing set (same backdrop, same arithmetic):

- `surface` 0.20 over `#0C1536` → `#1C2D5E`, matching the recorded
  `surfaceOpaque` `#1C2E5A` exactly in R and B and one unit off in G — the
  controller already recorded this agreement, which confirms the method and the
  backdrop rather than contradicting them.
- `raised` 0.32 → `#253B76` = the recorded `raisedOpaque`. Exact.
- `overlay` 0.72 → `#0F193A` = the recorded `overlayOpaque`. Exact.

So `#2A4282` sits in a family of values all derived the same way.

**Why not reuse `raisedOpaque` `#253B76`?** It would be one fewer token, but
`selected` at α 0.38 is a stronger fill than `raised` at α 0.32 — using
`raisedOpaque` would make a selected chip *darker* than its own translucent
composite and would erase the distinction between "this is a raised face" and
"this is the selected control". The doc's rule is "the nearest opaque value of
its own composite over the canvas", and `#2A4282` is that value.

**It still reads as selected** — two independent signals, neither of them the
fill alone:

- Measured contrast, `selectedOpaque` `#2A4282` vs `surfaceOpaque` `#1C2E5A`
  (the unselected chip's fallback fill): **1.39:1**. That is a visible step in
  luminance — the selected chip is clearly the lighter of the two — but 1.39:1
  is nowhere near a 3:1 state-separation threshold, so **the fill is not what
  carries the state**. What carries it is the `accentInk` inset ring and the
  check indicator (Finding 2), which are present in fallback mode too: the
  fallback blocks only override `background-color` and the blur, so the pressed
  rule's `box-shadow` ring and the `::after` check survive unchanged. This is
  the correct division of labour and is exactly why Finding 2 matters.
- Text stays legible: `ink` `#FFFFFF` on `#2A4282` is **9.55:1** (AA and AAA);
  `secondaryInk` `#DFECFC` on it is 7.97:1; `accentInk` `#5CBAFF` on it is
  **4.51:1**, so the accent ring and check clear 4.5:1 against the selected
  chip's own fill in fallback mode.

### For Task 5 (Android) and Task 9 (iOS)

`selectedOpaque` is now a **named doc 01 token**, so both native tasks can copy it
rather than re-derive it:

```
selectedOpaque = #2A4282
```

Doc 01 row added after `overlayOpaque`, and the Opaque fallback bullet now reads
"…`overlayOpaque` for an `overlay` face, `selectedOpaque` for a `selected`
control fill." Android and iOS never take this fallback (they have no
`backdrop-filter` to lose and always render the translucent face), so this value
is web-only — the same status as the other three `*Opaque` tokens. The plan's
Normative tokens table was updated to agree.

---

## Finding 2 — selection signalled by colour alone, and the comment claimed otherwise

**Doc 01 line 47 is explicit:** "selected uses `selected` + `accentInk` outline
and check, not color alone." Doc 01 wins over Task 2's brief. This mattered
beyond web: Task 5 and Task 9 copy the class contract, so the gap would have
propagated to two more platforms.

**Existing pattern followed.** `Segmented.tsx` is the app's one existing selected
state, and it does exactly this: `.segmented-face[data-selected=true]` sets
`background-color: var(--color-selected)` + `border-color: var(--color-accentInk)`,
and the component renders `<Icon name="check" className={selected ? 'visible' : 'invisible'} />`
inside the face. Its doc comment says "Selection is shown with the `selected`
fill, an accent outline and a check icon, never by color alone." `.glass-chip`
now matches that language.

**Fix — outline (globals.css lines 644–650).** The pressed rule adds:

```css
box-shadow: inset 0 0 0 2px var(--color-accentInk), var(--glass-spec-top), var(--glass-shadow);
```

An **inset ring**, not `border-color`, deliberately. `.glass-chip` is a glass
face carrying a 1-unit `glassLine` rim (`border: 1px solid var(--glass-line)`)
and the `glassSpecTop` specular in `box-shadow`. Switching `border-color` would
replace the rim rather than add to it. An inset `box-shadow` is painted inside
the padding box, so the rim stays 1 unit of `glassLine`, the ring sits just
inside it, and the specular stays on top of both because it is listed after the
inset in the same shadow stack. The `glass-shadow` is re-listed last so the
downward E1 shadow is not dropped.

**Fix — check indicator (globals.css lines 652–668).** A real indicator, not
decoration:

```css
.glass-chip[aria-pressed='true']::after { content: ''; … mask-image: url("data:image/svg+xml,…") }
```

- The path is the app's **existing** check glyph, copied verbatim from
  `Icon.tsx` line 31 (`check: ['M20 6 9 17l-5-5']`) — the same Lucide stroke
  geometry, same 24-unit box, same 1.5 stroke, round caps/joins. No new glyph
  was invented.
- It is drawn as a CSS mask on a `background-color: var(--color-accentInk)` box
  rather than an inline `<svg>`, because `.glass-chip` is a **CSS-only class
  contract** — no component consumes it yet (`grep glass-chip` finds only
  globals.css), so there is no markup to add an `<Icon>` to, and Tasks 5 and 9
  copy the contract, not a React component. A mask also needs no font and cannot
  accidentally inherit the label's ink.
- 18 × 18 units, matching doc 01's "18-unit line icon … in a 24-unit box".
- `.glass-chip` is now `display: inline-flex; align-items: center; gap: 8px`
  so the check and the label sit on one line with doc 01's 8-unit icon-to-label
  gap, and the check reserves its space only when pressed (it is `::after` on the
  pressed selector, so an unselected chip is unchanged).
- Accessibility: the check is `aria-hidden` by construction (a pseudo-element is
  not in the accessibility tree) and the state is carried to AT by
  `aria-pressed`, which is what the selector already keys on. Decorative to AT,
  a real visual indicator to sighted users — the same arrangement as
  `Segmented`'s `<Icon … aria-hidden="true">`.

**Comment corrected.** The old comment ("Selection is a fill change plus the
label staying in ink, never colour alone") claimed a non-colour signal the rule
did not have. Replaced with a comment that describes what the rule now actually
does: fill + inset `accentInk` ring + check indicator, why the ring is inset
rather than a border, which glyph the check reuses, and the AT reasoning.

---

## Finding 3 — `--overlay-wash` renamed to `--color-modalWash`

The value was exactly right (`rgb(3 6 18 / 0.64)` = doc 01's `modalWash`), but a
native task reading doc 01 and grepping web for `modalWash` would not find it.
The name now matches doc 01's token name across platforms.

- Declaration: globals.css line 65 — `--color-modalWash: rgb(3 6 18 / 0.64);`
- Reference: globals.css line 797 — `.dialog-wash::backdrop { background-color: var(--color-modalWash); }`

That was the only reference in the repo (`grep overlay-wash` across the whole
worktree now returns only historical `.superpowers/sdd/*` report prose, which is
a record of past state and is not code). The `--color-` prefix also puts it in
Tailwind's color namespace, consistent with every other doc 01 color token in
`@theme`. The value is unchanged.

---

## Finding 4 — stale waiver comment in the CSS header

globals.css lines 6–8 previously read:

```
waived: Floor #11 (ambient glow pools as the glass substrate) — doc 01 now
names them as the canvas, and doc 01 'no material blur' (this pass amends
doc 01 Tactile surfaces; blur is web only).
```

Doc 01 now permits blur on web explicitly ("Web adds `backdrop-filter: blur(24px)
saturate(180%)`; Android and iOS deliberately do not blur"), and Task 1 made that
amendment — so the waiver no longer exists. The blur clause was removed; the
Floor #11 waiver, which is still accurate, was kept. The header now reads:

```
waived: Floor #11 (ambient glow pools as the glass substrate) — doc 01 now
names them as the canvas.
answered: @supports-no-backdrop, prefers-reduced-transparency and
forced-colours all fall back to an opaque surface, per face. */
```

---

## Finding 5 — brittle serif assertion scoped to `font-family` values

`web/tests/unit/tokens.test.ts` had `expect(css).not.toMatch(/(^|[^-])serif/)`
against the whole file. It passed only because `sans-serif` is hyphen-prefixed
and no comment happened to use the word; a future comment containing "no serif
anywhere" would have failed the unit suite with a confusing message about type
when the cause was prose.

Replaced with an assertion scoped to `font-family` declaration values:

```ts
const familyValues = [...css.matchAll(/font-family:\s*([^;]+);/g)].map((match) => match[1] ?? '');
for (const value of familyValues) {
  expect(value).not.toMatch(/(^|[^-])serif/);
}
```

It now tests what it means to test. The neighbouring `no rule asks for a family
other than the sans` test already collects `font-family` declarations the same
way, so this follows the file's existing idiom. The other assertions in the block
(`--font-display`, `--font-mono`, `Georgia`, `ui-monospace`) were left as-is.

**Also added:** `selectedOpaque: '#2A4282'` to the `NAVY_HEX` table, so the new
token is pinned by the same drift test as the other three `*Opaque` values.

---

## Verification

`npx vitest run` in `web/`:

```
 Test Files  25 passed (25)
      Tests  426 passed (426)
   Duration  1.23s
```

`npm run typecheck` in `web/` (`tsc --noEmit`): clean, no output.

Grep confirmations in `web/src/app/globals.css`:

- `.glass-chip[aria-pressed='true']` with `var(--color-selectedOpaque)` in all
  three fallback blocks: lines **712**, **741**, **863** — one each in
  `@supports not (backdrop-filter…)`, `prefers-reduced-transparency: reduce`,
  `prefers-contrast: more`.
- No `--overlay-wash` survives anywhere in `web/src`: confirmed by grep across
  the worktree; the only remaining hits are historical `.superpowers/sdd/*`
  report prose.
- Header comment no longer claims a blur waiver: confirmed, lines 6–9.

Doc 01 / plan agreement: `selectedOpaque` `#2A4282` is recorded identically in
`docs/01-DESIGN-SYSTEM.md` (token table + Opaque fallback bullet) and in
`docs/superpowers/plans/2026-12-09-navy-glass-parity.md` (Normative tokens
table, next to the `#0C1536` backdrop row).

## Not done / notes

- Nothing was blocked. Android, iOS, `layout.tsx`, the font files, the OG card
  script, the audit's gradient-blindness and the `THEMES` loop were all left
  untouched as instructed.
- No token value that was already correct was changed. `selected`, `surfaceOpaque`,
  `raisedOpaque`, `overlayOpaque` and `modalWash` all keep their values;
  `selectedOpaque` is new, and `--overlay-wash` → `--color-modalWash` is a rename
  only.
- `.glass-chip` still has no component consumer in `web/src` — it is a CSS-only
  class contract this unit defined for the native tasks to mirror. The check
  indicator is therefore a pseudo-element rather than an `<Icon>` in markup; if a
  component is later built, a real `<Icon name="check">` inside it would be
  equivalent and could replace the `::after` without changing the visual
  contract.
