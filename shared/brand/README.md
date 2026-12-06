# Brand assets

## `icon.jpg` — Cuppa logo

The brand logo for the Cuppa app and website, supplied by the project owner on 2026-12-06.

| Property | Value |
|---|---|
| Format | JPEG (no transparency) |
| Dimensions | 2048 × 2048 px |
| Resolution | 300 dpi |
| Size | 2,894,001 bytes (≈2.76 MiB) |

The file was moved here from the repository root; there is no copy left at the root.

## Status

**Stored only.** Nothing references this file: no route, metadata, manifest, stylesheet or build step. The web app currently ships no favicon and its header wordmark is plain text.

## Intended use (not done yet)

- **Web:** Next.js file conventions in `web/src/app/` — `icon.*`, `apple-icon.*`, `opengraph-image.*`.
- **Android:** adaptive icon foreground/background source.
- **iOS:** `AppIcon` asset catalog source.

## Open items before it ships

1. **Derivatives are required.** The master is far too large to serve as a favicon or social preview. Downsized copies (for example 32/48 px favicon, 180 px apple-touch, 1200 × 630 social card) must be generated and committed alongside it.
2. **Provenance and licensing are not recorded.** `docs/06-UNSLOP-QA-CHECKLIST.md` §8 requires licensing to be verified for visual assets; the fonts in `web/src/assets/fonts/` carry their licence texts, this asset does not yet.
3. **No transparency.** Any use on a light surface, or inside a rounded or masked shape, needs an explicit decision about the background.
4. **Design fit is undecided.** `docs/01-DESIGN-SYSTEM.md` keeps rich material to one moment per screen, so whether the logo appears in the header at all is a design call, not a mechanical one.

## Rules

- Treat `icon.jpg` as the master: do not rename, re-encode or overwrite it.
- Add derived sizes as separate files in this folder rather than replacing the master.
