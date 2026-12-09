# 01 — Design system: The brew ledger

**Design direction:** Editorial / Atmospheric. `/hallmark` was invoked but was not available; this is the authored fallback, not a transcript of skill output. This document is the design authority for every platform. Values are CSS px / Android dp (text sp) / iOS pt at the baseline scale unless noted.

- **Product:** A specialty coffee recipe book and bench-side guide for home brewers who weigh what they pour.
- **Character:** Warm, exact, unhurried.
- **World:** A printed roastery ledger on oat linen under soft upper-left daylight; deep roast and warm paper after dark.
- **Moments:** Explorer opens with one featured recipe spread; in an active brew, the current target and elapsed time own the screen. No competing hero inside detail, editor or settings.
- **Signature:** The brewer's rule: a 1-unit horizontal brass rule with three short engraved ticks at its right end (height 4/6/4, gap 4), below the recipe title or beside the live target section heading, never both on the same screen. Decorative and hidden from assistive technology. It represents a scale's graduations, not progress.

## Color

Use hex and `rgb()` as the normative sRGB channel values; there is one palette and no alternate scheme. No framework-generated colors, dynamic wallpaper colors, or opacity on text. Material blur is required on all three platforms, with no saturation boost, per Tactile surfaces. Do not use `accentFill` as generic ink.

> **Amendment, 2026-12-09 - navy glass, all platforms.** By explicit product request the whole app adopts one navy glass appearance, measured from the reference screenshot: a deep navy gradient canvas with two glow pools, translucent blue glass faces with a bright rim and a top specular, and no paper texture. The reference sets **two families**: a high-contrast serif for the wordmark, page title, recipe title, section heading and card title, and a sans for body, labels, figures and navigation. This was corrected after a first pass read the reference as sans-only and deleted the serif; the reference's serif is unmistakable at 3x on the wordmark and the recipe title. Figures are sans, not mono. The brewer art stays. The app has one appearance and does not follow the system light/dark setting. Text never becomes translucent; it sits on a glass face or on `overlay`, which stays opaque enough for AA.

| Token | Value | Usage |
|---|---|---|
| `canvas` | `#0B1538` | Bottom band of the app backdrop |
| `canvasTop` | `#123167` | Top band; the canvas is a vertical gradient from `canvasTop` to `canvas` |
| `ambientPoolA` | `rgb(36 150 225 / 0.85)` at 98% 21%, 100% × 77% | Glow pool under the canvas, upper right. The reference's upper half is a horizontal ramp from `#102759` at the left edge to a `#2391D3` peak at 98% / 20% |
| `ambientPoolB` | `rgb(36 150 225 / 0.28)` at 100% 37.5%, 140% × 45% | Horizontal lobe under the canvas, mid right; it carries the ramp's long tail. A third tight core, `rgb(48 188 245 / 0.45)` at 130% 19%, 48% × 34%, forms the peak. The reference's lower half is almost untouched canvas, so no pool reaches it |
| `surface` | `rgb(90 140 255 / 0.20)` | Glass card face. Measured over the canvas as `#1D3771`, ΔE76 2.24 from the reference's `#1F3871` |
| `raised` | `rgb(125 145 250 / 0.13)` | Strong glass: current stage, featured face. Measured as `#1C3063`, ΔE76 1.41 from the reference's `#1D3163`. It is darker than `surface` because the reference's featured face is |
| `navPill` | `rgb(31 46 89 / 0.92)` | The floating nav pill's controlled fill (see the floating-face rule). Measured `#1E2D5C` at ΔE76 3.32 from the reference's `#1F2E59`, varying only 3.74 across four scroll positions; `secondaryInk` on it 11.07:1 |
| `overlay` | `rgb(16 26 60 / 0.72)` | Modal face; must stay opaque enough for AA |
| `recessed` | `rgb(255 255 255 / 0.08)` | Inset, neutral control fill, disabled face, skeleton, neutral hover |
| `glassLine` | `rgb(150 200 255 / 0.40)` | 1-unit glass rim (verify 0.30–0.50 against the sample) |
| `glassSpecTop` | `inset 0 1px 0 rgb(255 255 255 / 0.22)` | 1-unit top specular on a glass face |
| `surfaceOpaque` | `#1C2E5A` | Web-only opaque stand-in for a `surface` face (see Opaque fallback) |
| `raisedOpaque` | `#1C2C50` | Web-only opaque stand-in for a `raised` face. Composite of `raised` `rgb(125 145 250 / 0.13)` over the `#0C1536` opaque-fallback backdrop: R 12 + 0.13 × (125 − 12) = 26.7 → 27; G 21 + 0.13 × (145 − 21) = 37.1 → 37; B 54 + 0.13 × (250 − 54) = 79.5 → 80, i.e. `#1B2550`. It is set to the measured composite `#1C2C50` instead, so a fallback face matches the blurred face it replaces |
| `overlayOpaque` | `#0F193A` | Web-only opaque stand-in for an `overlay` face |
| `selectedOpaque` | `#2A4282` | Web-only opaque stand-in for a `selected` control fill. Composite of `selected` `rgb(90 140 255 / 0.38)` over the `#0C1536` opaque-fallback backdrop: R 12 + 0.38 × (90 − 12) = 41.6 → 42 `2A`; G 21 + 0.38 × (140 − 21) = 66.2 → 66 `42`; B 54 + 0.38 × (255 − 54) = 130.4 → 130 `82`. `ink` on it is 9.55:1 and `accentInk` 4.51:1, so the selected control's accent outline and check stay legible; it is lighter than `surfaceOpaque` (1.39:1 against it) so a selected chip still reads as selected next to unselected chips in fallback mode. |
| `ink` | `#FFFFFF` | Titles, digits, body |
| `secondaryInk` | `#DFECFC` | Metadata and instructions |
| `mutedInk` | `#B6C4DE` | Helpers, never disabled by color alone. Lightened from the sample's measured `#7D8FB5`, which composites to 2.45:1 on a `raised` glass face, 2.94:1 on a `surface` face and 3.89:1 on the canvas top, clearing 4.5:1 only at the canvas bottom; it is used at 48 small-label sites. `#B6C4DE` is the closest value to the sample's hue that clears 4.5:1 on the worst glass face. |
| `accentInk` | `#5CBAFF` | Links, current target marker, focus outline |
| `accentFill` | `#5CBAFF` | Primary button |
| `onAccent` | `#06122E` | Primary button text; must clear 4.5:1 on `accentFill` |
| `selected` | `rgb(90 140 255 / 0.38)` | Selected control background (label/check stays visible) |
| `controlLine` | `rgb(150 200 255 / 0.55)` | Required input boundary and state separators; must clear 3:1 |
| `hairline` | `rgb(150 200 255 / 0.18)` | Decorative dividers, never sole state indicator |
| `errorInk` | `#FF8A80` | Error text/icon; include corrective copy |
| `successInk` | `#8FD6A0` | Confirmation text/icon |
| `shadowInk` | `#000000` | Shadows only |
| `modalWash` | `rgb(3 6 18 / 0.64)` | Wash behind modals |
| Textures | linen 0, fiber 0 | No paper texture under glass |

- Controls: default accent fill / on-accent; hover/press adds `ink` overlay α .06/.12 for filled primary; AA must hold in pressed state. Neutral hover uses `recessed`; selected uses `selected` + `accentInk` outline and check, not color alone. The accent outline is drawn INSIDE the 1-unit `glassLine` rim at 2 units — an inset ring, never a border or stroke, which would replace the rim — so the rim stays 1 unit of `glassLine` and the 1-unit `glassSpecTop` specular stays on top of the ring; where a platform paints stacked inset layers front to back, list the specular first. The check is the standard line-icon glyph from the icon rule above (18 units in a 24-unit box, 1.5 stroke, 8-unit gap to the label). A chip reserves the check's box whether selected or not, so selecting never changes the chip's width and never reflows the row. Under forced colors the platform strips the ring and the check alone carries the non-colour signal. Destructive uses error text and a confirmation dialog, not permanent red chrome. Disabled subtracts elevation and uses `recessed` plus `mutedInk`; label or companion text explains why.
- Focus: 2 units `accentInk` outside the shape with 2 units canvas-colored gap, no clipping; put keyboard focus on the actionable element, not its container. System accessibility overrides take precedence; Web forced colors uses Canvas/CanvasText/Highlight and removes nonessential backgrounds.
- Screen wash for modals: `modalWash` on all three platforms. Only decorative assets use blend/opacity; controls and text sit on a glass face or on `overlay`. Check AA against rendered composites: ≥4.5:1 for functional text (including large data), ≥3:1 for focus, control edges where needed, meaningful icons and states. Use `ink`, not `accentInk`, for small text on a filled `selected` control if placement fails the target.
- **Measured baselines (web, navy, 390 CSS px, from `web/tests/e2e/audit.spec.ts`).** The audit measures a glass face as its own composite over the canvas (a translucent token is not a surface) and takes the worst ratio across the canvas gradient's two stop extremes. Final values: `accentInk` on the composited `raised` face **5.03:1**; `onAccent` on `accentFill` **8.75:1**; `mutedInk` on the composited `surface` face 5.40:1 and on `recessed` over the canvas top 5.70:1. Two derived rules follow from these numbers. First, `accentInk` is a link and focus colour, not small functional text: on a `surface` face it lands at 4.49:1 and at 3.76:1 on `raised`, so an accent-coloured label or link must carry `ink` for the glyphs and `accentInk` only for decoration (`decoration-accentInk` underline), which is what every link now does. Second, disabled text is exempt from AA (WCAG 1.4.3) and the audit skips disabled controls; the disabled face still carries `mutedInk` plus explanatory copy, per the disabled rule above.

## Type and numerals

| Role | Family & weight | Compact size/line | Regular size/line | Tracking |
|---|---|---|---|---|
| Wordmark | Playfair Display 600 | 24/28 | 28/32 | -.015 em |
| Display | Playfair Display 500 | 36/44 | 56/64 | -.025 em |
| Recipe title | Playfair Display 500 | 32/40 | 44/52 | -.020 em |
| Section | Playfair Display 500 | 24/32 | 28/36 | -.010 em |
| Card title | Playfair Display 500 | 20/28 | 24/32 | 0 |
| Body | Manrope 400 | 16/24 | 16/24 | 0 |
| Control | Manrope 600 | 14/20 | 14/20 | 0 |
| Meta | Manrope 500 | 12/16 | 12/16 | .015 em |
| Figure | Manrope 500 | 22/32 | 24/32 | 0 |
| Live | Manrope 500 | 48/56 | 64/72 | 0 |
| Numeric inline | Manrope 500 | inherit size/line | inherit size/line | 0 |

Bundle OFL font assets and license files from [Google Fonts](https://fonts.google.com/): **Playfair Display** (400/500/600) for the five display roles (wordmark, display, recipe title, section, card title) and **Manrope** (400/500/600) for every other role. Bundle only upright faces; generate static instances at those weights for native. Web `next/font/local` WOFF2, `display: swap`; fallbacks `Georgia, serif` for display and `system-ui, sans-serif` for the rest. Android `FontFamily(Font(R.font.playfair_display_medium, FontWeight.Medium))` for display and `FontFamily(Font(R.font.manrope_regular, FontWeight.Normal), Font(R.font.manrope_medium, FontWeight.Medium), Font(R.font.manrope_semibold, FontWeight.SemiBold))` for the rest; `fontFeatureSettings = "'tnum' 1, 'lnum' 1"` on numeric styles. SwiftUI load the corresponding static TTFs using `UIAppFonts` (doc 05), use `.custom("PlayfairDisplay-Medium", size: …, relativeTo: .title)` for display and `.custom("Manrope-Regular", size: …, relativeTo: .body)` plus the `Manrope-Medium`, `Manrope-SemiBold` equivalents for the rest; `.monospacedDigit()` on numeric text. Check PostScript names via `UIFont` at runtime in debug; if custom fonts fail, use Georgia for display and the system default sans for the rest on each platform. Web numeric spans/inputs use Manrope and `font-variant-numeric: tabular-nums lining-nums`, not `font-feature-settings` alone. Font fallback must retain equal cell widths. Use geometric sans for unit labels when adjacent to figures; numeric values remain in Manrope, including ratios and temperatures inside prose (prefer structured UI over numeric prose). Right-align numbers in stages and calculator rows; reserve at least `5ch` for `mm:ss`; do not animate digit widths. Respect native accessibility sizes and browser zoom; wrap, stack and scroll before reducing type. No fixed-height text containers at larger sizes.

## Spacing, shape, and layout

- Space scale: `0, 4, 8, 12, 16, 20, 24, 28, 32, 40, 48, 56, 64, 80, 96`; 2 is a permitted hairline/optical adjustment only. Control minimum height and minimum tap area `48 × 48`; adjacent distinct tap targets have ≥4 gap. Standard list row 56 min; 18-unit line icon, 1.5 stroke in a 24-unit box, icon-to-label 8. Use the Lucide stroke geometry, with a small checked-in subset on native; no emoji badges.
- Rectangular radius tokens: `control` 10, `card` 16, `featured` 24, `overlay` 28. Pill radius tokens: `chip` 999 and `navBar` 999 — filter chips and the primary nav bar are pills by product request. For concentric outlines use `max(4, outerRadius - inset)` (e.g. 28 → 20 with 8 inset; 16 → 8 with 8 inset). Padded independent controls use their own 10 radius.
- Compact `<600`: margins 16, top/content gap 24, card padding 16, stack gap 16. Medium `600–959`: margins 24, card padding 20, content gap 24. Expanded `≥960`: margins 32, card padding 24, grid gap 24; max app width 1280, max reading column 720; 64 regular / 40 compact between major sections. Determine width from window/container, not device name. Android/iOS use these same cutoffs by available width excluding safe areas; Web thresholds use CSS px. Type uses compact below 960, regular at 960+.
- Explorer: featured row before the grid; regular leading text / trailing brewer silhouette split 5:7 with a 24 gap; compact stacks copy then visual. Featured image is a monochrome brewer profile with paper contour and hand-set scale ticks, not a photograph of an unrelated coffee scene. Draw a licensed/original SVG/vector, local and decorative; maintain 3:2 aspect and use overflow clip. Card list one column compact, two medium, three expanded. Recipe detail and brew: regular grid 7:5, stack in reading order otherwise. Use ordinal numbers and restrained short labels, sentence case. Avoid truncating recipe titles at large text sizes.

## Tactile surfaces and motion

| Elevation | Shadows (x y blur, alpha of `shadowInk`) | Face / border |
|---|---|---|
| `E0` | none | Canvas gradient, no border |
| `E1` | `0 2 6 .22` | `surface` glass face / 1 `glassLine` rim |
| `E2` | `0 4 12 .28` | `raised` glass face / 1 `glassLine` rim |
| `E3` | `0 8 24 .36` | `overlay` face / 1 `glassLine` rim, modal only |

- **Glass material, identical on all three platforms.** A glass face is a translucent fill (`surface` at E1, `raised` at E2, `overlay` at E3) plus a 1-unit rim at `glassLine` plus a 1-unit top specular at `glassSpecTop`, with a downward shadow from the elevation table. **All three platforms blur the backdrop behind a glass face: `blur(24px)`. None of them boost saturation.** — web via `backdrop-filter: blur(24px)`, Android via `RenderEffect`/`BlurEffect`, iOS via `UIBlurEffect`/material. A modal always uses `overlay`, never `raised`. Do not add `isolation`/`z-index` to a glass element that would create a backdrop root and kill the blur; the ambient layer sits at `z-index: 0` and the app shell at `1`.
- **Do not add a saturation boost to a glass face.** Measured: a `saturate(180%)` boost moved the web header to `#145BC3` (ΔE76 28.04 from the reference) and the `surface` card to `#123C93` (ΔE76 18.85), while the same face without the boost measured `#1E3B75` — ΔE76 **1.50** from the reference, visually indistinguishable. Blur alone contributed ΔE76 0.00 on the header, so blur is colour-neutral and saturate is not. A saturation boost is the single largest source of platform-vs-reference error found in this design; it is banned, not merely discouraged.
- **Parity target is a measured colour per face, not the material recipe.** The recipe above does not by itself guarantee identical rendering, because a blurred face's colour depends on what lies beneath it. These are the reference values every platform must reproduce, measured from the reference screenshot at the corresponding UI element: header/top band `#13417C`; `surface` card face `#1F3871`; `raised`/featured face `#1D3163`; nav pill `#1F2E59`; bare canvas `#0D2E5C`. Verify a native face against these hex values, not against the token arithmetic, and treat a ΔE76 above 2 as a failure.
- **A glass face must not be backdrop-dependent in its own colour.** Measured: the nav pill floats over the bottom canvas edge, over card content and over the cyan `ambientPoolB` region, so a 24px blur mixes those into it and the pill measured ΔE76 23.0 between blurred and unfiltered — its colour, and therefore its contrast, changed with what scrolled beneath it. A floating chrome element must have a controlled fill: give it enough of its own opacity that scrolling content cannot change its measured colour or push its text below AA. Any glass face that floats above scrolling content has this requirement, not only the nav pill.
- **Opaque fallback (web only).** Where the browser lacks `backdrop-filter`, or the reader asks for reduced transparency or increased contrast, a web glass face loses the blur and takes the nearest opaque value of its own composite over the canvas instead of its translucent fill: `surfaceOpaque` for a `surface` face, `raisedOpaque` for a `raised` face, `overlayOpaque` for an `overlay` face, `selectedOpaque` for a `selected` control fill. Under forced colors, system colors take over (see Focus). Android and iOS never take this fallback: they have no user-facing reduced-transparency switch to honour and always render the blurred face, so the three platforms keep one material.
- **Layers.** Bottom to top: canvas gradient with the two glow pools → E1 glass cards → E2 focused contents and the inline editor → E3 modals. An inline editor is E2 with the `raised` face; E3 and its `overlay` face are reserved for modals. Not every group is boxed: use whitespace and hairlines inside cards. Compose shadows with platform approximations (diffuse radius ±2), no tonal overlay. SwiftUI composite shadows in the stated order; web `box-shadow` layers. Use outline overlays drawn inward, except focus, and do not clip shadows with content masks.
- Texture: linen 0, fiber 0 — there is no paper texture under glass. No moving or generated-per-frame noise, no added grain in controls/live figures. Use a faint tone-on-tone directional light on featured illustration only; no hue gradient on chrome.
- Gesture feedback `100 ms`, color/state `140 ms`, modal enter `200 ms` / exit `140 ms`; curve cubic Bézier `(0.2,0,0,1)` (CSS/Compose/SwiftUI). Row hover changes border/face only, overlay enter opacity + 4-unit rise, button press optional `scale(.98)` with no reflow. Reduced Motion: remove positional/scale motion, no animated numeric roll, use instantaneous state changes. Progress updates at elapsed seconds, never pulses; stage switch holds the new text until the next cue. Haptics/audio are separate preferences, not required to follow the brew.
