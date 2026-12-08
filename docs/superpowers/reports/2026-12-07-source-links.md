# Catalog source links — resolution check

**Date:** 2026-12-07
**Catalog:** `shared/recipes.json` (18 recipes, 20 source links)
**Method:** `web/scripts/check-source-links.mjs` --browser — one `GET` per link, redirects followed, 20 s timeout, desktop Chrome `User-Agent`. Blocked links were re-checked in headless Chromium.

| Result | Count |
|---|---|
| ok | 10 |
| blocked | 10 |

## Links

| Recipe id | Publisher | Title | URL | Result | Evidence |
|---|---|---|---|---|---|
| `hoffmann-ultimate-v60` | James Hoffmann | The Ultimate V60 Technique | https://www.youtube.com/watch?v=AI4ynXzkSQo | ok | direct |
| `hoffmann-ultimate-v60` | Hario USA | James Hoffmann — Ultimate V60 Technique | https://www.hario-usa.com/blogs/recipes-and-more-from-friends/james-hoffmann-uitimate-v60-technique | ok | direct |
| `kasuya-4-6` | Philocoffea | How to Make Coffee Using the 4:6 Brewing Method | https://en.philocoffea.com/blogs/blog/coffee-brewing-method | ok | direct |
| `hedrick-1-2-1` | Lance Hedrick | ULTIMATE POUROVER RECIPE (any method) | https://www.youtube.com/watch?v=BG5Tc8MR2_4 | ok | direct |
| `stumptown-kalita` | Stumptown Coffee Roasters | Brew Guide: Kalita Wave | https://www.stumptowncoffee.com/pages/brew-guide-kalita-wave | ok | direct |
| `stumptown-chemex` | Stumptown Coffee Roasters | Brew Guide: Chemex | https://www.stumptowncoffee.com/pages/brew-guide-chemex | ok | direct |
| `philocoffea-iced-v60` | Philocoffea | Iced vs. Cold Brew Coffee: What Is the Difference? | https://en.philocoffea.com/blogs/blog/iced-vs-cold-brew-coffee | ok | direct |
| `flash-kalita` | Espresso Parts | Kalita Wave Flash Brewed Iced Coffee Tutorial | https://www.espressoparts.com/blogs/news/kalita-wave-iced-coffee-tutorial | ok | direct |
| `flash-chemex` | CoffeeGeek | Japanese Iced Coffee How To | https://coffeegeek.com/guides/howtos/japanese-iced-coffee-how-to/ | ok | direct |
| `double-espresso` | Barista Hustle | Espresso Recipes: Time | https://www.baristahustle.com/espresso-recipes-time/ | blocked | HTTP 520 (cloudflare) |
| `double-espresso` | Barista Hustle | Understanding Espresso Dose Yield | https://www.baristahustle.com/espresso-recipes-understanding-yield/ | blocked | HTTP 520 (cloudflare) |
| `double-ristretto` | A Couple Cooks | Ristretto | https://www.acouplecooks.com/ristretto/ | blocked | HTTP 403 (cloudflare) |
| `cortado` | A Couple Cooks | Cortado Coffee | https://www.acouplecooks.com/cortado/ | blocked | HTTP 403 (cloudflare) |
| `flat-white` | A Couple Cooks | Flat White: What It Is & How to Make It | https://www.acouplecooks.com/flat-white/ | blocked | HTTP 403 (cloudflare) |
| `cappuccino` | A Couple Cooks | Cappuccino vs Latte: What’s the Difference? | https://www.acouplecooks.com/cappuccino-vs-latte/ | blocked | HTTP 403 (cloudflare) |
| `latte` | A Couple Cooks | How to Make a Latte at Home | https://www.acouplecooks.com/how-to-make-a-latte/ | blocked | HTTP 403 (cloudflare) |
| `iced-latte` | A Couple Cooks | Easy Iced Latte | https://www.acouplecooks.com/iced-latte/ | blocked | HTTP 403 (cloudflare) |
| `iced-spanish-latte` | Little Sugar Snaps | Spanish Latte (condensed milk coffee) | https://www.littlesugarsnaps.com/spanish-latte/ | ok | direct |
| `espresso-tonic` | A Couple Cooks | Espresso Tonic | https://www.acouplecooks.com/espresso-tonic/ | blocked | HTTP 403 (cloudflare) |
| `iced-americano` | A Couple Cooks | Iced Americano | https://www.acouplecooks.com/iced-americano/ | blocked | HTTP 403 (cloudflare) |

## Needs editorial action

- `double-espresso` — https://www.baristahustle.com/espresso-recipes-time/ — HTTP 520 (cloudflare) — headless Chromium got 520 (“baristahustle.com | 520: Web server is returning an unknown error”)
- `double-espresso` — https://www.baristahustle.com/espresso-recipes-understanding-yield/ — HTTP 520 (cloudflare) — headless Chromium got 520 (“baristahustle.com | 520: Web server is returning an unknown error”)

## Blocked by bot protection (not proof of a dead link)

- `double-espresso` — https://www.baristahustle.com/espresso-recipes-time/ — HTTP 520 (cloudflare) — browser re-check: 520 (“baristahustle.com | 520: Web server is returning an unknown error”)
- `double-espresso` — https://www.baristahustle.com/espresso-recipes-understanding-yield/ — HTTP 520 (cloudflare) — browser re-check: 520 (“baristahustle.com | 520: Web server is returning an unknown error”)
- `double-ristretto` — https://www.acouplecooks.com/ristretto/ — HTTP 403 (cloudflare) — browser re-check: 200 (“Ristretto – A Couple Cooks”)
- `cortado` — https://www.acouplecooks.com/cortado/ — HTTP 403 (cloudflare) — browser re-check: 200 (“Cortado Coffee – A Couple Cooks”)
- `flat-white` — https://www.acouplecooks.com/flat-white/ — HTTP 403 (cloudflare) — browser re-check: 200 (“Flat White: What It Is & How to Make It – A Couple Cooks”)
- `cappuccino` — https://www.acouplecooks.com/cappuccino-vs-latte/ — HTTP 403 (cloudflare) — browser re-check: 200 (“Cappuccino vs Latte: What's the Difference? – A Couple Cooks”)
- `latte` — https://www.acouplecooks.com/how-to-make-a-latte/ — HTTP 403 (cloudflare) — browser re-check: 200 (“How to Make a Latte at Home (Cafe Latte) – A Couple Cooks”)
- `iced-latte` — https://www.acouplecooks.com/iced-latte/ — HTTP 403 (cloudflare) — browser re-check: 200 (“Easy Iced Latte – A Couple Cooks”)
- `espresso-tonic` — https://www.acouplecooks.com/espresso-tonic/ — HTTP 403 (cloudflare) — browser re-check: 200 (“Espresso Tonic – A Couple Cooks”)
- `iced-americano` — https://www.acouplecooks.com/iced-americano/ — HTTP 403 (cloudflare) — browser re-check: 200 (“Iced Americano – A Couple Cooks”)

## Reading this

- `ok` — the URL returned 2xx directly.
- `redirect` — the URL returned 2xx after at least one redirect; the final URL is in the evidence column.
- `blocked` — the server refused an automated client (401/403/429 or a Cloudflare interstitial). A human browser may still reach it; confirm by hand before changing the catalog.
- `error` — an unexpected status that is neither success nor a clear removal; retry before judging.
- `dead` — 404/410, DNS failure, TLS failure or timeout.

Doc 06 accepts links that **resolve or are flagged for editorial action**. Nothing in `shared/recipes.json` was modified by this check.
