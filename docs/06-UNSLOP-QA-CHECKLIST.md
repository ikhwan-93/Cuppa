# 06 — Post-build `/unslop` and product QA

**When:** After the implementation of **each platform** and again before the first public build. Nothing is audited by screenshot until it exists. This is an adaptation of **unslop** by Damir Sokolovsky ([@heydamir](https://x.com/heydamir)), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); adapted for Cuppa's material system, timer and parity checks. Invoke `/unslop` on the actual screens; if unavailable, follow the passes below. Preserve product behavior and the brew-ledger direction from doc 01. An audit finding needs reproduction plus measured evidence; do not replace one decoration with another. Do not invent usage claims or aesthetically alter weights, stage times or source labels.

## 0 · Capture and triage

- [ ] Run a production-like build. Capture real screenshots annotated with platform, version/build, device/window size, color mode, accessibility size and scenario. Web: 320, 390, 768, 1024, 1440 CSS px, 200% zoom, current Chromium/Safari/Firefox. Android: API 24 + 36 in compact/landscape/tablet; real device for sound, vibrator and lock-screen. iOS: iOS 17 simulator/device if available and a current OS, small/large phone and iPad Split View; real device for notification delivery. At minimum compare one compact and one expanded screen side by side across all installed targets.
- [ ] Same fixtures: unfiltered Explore; Iced & Pour-Over filtered (three seed cards before customs); empty favorites; Japanese Iced V60 at 21.7 g; Iced Spanish Latte at 19.5 g; one live pour cue, action cue, paused and finished states; new, invalid and edit drafts; Settings/import preview; invalid storage/recovery. Cover light, dark and System switching, OS text sizes, reduced motion, screen reader and keyboard/external keyboard. Never collect private real user recipes in screenshots.
- [ ] Audit one layer at a time. Record `screen / state / platform / file or component / measured defect / expected token or behavior / severity / owner`. Classify heavy (direction is diluted across many screens), light (polish existing direction), or clean (no speculative redesign). Write the five `/unslop` direction lines using doc 01 as source, show findings and agree on scope before visual edits unless authorized. Re-render no more than three times per audit pass unless a regression requires it.

## 1 · Spacing

- [ ] Inspect computed gaps/paddings: 4-unit grid; no unmatched 13s or spacer drift; 2 only for optical/hairline exceptions. Touch ≥48×48 in all layouts, separators and focus outlines not occluded by hit-target expansion. Test compact 16/medium 24/expanded 32 page edges against doc 01; no clipping below 390 wide.
- [ ] Same card padding within a breakpoint, sections more separated than internal rows, metadata aligns to label/number columns. Group filter captions with controls, reserve keyboard/safe-area space and ensure last stage or Save is reachable without overlap. Espresso and pour-over cards match horizontal alignment despite different metadata.

## 2 · Color, contrast and material

- [ ] Sample rendered flat background/foreground pairs using WCAG sRGB relative luminance: convert each normalized channel with threshold `.04045` (`c/12.92` else `((c+.055)/1.055)^2.4`), `L=.2126R+.7152G+.0722B`; ratio `(Lighter+.05)/(Darker+.05)`. Measure on both themes after compositing hover/selected/pressed overlays. ≥4.5:1 for functional text, ≥3:1 for interactive outlines/focus/meaningful nontext; decorative hairline excluded from state communication. Baseline accent-on-raised expected ≈7.45 Light / 7.53 Dark; button text ≈6.58 / 8.42. Inspect worst textured spot, forced-colors and high-contrast settings, not just CSS tokens. Errors and selections have visible words/icons in addition to color.
- [ ] Canvas linen → paper E1 → one E2 focal area → E3 modal. Check shadows cast downward; no colored glow/hue-wash/blur or default native tonal tint. Texture nearly disappears at reading distance; off for heightened contrast. No low-contrast numeric overlay on imagery; only the featured scene gets rich material.

## 3 · Icons

- [ ] One line family, 18-unit geometry / 1.5 stroke in 24 box, same gaps and text tint; no arbitrary glyphs or emoji. If icon-only (favorite, move row, close) accessible name includes action and context, state is announced, hit region stays 48. All non-semantic ticks, textures and decorative brewer art hidden from accessibility. Do not use brewer's rule as a custom timer progress widget.

## 4 · Copy

- [ ] Sentence case and calm instructions: “Pause”, “Check drawdown”, “Stop at target weight”. No greeting, hype words or unnecessary punctuation in short labels. Clear missing/blocked, retry and recovery routes. Catalog shows the correct source/provenance badges without inventing acclaim. Never equate volume of espresso with its mass or show “Total water” as output yield. Iced espresso has hot shot extraction; separate milk/ice/tonic inputs and “Hot water” versus “Ice” on iced pour-over.

## 5 · Type and digits

- [ ] Inspect actual loaded families and font weights. Editorial serif only for titles, geometric sans text, Plex mono for measurements/timers; semantics survive missing font fallback. For clocks compare `00:08` to `00:11` and `09:59` to `10:00`, capture each in same viewport; left/right baseline/box position and tabular digit widths must not shift. Ratio `1:10`/`1:15.5` and `120`/`128.3` align at right column without jump; no fractional padding invented to make columns line up. In web devtools check `font-variant-numeric`; inspect Compose feature settings and SwiftUI numeric typography on device. Verify units wrap with numbers, max clock placeholder `30:00` fits, VoiceOver/TalkBack announces meaningful time/ratio only on user focus and state changes. Large font increases legibility: no clipped descenders, no fixed line clamps on title/data/error.

## 6 · Layout

- [ ] 1/2/3 columns across documented breakpoints, featured split and live 7:5 where space permits, stack in correct reading order otherwise. No center-everything marketing template or blank half screens. Keep persistent Brew return accessible without pushing nav off canvas. Card link and favorite are separate hit areas. Modal has real focus trap/restore (Web), safe dismissal (native), and is fully keyboard operable. Android Back and iOS cancel/swipe follow platform specifications. No forced scroll/focus on new cue; sticky bars don't cover page action or content.

## 7 · Details and state

- [ ] Redline nested radii: e.g. panel 20 inset 8 → 12, featured 16 inset 8 → 8, floor 4 for concentric corners, actual independent controls 8. Compare normal, hovered, pressed, selected, disabled, focused, error, open and loading, in both modes. Keyboard focus outline 2+2 units (and uncut); border doesn't shift geometry. No double card wrapping; active row detectable without relying on brass hue. Form moves and delete/favorite actions confirm or behave per docs even with keyboard, IME and assistive tech.

## 8 · Visuals

- [ ] Keep one moment per screen: featured brewer spread or live brew plate. No filler visuals, coffee-shop stock photos in timer, or identical rich plates competing in a grid. Verify licensing of visual/font assets, responsive feature crop and source-relative texture mapping. Template test: replacing “Cuppa” with another app name should leave brewer-specific layout/copy/signature obviously out of place.

## 9 · Micro-interactions

- [ ] Spot-check measured transitions 100/140/200 ms and common curve; hover changes surface, optional press shrinks to .98, modal 4-unit fade/rise, no layout dimension animation, bounce, card scale or ambient loop. Reduced Motion removes movement and numeric roll without hiding active state. Check frame timing on a lower-end phone, especially timer tick, paste validation and modal entry. Sounds aren't attached to hover or focus, play once on intended crossings, respect preferences. Screen-reader stage announcement exactly once where possible; no per-second chatter and no visual-only cue requirement.

## Domain/operational release gates (required even if visually clean)

- [ ] **Catalog/parity:** Exactly 18 entries in current seed (five hot pour-over, three iced, six hot espresso, four iced); identifiers unique and all entries validate. All source links resolve or are flagged for editorial action; adapted/house quantities are not claimed as original. Stock cannot be edited/deleted. Deep links and missing recipe/unsupported backup route correctly. IE/legacy browsers outside supported Web list may browse seed with progressive degradation, not corrupt data.
- [ ] **Scaling:** Load all doc 00 goldens across languages, independently test 0.1 tie, boundary doses, non-finite/out-of-range fields, invalid partial/comma drafts, rounded collapsed targets, optional fields and restore base. Last cumulative equals hot water, sum increments equal hot water, and display includes ice only in total input. Stale preview cannot Start; no rescaling after session snapshot.
- [ ] **Timing:** At 44,999/45,000 ms for a 45 s cue; idempotent same-tick; delayed tick crossing several cues (only latest); Pause held minutes; early finish and automatic finish; Reset/new session while active; navigate away/back; edit/delete original during brew; wall clock jumps; process exit and invalid snapshots. No repeated cues on restore. Web blocked audio + tab takeover; Android notification granted, denied and revoked + service transition; iOS foreground delegation vs background notification, Focus/denied/lock and paused request cancellation. Reconcile even when system cues are not delivered; no promise of background alarm precision. Check completion leaves assembly guidance and optional return-to-original.
- [ ] **Data loss prevention:** Add/edit/duplicate/delete, favorite persists after relaunch, dirty navigation, clock consistency and revisions, unsupported version, duplicate JSON keys (including escaped equivalents), malformed UTF-8, >2 MiB, forbidden fields, missing stages, cross-device equal-time conflict, unknown favorite, import twice, quota and denied files. Test round-trips Web → Android → iOS → Web (app data same, export timestamp allowed to differ) and rollback on validation, cancellation or write failures. Do not wipe unreadable storage on boot. Personal content goes over the network only to the user's own account, and only after they sign in.
- [ ] **Link previews:** the deployed page carries `og:image` and `twitter:image` pointing at a 1200x630 card that loads, and the card uses the shipped logo and fonts. Re-run `npm run og:card` after brand or copy changes; the unit test guards the dimensions and the tag values.

- [ ] **Production:** Fresh Vercel preview (no variables) and static recipe route smoke test, confirming Settings reports accounts as unavailable; the web build now needs a network at run time for accounts and sync, so separately check a preview with both `NEXT_PUBLIC_*` values set. Android debug build/unit/lint/real-device checks; iOS XcodeGen without hand-edits and unsigned device package verification; signed export with approved credentials and separate App Store Connect upload/processing checks if needed. Validate source bundles contain seed/fonts, meter-free English strings and privacy disclosures; don't release if a critical accessibility, cooking-quantity, timer state, data-loss or signing defect remains.

**Record:** One report per platform: baseline screenshots, measured failures + exact token/contract fixes, reproducible dimensions and inputs, updated screenshots, tests run, known OS limitations, and pass/fail by gate. No badge saying “audit complete” when screenshots, assistive tech or device-only checks were skipped; log them as remaining.
