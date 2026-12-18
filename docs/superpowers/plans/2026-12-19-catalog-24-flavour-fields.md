# Catalog: 24 Entries, Flavour Fields, Four New Recipes — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Raise the curated catalog's release ceiling from 20 to 24, add four optional espresso "flavour" fields to the recipe model on every platform, and publish four new sourced recipes (iced V60, hot Spanish latte, mocha, iced caramel macchiato).

**Architecture:** `shared/recipes.json` stays the single source of truth. Each optional espresso quantity already follows one pattern per platform — a validated optional key, a scaled tenths value, an editor field, and a detail row. The four new fields copy that pattern exactly. The release ceiling is a constant on each platform plus a shared fixture that the cross-platform tests read.

**Tech Stack:** Swift 6 / SwiftUI (iOS 17), Kotlin + kotlinx.serialization (Android), TypeScript (web, Vitest), JSON Schema-ish docs in `docs/02-DATA-SCHEMA.md`.

**Spec:** `docs/02-DATA-SCHEMA.md` (this plan amends it; Task 1 updates the doc).

## Global Constraints

- Schema keys are closed: any key not listed is rejected with `invalid_field`. Every new field must be registered as *optional* on all three platforms in the same change, or every platform rejects the catalog.
- Espresso optional quantities are `1–200` g for gram fields and `1–600` mL for millilitre fields; values must be mathematically integral tenths when scaled.
- New fields are espresso-only: a pour-over carrying one is rejected.
- Catalog rules: ids `^[a-z0-9]+(?:-[a-z0-9]+)*$`, 3–64 chars; title 1–80; summary 1–180; `provenance.note` 1–600; 1–6 sources with `https` url, title 1–130, publisher 1–100. Release asserts **16–24** curated entries after this plan.
- Never change existing recipes' weights, times or source labels.
- The arithmetic audit (`web/scripts/audit-recipes.mjs`) checks every figure a provenance note claims against the recipe's own data. Notes must state only numbers the recipe actually carries, and a pour whose increment needs more than 8 g/s raises a warning — the test pins exactly one existing warning, so new recipes must add none.
- iOS: XcodeGen (`ios/project.yml`); no pbxproj edits. Every Swift test method runs in CI; `EXPECTED_TESTS` in `.github/workflows/ios-build.yml` must equal the number of `func test` methods in `ios/CuppaTests`.
- Do not commit `.env.local`, `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`, `android/.kotlin/`.

## Review Focus

1. **A user typing a new field on a pour-over recipe in the editor** — the field must not be offered, and if a pour-over carries one (hand-edited backup) it must be rejected, not silently dropped.
2. **Scaling a 1-decimal field with an odd dose** (e.g. cocoa 5 g at a 0.7× dose) — must round to a legal tenth and never to zero silently; `tooSmall` must flag it.
3. **A backup from an older app version** carrying a recipe without the new fields — must import unchanged; absence is legal everywhere.
4. **Tonic-style temperature coupling is NOT wanted for the new fields** — syrup and caramel must be allowed hot *and* iced (a hot caramel macchiato exists). Only the temperature-coupled fields keep their rules.
5. **The audit reading a note that mentions "1 to 2 tablespoons"** — a unit it cannot check must not be read as a gram figure and compared against the data. Notes must give grams.

---

### Task 1: Raise the release ceiling to 24

**Files:**
- Modify: `shared/fixtures/validation.json:3-4`
- Modify: `web/src/core/validate.ts:41`
- Modify: `android/app/src/main/java/com/cuppa/coffee/core/model/Limits.kt:13`
- Modify: `android/app/src/test/java/com/cuppa/coffee/core/validation/ValidateDocumentsTest.kt:103`
- Modify: `docs/02-DATA-SCHEMA.md:195`
- Modify: `MEMORY.md:21`, `docs/06-UNSLOP-QA-CHECKLIST.md:51`

iOS has no ceiling constant of its own: `Validation.catalog` accepts 1–1000 and the release check runs only on web and Android.

- [ ] **Step 1: Retarget the existing range test** in `web/tests/unit/validate.test.ts:45` — rename it to `'release mode enforces the 16–24 curated range'`. Its body is unchanged: the seed must pass in release mode and a one-recipe catalog must fail with `limit_exceeded`.
- [ ] **Step 3: Change the three ceiling definitions** to `24`: `RELEASE_MAX_ENTRIES` in `validate.ts`, `RELEASE_MAX_ENTRIES` in `Limits.kt`, and `"releaseEntryRange": [16, 24]` in `validation.json`.
- [ ] **Step 4: Update the Android assertion** in `ValidateDocumentsTest.kt:103` to `assertEquals(listOf(16, 24), validation.releaseEntryRange)`.
- [ ] **Step 5: Update prose** — `docs/02-DATA-SCHEMA.md:195` to "16–24 curated entries".
- [ ] **Step 6: Run web tests** — `npx vitest run` — all pass.
- [ ] **Step 7: Commit** — `git commit -am "feat(catalog): raise the release ceiling to 24 entries"`

### Task 2: Add the four flavour fields to the model and validators

Fields (all optional, espresso-only, scaled with the dose):

| Key | Unit | Range |
|---|---|---|
| `cocoaGrams` | g | 1–200 |
| `sugarGrams` | g | 1–200 |
| `syrupMl` | mL | 1–600 |
| `caramelMl` | mL | 1–600 |

**Files:**
- Modify: `web/src/core/model.ts:58`, `web/src/core/validate.ts:503-579`
- Modify: `ios/Cuppa/Core/WireModels.swift:33`, `ios/Cuppa/Core/Validation.swift:30,36`
- Modify: `android/.../core/model/WireModels.kt:62-64`, `android/.../core/model/Domain.kt:58,150,194`, `android/.../core/validation/Validate.kt:66-69,529-560`
- Modify: `docs/02-DATA-SCHEMA.md:40,117,173,208`

- [ ] **Step 1: Write the failing web tests** in `web/tests/unit/validate.test.ts`:

Add this helper beside `codes()` at the top of the file, then the two tests:

```ts
function catalogWith(recipe: Record<string, unknown>): unknown {
  return { schemaVersion: 1, recipes: [recipe] };
}
function seedRecipe(id: string): Record<string, unknown> {
  const found = (seedRaw as { recipes: Record<string, unknown>[] }).recipes.find((r) => r.id === id);
  if (!found) throw new Error(`missing seed recipe ${id}`);
  return structuredClone(found);
}

  test('espresso accepts the four flavour fields', () => {
    const latte = seedRecipe('latte');
    latte.method = { ...(latte.method as object), cocoaGrams: 5, sugarGrams: 8, syrupMl: 10, caramelMl: 10 };
    expect(validateCatalog(catalogWith(latte)).ok).toBe(true);
  });

  test('flavour fields are rejected on a pour-over, and out of range on espresso', () => {
    const pour = seedRecipe('hoffmann-ultimate-v60');
    pour.method = { ...(pour.method as object), cocoaGrams: 5 };
    const onPour = validateCatalog(catalogWith(pour));
    expect(onPour.ok).toBe(false);
    if (!onPour.ok) expect(onPour.issues.map((i) => i.path)).toContain('/recipes/0/method/cocoaGrams');

    const latte = seedRecipe('latte');
    latte.method = { ...(latte.method as object), syrupMl: 601 };
    expect(validateCatalog(catalogWith(latte)).ok).toBe(false);
  });
```

- [ ] **Step 2: Run** — expect both to fail with an `invalid_field` on the new keys.
- [ ] **Step 3: Web model + validator** — add the four optional keys to `EspressoMethod` in `model.ts`; in `validate.ts` add them to the `optional` array and validate each with `checkQuantity(…, 1, 200)` for the gram keys and `1, 600` for the mL keys, mirroring the `condensedMilkGrams` block verbatim. No temperature coupling.
- [ ] **Step 4: iOS model + validator** — add `cocoaGrams, sugarGrams, syrupMl, caramelMl: Double?` to `Method` (Codable synthesises them; absent keys decode as nil). In `Validation.swift:30` add `("cocoaGrams", …, 200.0), ("sugarGrams", …, 200.0), ("syrupMl", …, 600.0), ("caramelMl", …, 600.0)` to the loop, and at line 36 add `&& method.cocoaGrams == nil && method.sugarGrams == nil && method.syrupMl == nil && method.caramelMl == nil` to the pour-over rejection.
- [ ] **Step 5: Android model + validator** — add the four `Double? = null` to `MethodWire`; copy them through `Domain.kt` at the three sites `condensedMilkGrams` already appears; add the keys to the allowed-key set in `Validate.kt:66-69` and parse each like `condensedMilkGrams` at `529-532`, with the espresso-only rejection updated wherever `condensedMilkGrams` is checked for pour-overs.
- [ ] **Step 6: Update the schema doc** — add the four keys to the TypeScript, Kotlin and Swift blocks and the bounds table row at line 208.
- [ ] **Step 7: Run web tests** — all pass. Android and iOS cannot be run locally; their correctness is covered by Task 6's pinning tests and CI.
- [ ] **Step 8: Commit** — `git commit -am "feat(model): add cocoa, sugar, syrup and caramel to espresso methods"`

### Task 3: Scale, edit and display the new fields

**Files:**
- Modify: `web/src/core/scale.ts:57-59,175-187`, `web/src/components/recipe/AtAGlance.tsx:139-152`, `web/src/components/editor/MethodFields.tsx:172-215`, `web/src/components/editor/draft.ts:199-200,375-381`
- Modify: `ios/Cuppa/Features/Recipe/RecipeDetail.swift:169-171`, `ios/Cuppa/Features/Library/MethodEditor.swift:13`, `ios/Cuppa/Features/Library/LibraryView.swift:96`, `ios/Cuppa/Core/RecipeCopy.swift`, `ios/Cuppa/Resources/RecipeCopy.xcstrings`
- Modify: `android/.../core/scaling/Scale.kt:234-246`, `android/.../ui/editor/EditorDraft.kt:33,65`

- [ ] **Step 1: Write the failing web test** in `web/tests/unit/scale.test.ts`:

```ts
  test('scales the flavour fields with the dose', () => {
    // A doubled dose doubles every flavour quantity. The latte's base dose is 18 g.
    const latte = { ...recipeById('latte'), method: { ...recipeById('latte').method, cocoaGrams: 5, sugarGrams: 8, syrupMl: 10, caramelMl: 10 } };
    const scaled = scaleRecipe(latte as Recipe, 360);
    expect(scaled.cocoaTenths).toBe(100);
    expect(scaled.sugarTenths).toBe(160);
    expect(scaled.syrupTenths).toBe(200);
    expect(scaled.caramelTenths).toBe(200);
  });
```

- [ ] **Step 2: Run** — fails: the tenths properties do not exist.
- [ ] **Step 3: Web scaling + glance** — add `cocoaTenths`, `sugarTenths`, `syrupTenths`, `caramelTenths` to `ScaledRecipe`; extend the `[key, value]` list in `scale.ts:175` and the assignment `if` chain at `186`; add four rows to `AtAGlance.tsx` labelled `Cocoa` (g), `Sugar` (g), `Vanilla syrup` (mL), `Caramel` (mL) after the condensed-milk row.
- [ ] **Step 4: Web editor** — add the four fields to `draft.ts` (`cocoa`, `sugar`, `syrup`, `caramel` text keys, read back with `readQuantity`) and four numeric `Field`s in `MethodFields.tsx` beside the condensed-milk field.
- [ ] **Step 5: iOS** — add four `GlanceRow`s to `RecipeDetail.glanceRows` after line 169 using new `RecipeCopy` keys `cocoa`, `sugar`, `syrup`, `caramel` (strings "Cocoa", "Sugar", "Vanilla syrup", "Caramel"); add those keys to `RecipeCopy.xcstrings` with a `cuppa` table entry each, and to `RecipeCopy.swift`. Add the four keys to the espresso key list in `MethodEditor.swift:13` and `nil` defaults in `LibraryView.swift:96`.
- [ ] **Step 6: Android** — add the four to the `optionalQuantities` list in `Scale.kt` with new `ScaledRecipe` tenths fields; add the keys to `methodKeys` in `EditorDraft.kt:33` and to its `optional` set at line 65.
- [ ] **Step 7: Run web tests** — all pass.
- [ ] **Step 8: Commit** — `git commit -am "feat: scale, edit and show the flavour fields on every platform"`

### Task 4: Publish the four new recipes

Provenance kinds: Kurasu and Online Coffee Guide give weighed baselines → `published-baseline`. Chroma states its quantities are "home starting points" → also `published-baseline`, with the note saying Cuppa picked the single values from the ranges.

**Files:**
- Modify: `shared/recipes.json`

- [ ] **Step 1: Append the four entries** in the house style (compact objects, one stage per line), inserting the pour-over after `philocoffea-iced-v60` and the espresso drinks after `iced-spanish-latte`:

```json
{"id": "kurasu-iced-v60", "title": "Kurasu Kyoto Iced V60", "summary": "A Japanese-style iced pour-over brewed onto ice for a bright, chilled cup.", "category": "pour-over", "temperature": "iced", "doseGrams": 16,
 "method": {"brewer": "v60", "hotWaterGrams": 150, "iceGrams": 70, "waterTempCelsius": 91, "grind": "medium-fine", "durationSeconds": 130, "stages": [
   {"atSeconds": 0, "kind": "pour", "label": "First pour", "instruction": "Pour onto the bed; finish within about ten seconds.", "cumulativeWaterGrams": 40},
   {"atSeconds": 40, "kind": "pour", "label": "Second pour", "instruction": "Pour evenly, keeping each pour to roughly ten seconds.", "cumulativeWaterGrams": 100},
   {"atSeconds": 70, "kind": "pour", "label": "Third pour", "instruction": "Make this pour gentle; it adjusts the final concentration.", "cumulativeWaterGrams": 150}
 ]},
 "preparation": ["Put the ice in the server before you brew.", "Rinse the filter, discard the water, add the grounds and tare the scale."],
 "assembly": ["Let the brewer drain fully; the drawdown finishes near 2:10.", "Stir until the ice has melted, then serve over fresh ice."],
 "provenance": {"kind": "published-baseline", "note": "Kurasu publishes 16 g of coffee, 150 g of water at 91 °C and 70 g of ice, poured as 40 g, then 60 g at 0:40 and 50 g at 1:10, finishing near 2:10.", "sources": [{"title": "Japanese brew guide on iced pour-over coffee", "publisher": "Kurasu Kyoto", "url": "https://kurasu.kyoto/blogs/recipe/japanese-brew-guide-on-iced-pour-over-coffee"}]}}
```

The espresso entries (espresso base is the shared 18 g → 36 g in 28 s unless the source differs):

| id | title | temp | method extras |
|---|---|---|---|
| `spanish-latte` | Spanish Latte | hot | `milkMl: 120`, `milkTempCelsius: 60`, `condensedMilkGrams: 15` |
| `mocha` | Mocha | hot | `milkMl: 180`, `milkTempCelsius: 65`, `cocoaGrams: 5`, `sugarGrams: 8`, `dilutionWaterMl: 15` |
| `iced-caramel-macchiato` | Iced Caramel Macchiato | iced | `milkMl: 180`, `iceGrams: 140`, `syrupMl: 10`, `caramelMl: 10` |

- Kurasu's finish is "approx. 2:10", so `durationSeconds` is 130 and the last stage at 70 s.
- Chroma gives no espresso weight; the note must say the espresso base is Cuppa's default double, and the recipe carries no temperature the source didn't state (use 93 °C, the catalog's standing default, and say so).
- Each espresso note states only its own figures in grams/mL; "1 to 2 tablespoons" must not appear.

- [ ] **Step 2: Validate locally** — run the project's audit and the Python schema check used earlier in this branch:

Run: `node -e "import('./web/scripts/audit-recipes.mjs').then(m=>{const r=m.auditCatalog(JSON.parse(require('fs').readFileSync('shared/recipes.json','utf8')));console.log(r.errors,r.warnings)})"`
Expected: `errors` is empty and `warnings` is exactly the one pre-existing `stumptown-kalita` flow-rate warning.

- [ ] **Step 3: Run web tests** — `npx vitest run` — expect failures only on the pinned entry count (next task).
- [ ] **Step 4: Commit** — `git commit -am "feat(catalog): add Kurasu iced V60, Spanish latte, mocha and iced caramel macchiato"`

### Task 5: Re-pin the entry count at 24 everywhere

**Files:**
- Modify: `shared/fixtures/validation.json:3`, `ios/CuppaTests/CatalogTests.swift:8`, `android/.../ui/explorer/ExplorerStateTest.kt:56`, `web/tests/unit/validate.test.ts:39`, `MEMORY.md:21`, `docs/06-UNSLOP-QA-CHECKLIST.md:51`

- [ ] **Step 1: Change every pin to 24.** Category counts on the checklist line: seven hot pour-over, four iced pour-over, nine hot espresso, four iced espresso = 24.
- [ ] **Step 2: Run web tests** — `npx vitest run` — all pass, including Task 1's release-gate test against a real 24-entry catalog.
- [ ] **Step 3: Commit** — `git commit -am "test: pin the catalog at 24 entries"`

### Task 6: Pin the new behaviour in iOS and Android tests

**Files:**
- Modify: `ios/CuppaTests/CatalogTests.swift`
- Modify: `android/app/src/test/java/com/cuppa/coffee/core/validation/ValidateDocumentsTest.kt`

- [ ] **Step 1: Write the failing iOS test** in `CatalogTests.swift`:

```swift
    func testFlavourFieldsDecodeAndValidate() throws {
        let recipes = try Catalog.bundled()
        var pourOverWithCocoa = try XCTUnwrap(recipes.first { $0.id == "hoffmann-ultimate-v60" })
        pourOverWithCocoa.method.cocoaGrams = 5
        let mocha = try XCTUnwrap(recipes.first { $0.id == "mocha" })
        XCTAssertEqual(mocha.method.cocoaGrams, 5)
        XCTAssertEqual(mocha.method.syrupMl, nil)
        let macchiato = try XCTUnwrap(recipes.first { $0.id == "iced-caramel-macchiato" })
        XCTAssertEqual(macchiato.method.syrupMl, 10)
        XCTAssertEqual(macchiato.method.caramelMl, 10)
        var tooMuch = mocha
        tooMuch.method.cocoaGrams = 201
        XCTAssertThrowsError(try Validation.customFields(tooMuch), "A flavour field above its range is rejected")
        XCTAssertThrowsError(try Validation.customFields(pourOverWithCocoa), "A flavour field on a pour-over is rejected")
    }
```

- [ ] **Step 2: Count tests and set `EXPECTED_TESTS`** in `.github/workflows/ios-build.yml` to the new number of `func test` methods in `ios/CuppaTests`, with a comment line saying why it changed.
- [ ] **Step 3: Write the failing Android test** in `ValidateDocumentsTest.kt` asserting the mocha's `cocoaGrams == 5.0` and that a pour-over with `cocoaGrams` fails validation.
- [ ] **Step 4: Commit** — `git commit -am "test: pin flavour fields on iOS and Android"`

### Task 7: Push and verify in CI

- [ ] **Step 1: Push** `main` and confirm the iOS workflow run passes with the updated `EXPECTED_TESTS`.
- [ ] **Step 2: Update the QA checklist** `docs/06-UNSLOP-QA-CHECKLIST.md:51` to the final category split and 24 entries.
- [ ] **Step 3: Notify** the phone with the four new recipe names and the CI result.

---
**Execution record (2026-12-19):** Tasks 1�6 complete in the working tree, uncommitted by user instruction. Task 7 (push, CI) pending the user's go-ahead. Two pins beyond the plan were also updated: `RELEASE_MAX_ENTRIES` in `PrimitivesTest.kt` and the upper-end release test in `ValidateDocumentsTest.kt` (25 fails / 24 passes).
