# 01 — Design system: The brew ledger

**Design direction:** Editorial / Atmospheric. `/hallmark` was invoked but was not available; this is the authored fallback, not a transcript of skill output. This document is the design authority for every platform. Values are CSS px / Android dp (text sp) / iOS pt at the baseline scale unless noted.

- **Product:** A specialty coffee recipe book and bench-side guide for home brewers who weigh what they pour.
- **Character:** Warm, exact, unhurried.
- **World:** A printed roastery ledger on oat linen under soft upper-left daylight; deep roast and warm paper after dark.
- **Moments:** Explorer opens with one featured recipe spread; in an active brew, the current target and elapsed time own the screen. No competing hero inside detail, editor or settings.
- **Signature:** The brewer's rule: a 1-unit horizontal brass rule with three short engraved ticks at its right end (height 4/6/4, gap 4), below the recipe title or beside the live target section heading, never both on the same screen. Decorative and hidden from assistive technology. It represents a scale's graduations, not progress.

## Color

Use hex as the normative sRGB channel values; HSL is the same palette rounded to the nearest degree and tenth of a percent (reference only). No framework-generated colors, dynamic wallpaper colors, or opacity on text. Material blur is permitted only through the Liquid Glass material below. Do not use `accentFill` as generic ink.

> **Amendment, 2026-12-09 — Liquid Glass (web).** By explicit product request the web app moved to Apple's cool Liquid Glass: a near-white cool canvas, iOS blue accent, clear white/navy glass with a bright specular rim, and no paper texture. The serif display face and the brewer art stay. This supersedes the earlier blanket "no material blur" and "opaque faces" rules for web surfaces only. Text never becomes translucent: it sits on a fill of at least `0.30` alpha (measured composited worst case 14.4:1 primary, 4.8:1 muted light; 15.0:1 / 6.1:1 dark). Where the engine lacks `backdrop-filter`, or the reader asks for reduced transparency, increased contrast, or forced colors, the same surfaces fall back to opaque `surface`/`raised`. The warm table below remains the Android/iOS palette; the web override table is under Tactile surfaces.

| Role / token | Light hex | Dark hex | Usage |
|---|---|---|---|
| `canvas` | `#F3EDE2` | `#1D1613` | App backdrop / linen |
| `surface` | `#FAF5EB` | `#2A201B` | Card face / oat paper |
| `raised` | `#FFFBF4` | `#352821` | Current stage, overlay face |
| `recessed` | `#EAE0D1` | `#211915` | Inset, neutral control fill |
| `ink` | `#291C16` | `#FAEEE0` | Titles, digits, body |
| `secondaryInk` | `#55443A` | `#D8C2B1` | Metadata and instructions |
| `mutedInk` | `#68564A` | `#BCA596` | Helpers, never disabled by color alone |
| `accentInk` | `#754922` | `#E3B482` | Links, current target marker, focus outline |
| `accentFill` | `#805026` | `#E3B482` | Primary button |
| `onAccent` | `#FFFBF4` | `#2A201B` | Primary button text |
| `selected` | `#EFDFCA` | `#493426` | Selected control background (label/check stays visible) |
| `controlLine` | `#8E796A` | `#987D6D` | Required input boundary and state separators |
| `hairline` | `#D8CABA` | `#514035` | Decorative dividers, never sole state indicator |
| `errorInk` | `#8A382F` | `#F3A99C` | Error text/icon; include corrective copy |
| `successInk` | `#3E6248` | `#AFCCA9` | Confirmation text/icon |
| `shadowInk` | `#291C16` | `#080504` | Shadows only |

| Token | Light HSL | Dark HSL |
|---|---|---|
| `canvas` | `39 41.5% 92.0%` | `18 20.8% 9.4%` |
| `surface` | `40 60.0% 95.1%` | `20 21.7% 13.5%` |
| `raised` | `38 100.0% 97.8%` | `21 23.3% 16.9%` |
| `recessed` | `36 37.3% 86.9%` | `20 22.2% 10.6%` |
| `ink` | `19 30.2% 12.4%` | `32 72.2% 92.9%` |
| `secondaryInk` | `22 18.9% 28.0%` | `26 33.3% 77.1%` |
| `mutedInk` | `24 16.9% 34.9%` | `24 22.1% 66.3%` |
| `accentInk` | `28 55.0% 29.6%` | `31 63.4% 70.0%` |
| `accentFill` | `28 54.2% 32.5%` | `31 63.4% 70.0%` |
| `onAccent` | `38 100.0% 97.8%` | `20 21.7% 13.5%` |
| `selected` | `34 53.6% 86.5%` | `24 31.5% 21.8%` |
| `controlLine` | `25 14.5% 48.6%` | `22 17.3% 51.2%` |
| `hairline` | `32 27.8% 78.8%` | `24 20.9% 26.3%` |
| `errorInk` | `6 49.2% 36.3%` | `9 78.4% 78.2%` |
| `successInk` | `137 22.5% 31.4%` | `110 25.5% 73.1%` |
| `shadowInk` | `19 30.2% 12.4%` | `15 33.3% 2.4%` |

- Controls: default accent fill / on-accent; hover/press adds ink overlay α .06/.12 in Light and α .08/.14 in Dark for filled primary; AA must hold in pressed state. Neutral hover uses `recessed`; selected uses `selected` + `accentInk` outline and check, not color alone. Destructive uses error text and a confirmation dialog, not permanent red chrome. Disabled subtracts elevation and uses `recessed` plus `mutedInk`; label or companion text explains why.
- Focus: 2 units `accentInk` outside the shape with 2 units surface-colored gap, no clipping; put keyboard focus on the actionable element, not its container. System accessibility overrides take precedence; Web forced colors uses Canvas/CanvasText/Highlight and removes nonessential backgrounds.
- Screen wash for modals: `#120D0A` α .44 Light / .64 Dark for Android/iOS; web uses the cool `overlay-wash` tokens. Only decorative assets use blend/opacity; controls and text sit on a surface of at least .30 alpha (glass) or an opaque paper face. Check AA against rendered composites: ≥4.5:1 for functional text (including large data), ≥3:1 for focus, control edges where needed, meaningful icons and states. Use `ink`, not `accentInk`, for small text on a filled `selected` control if placement fails the target.

## Type and numerals

| Role | Family & weight | Compact size/line | Regular size/line | Tracking |
|---|---|---|---|---|
| Wordmark | Playfair Display 600 | 24/28 | 28/32 | −.015 em |
| Display | Playfair Display 500 | 36/44 | 56/64 | −.025 em |
| Recipe title | Playfair Display 500 | 32/40 | 44/52 | −.020 em |
| Section | Playfair Display 500 | 24/32 | 28/36 | −.010 em |
| Card title | Playfair Display 500 | 20/28 | 24/32 | 0 |
| Body | Manrope 400 | 16/24 | 16/24 | 0 |
| Control | Manrope 600 | 14/20 | 14/20 | 0 |
| Meta | Manrope 500 | 12/16 | 12/16 | .015 em |
| Figure | IBM Plex Mono 500 | 22/32 | 24/32 | 0 |
| Live | IBM Plex Mono 500 | 48/56 | 64/72 | 0 |
| Numeric inline | IBM Plex Mono 500 | inherit size/line | inherit size/line | 0 |

Bundle OFL font assets and license files from [Google Fonts](https://fonts.google.com/): Playfair Display (500/600), Manrope (400/500/600), IBM Plex Mono (500). Bundle only upright faces; generate static instances at those weights for native. Web `next/font/local` WOFF2, `display: swap`; fallbacks Georgia, system-ui, ui-monospace respectively. Android `FontFamily(Font(R.font.playfair_display_medium, FontWeight.Medium), …)` and equivalent families for Manrope and Plex; `fontFeatureSettings = "'tnum' 1, 'lnum' 1"` on numeric styles. SwiftUI load the corresponding static TTFs using `UIAppFonts` (doc 05), use `.custom("PlayfairDisplay-Medium", size: …, relativeTo: .title)` and equivalents `Manrope-Regular`, `Manrope-Medium`, `Manrope-SemiBold`, `IBMPlexMono-Medium`; `.monospacedDigit()` on numeric text. Check PostScript names via `UIFont` at runtime in debug; if custom fonts fail, use system serif/default/monospaced respectively. Web numeric spans/inputs use Plex and `font-variant-numeric: tabular-nums lining-nums`, not `font-feature-settings` alone. Font fallback must retain equal cell widths. Use geometric sans for unit labels when adjacent to figures; numeric values remain in Plex, including ratios and temperatures inside prose (prefer structured UI over numeric prose). Right-align numbers in stages and calculator rows; reserve at least `5ch` for `mm:ss`; do not animate digit widths. Respect native accessibility sizes and browser zoom; wrap, stack and scroll before reducing type. No fixed-height text containers at larger sizes.

## Spacing, shape, and layout

- Space scale: `0, 4, 8, 12, 16, 20, 24, 28, 32, 40, 48, 56, 64, 80, 96`; 2 is a permitted hairline/optical adjustment only. Control minimum height and minimum tap area `48 × 48`; adjacent distinct tap targets have ≥4 gap. Standard list row 56 min; 18-unit line icon, 1.5 stroke in a 24-unit box, icon-to-label 8. Use the Lucide stroke geometry, with a small checked-in subset on native; no emoji badges.
- Rectangular radius tokens: control 8, card 12, featured 16, overlay 20. For concentric outlines use `max(4, outerRadius - inset)` (e.g. 20 → 12 with 8 inset; 16 → 8 with 8 inset). Padded independent controls use their own 8 radius. No pills except round icon targets if visually necessary.
- Compact `<600`: margins 16, top/content gap 24, card padding 16, stack gap 16. Medium `600–959`: margins 24, card padding 20, content gap 24. Expanded `≥960`: margins 32, card padding 24, grid gap 24; max app width 1280, max reading column 720; 64 regular / 40 compact between major sections. Determine width from window/container, not device name. Android/iOS use these same cutoffs by available width excluding safe areas; Web thresholds use CSS px. Type uses compact below 960, regular at 960+.
- Explorer: featured row before the grid; regular leading text / trailing brewer silhouette split 5:7 with a 24 gap; compact stacks copy then visual. Featured image is a monochrome brewer profile with paper contour and hand-set scale ticks, not a photograph of an unrelated coffee scene. Draw a licensed/original SVG/vector, local and decorative; maintain 3:2 aspect and use overflow clip. Card list one column compact, two medium, three expanded. Recipe detail and brew: regular grid 7:5, stack in reading order otherwise. Use ordinal numbers and restrained short labels, sentence case. Avoid truncating recipe titles at large text sizes.

## Tactile surfaces and motion

| Elevation | Light directional shadows (x y blur, alpha of shadowInk) | Dark shadows | Face / border |
|---|---|---|---|
| `E0` | none | none | Canvas, no border |
| `E1` | `0 1 2 .09` + `0 4 10 .10` | `0 2 6 .18` | Surface / 1 hairline |
| `E2` | `0 2 4 .10` + `0 8 20 .13` | `0 4 12 .24` | Raised / 1 hairline |
| `E3` | `0 4 8 .12` + `0 16 36 .18` | `0 8 24 .32` | Raised / 1 hairline, modal only |

- **Android/iOS elevation.** Layers bottom to top: linen canvas → paper E1 cards → E2 focused contents → E3 editor. Not every group is boxed: use whitespace and hairlines inside cards. A paper face has a 1-unit top highlight (`#FFFFFF` α .46 Light / .07 Dark) and opaque fill; shadows fall downward to avoid gray glow. Compose custom draw/elevation with platform shadow approximations (diffuse radius ±2), no tonal overlay. SwiftUI composite shadows in the stated order; web `box-shadow` layers. Use outline overlays drawn inward, except focus, and do not clip shadows with content masks. The web overrides E1–E3 for glass surfaces per the tier below.
- **Web glass tier (amendment).** Three fills of clear cool glass: card `rgb(255 255 255 / .30)` light / `rgb(20 28 40 / .28)` dark, strong `.46` / `.44`, and overlay `.66` / `.60` (+ `28px` blur), with a lighter `overlay-wash` (`.26` light). Blur `24px` with `saturate(180%)`; a 1-unit `glass-line` border (`#FFFFFF` .72 light / .16 dark); inner top specular `#FFFFFF` .95 / .18; shadows use `shadowInk` only. Two cool light pools (iOS blue and cyan) at ≤.26 sit under the canvas as the refractive substrate. Cards 16, featured 24, overlays 28. Do not add `isolation`/`z-index` to a glass element that would create a backdrop root and kill the blur; the ambient layer sits at `z-index: 0` and the app shell at `1`.
- **Web palette override (Android/iOS keep the warm table).**

| Role | Light | Dark |
|---|---|---|
| `canvas` | `#F0F3F8` | `#080B11` |
| `surface` / `raised` | `#FFFFFF` | `#121823` / `#1A2230` |
| `recessed` | `#E8EDF5` | `#0D121A` |
| `ink` | `#0B1220` | `#F2F6FC` |
| `secondaryInk` | `#46536A` | `#B7C3D6` |
| `mutedInk` | `#4E5A73` | `#93A0B5` |
| `accentInk` | `#0B57C2` | `#7CBBFF` |
| `accentFill` / `onAccent` | `#0066CC` / `#FFFFFF` | `#0A84FF` / `#06101F` |
| `selected` | `#DCE9FF` | `#123456` |
| `controlLine` / `hairline` | `#8491A5` / `#D9E0EB` | `#5A6A82` / `#27313F` |
| `errorInk` / `successInk` | `#B3261E` / `#2E6B3E` | `#FF8A80` / `#8FD6A0` |
| `shadowInk` | `#0B1220` | `#000000` |
- Texture asset: static, seamless `64 × 64` 1× tile with a fine linen crossing every 8, broken/dithered pattern allowed only within tile; RGB `shadowInk` mask opacity ≤.035 Light / ≤.022 Dark on `canvas`. One distinct sparse paper fiber tile, opacity ≤.018/.014, on featured plate only. **Web cool palette: both opacities are 0 — no paper texture under glass.** No moving or generated-per-frame noise, no added grain in controls/live figures. Omit texture under forced colors, increased contrast, or if it harms reading or perf. Use a faint tone-on-tone directional light on featured illustration only; no hue gradient on chrome.
- Gesture feedback `100 ms`, color/state `140 ms`, modal enter `200 ms` / exit `140 ms`; curve cubic Bézier `(0.2,0,0,1)` (CSS/Compose/SwiftUI). Row hover changes border/face only, overlay enter opacity + 4-unit rise, button press optional `scale(.98)` with no reflow. Reduced Motion: remove positional/scale motion, no animated numeric roll, use instantaneous state changes. Progress updates at elapsed seconds, never pulses; stage switch holds the new text until the next cue. Haptics/audio are separate preferences, not required to follow the brew.
