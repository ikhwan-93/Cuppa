# Android Phase 2, Plan B — Validation, catalog seed and backup merge

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The app can refuse malformed data with the same issue code and JSON Pointer path the web app produces, validate its own bundled catalog at load, and preview and export a backup that merges identically to the web app.

**Architecture:** Validation runs on a `JsonElement` tree, not on decoded DTOs, because the fixtures demand exact JSON Pointer paths and codes that a DTO decode cannot express — an unknown key, an espresso method carrying `stages`, and a curated record carrying `createdAt` are all structural rejections with specific paths. A token-level strict reader runs first, because `kotlinx.serialization` keeps the last of duplicate keys and accepts nesting of any depth, and because `String(ByteArray, UTF_8)` silently replaces invalid bytes. The validators build the Plan A wire DTOs with normalized text, so their output satisfies `RecipeWire.toDomain()`'s documented precondition. Nothing in this plan touches Android APIs: no `Context`, no assets, no Room, no DataStore. The asset loading and memoization that doc 04 describes stays in plan C; this plan delivers the pure validation it will call.

**Tech Stack:** Kotlin 2.2.21, kotlinx.serialization 1.9.0 (`JsonElement`, `JsonObject`, `JsonPrimitive`, `JsonNull`), JUnit 4.13.2. No new dependencies. `java.net.URI` and `java.text.Normalizer` are JDK classes available on API 24.

**Spec:** `docs/02-DATA-SCHEMA.md` (validation rules, limits, backup format, strict JSON §1, Kotlin DTOs), `docs/04-ANDROID-SPEC.md` (package layout `core/{model,validation,scaling,timer,backup}/`, catalog load, SAF import/export rules), `docs/00-ARCHITECTURE.md`, `shared/fixtures/validation.json` and `shared/fixtures/backup.json` (the parity contract), `shared/recipes.json` (the seed that must validate).

Parity sources to port, not to redesign: `web/src/core/validate.ts`, `web/src/core/strict-json.ts`, `web/src/core/backup.ts`, `web/src/core/library.ts`, `web/src/core/catalog.ts`.

## Global Constraints

- `android/` is the Gradle root. `namespace` and `applicationId` are `com.cuppa.coffee`; `minSdk 24`, `compileSdk 36`, `targetSdk 36`; `versionCode 1`, `versionName "1.0.0"`.
- Gradle Wrapper **8.13**; JDK/toolchain **17**; Java and Kotlin JVM target **17**.
- AGP **8.13.2**; `org.jetbrains.kotlin.android`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization` all **2.2.21**; `com.google.devtools.ksp` **2.3.4**; `androidx.room` **2.8.3**.
- Plugin management repositories: `google()`, `mavenCentral()`, `gradlePluginPortal()`. Dependency resolution uses only `google()` and `mavenCentral()` with `FAIL_ON_PROJECT_REPOS`.
- Exact versions only. No dynamic versions, no `latest`. Check in the wrapper and the lockfile.
- **This plan adds no dependency.** Everything it needs is already declared and locked by plan A. If a step seems to need a library, stop and report it.
- Kotlinx serialization: `encodeDefaults=false`, `explicitNulls=false`, `isLenient=false`, `ignoreUnknownKeys=false`, `coerceInputValues=false`, `allowSpecialFloatingPointValues=false`. Preserve by encoding the validated DTO, never a polymorphic subclass.
- All quantity arithmetic is integer tenths. The scale factor is never rounded and displayed values are never fed back into a calculation.
- No API routes, server actions, env vars, service worker, runtime network or telemetry in the app.
- Every production change is preceded by a test that failed first. A fix without a failing test is not verified.
- **Working directories:** every `.\gradlew.bat` command runs with `android/` as the working directory. Every `git` command runs from the repository root.
- Work continues on branch `android-phase-2`. Commits stay small and frequent. Never stage `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`; it is unrelated untracked work.
- Lint must report no errors. `lintAnalyzeDebug` does not track `local.properties`, so after editing that file force the analysis with `.\gradlew.bat :app:lintAnalyzeDebug --rerun`.

## Review Focus

Five inputs the spec implies but that no fixture vector exercises, most likely to bite first:

1. **A JSON object with a duplicate key.** `JSON.parse` and `kotlinx.serialization` both keep the last value, so an imported backup whose text says one thing and whose parsed value says another would import silently. The strict reader must reject it. Test added in Task 1.
2. **Bytes that are not valid UTF-8.** `String(bytes, Charsets.UTF_8)` replaces bad sequences with U+FFFD, so a corrupt backup would import with mangled titles instead of being refused. Test added in Task 1.
3. **Text at a length limit containing astral characters.** The web validator counts code points; Kotlin's `String.length` counts UTF-16 units, so an 80-character emoji title would be wrongly rejected and a 100-code-point title with astral characters wrongly accepted. Test added in Task 2.
4. **Text in decomposed (NFD) form.** The web validator NFC-normalizes before storing, so a title that round-trips web → Android → web must come back composed and byte-identical. A validator that only trims would fork the user's data. Test added in Task 2.
5. **A merge whose result would exceed `MAX_CUSTOM_RECIPES` or `MAX_FAVORITE_IDS`.** No fixture covers it, and the failure mode is silent data loss: writing a 501st recipe must fail with `limit_exceeded` and change nothing. Test added in Task 5.

## Scope note

This plan delivers `core/validation/` and `core/backup/` only. Deliberately **not** here, because no fixture in `validation.json` or `backup.json` proves them and each has a later consumer:

- `upsertCustom`, `deleteCustom`, `toggleFavorite`, `findCustom`, `sortLibrary` — plan E, with the editor and favourites.
- `newCustomId`, `canonicalTimestamp`, `nextUpdatedAt` — plan E, with the editor's timestamp rules.
- `mergeLibrary` (the revision increment) — plan C, inside the Room transaction.
- Asset loading, off-main-thread parse and memoization of the seed — plan C, which owns `Context`.

## Task 1: Strict JSON reader

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/validation/StrictJson.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/validation/StrictJsonTest.kt`

**Interfaces:**
- Consumes: `Result`, `ok`, `fail`, `issue`, `IssueCode` from plan A's `core/model/Issues.kt`; `CuppaJson` from `core/model/CuppaJson.kt`.
- Produces: `data class StrictJsonOptions(val maxBytes: Int = 2 * 1024 * 1024, val maxDepth: Int = 12)` and `fun parseStrictJson(bytes: ByteArray, options: StrictJsonOptions = StrictJsonOptions()): Result<JsonElement>`.

- [ ] **Step 1: Write the failing test**

`StrictJsonTest.kt` covers:

- `parseStrictJson` of the UTF-8 bytes of `{"a":1}` is `Ok` and the element is a `JsonObject` with key `a`.
- The UTF-8 bytes of `shared/recipes.json` parse to `Ok`.
- Bytes over `maxBytes` fail with exactly one issue: path `""`, code `TOO_LARGE`. Use `StrictJsonOptions(maxBytes = 8)` with a 9-byte input.
- `{"a":1} trailing` fails with path `""`, code `INVALID_JSON`.
- `{` and `` (empty input) fail with `INVALID_JSON`.
- A number immediately followed by a letter (`{"a":1x}`) fails with `INVALID_JSON`.
- A leading zero (`{"a":01}`) fails with `INVALID_JSON`.
- A raw control character inside a string (`{"a":"\u0001"}` written as a literal 0x01 byte) fails with `INVALID_JSON`.
- A lone high surrogate escape (`{"a":"\ud800"}`) fails with `INVALID_JSON`.
- An object nested 13 levels deep fails with `INVALID_JSON`; the same document nested 12 levels is `Ok`. Depth counts the root value as 1.
- Exactly one leading BOM is accepted; two leading BOMs fail with `INVALID_JSON`.
- **Review Focus 1:** `{"a":1,"a":2}` fails with `INVALID_JSON`.
- **Review Focus 2:** the bytes `7B 22 61 22 3A 22 FF 22 7D` (`{"a":"<0xFF>"}`) fail with `INVALID_JSON`, and the same document with a valid `é` in place of `0xFF` is `Ok`.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*StrictJsonTest' --console=plain
```

Expected: FAIL, unresolved reference `parseStrictJson`.

- [ ] **Step 3: Implement `StrictJson.kt`**

Port `web/src/core/strict-json.ts` as a private `Scanner` class over a `String` with an `index` cursor, matching the web scanner's rules exactly: whitespace is space, tab, LF, CR only; `object` and `array` reject `depth > maxDepth`; object keys must be unique within that object; a string rejects any code unit below `0x20`; `\u` escapes reject a lone surrogate and require a low surrogate after a high one; a number rejects a leading zero, requires a digit after `.` and after an exponent sign, and rejects a trailing `[A-Za-z_$]`; after the root value only whitespace may remain.

Decode the bytes first with a strict decoder, not `String(bytes, Charsets.UTF_8)`:

```kotlin
val decoder = Charsets.UTF_8.newDecoder()
    .onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT)
```

Drop exactly one leading `U+FEFF` from the decoded text, then scan, then produce the value with `CuppaJson.parseToJsonElement(text)` inside a `try` that maps any throw to `fail(listOf(issue("", IssueCode.INVALID_JSON)))`. Framing failures and parse failures all use path `""` and code `INVALID_JSON`; only the size check uses `TOO_LARGE`.

Do not reject duplicate keys in `parseToJsonElement` — the scanner has already rejected them, and adding a second mechanism is the kind of divergence that hides a bug.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*StrictJsonTest' --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/validation android/app/src/test
git commit -m "feat(android): add token-level strict JSON reader"
```

## Task 2: Validation primitives and shared limits

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/model/Limits.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/validation/Primitives.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/validation/PrimitivesTest.kt`

**Interfaces:**
- Consumes: `Issue`, `IssueCode` from plan A's `core/model/Issues.kt`.
- Produces:
  - `const val MAX_CATALOG_ENTRIES = 1000`, `MAX_CUSTOM_RECIPES = 500`, `MAX_FAVORITE_IDS = 1500`, `RELEASE_MIN_ENTRIES = 16`, `RELEASE_MAX_ENTRIES = 20`, in package `com.cuppa.coffee.core.model`.
  - `fun normalizeText(value: String): String`, `fun scalarLength(value: String): Int`, `fun isCuratedId(id: String): Boolean`, `fun isCustomId(id: String): Boolean`, `fun isCanonicalTimestamp(value: String): Boolean`, `fun isValidSourceUrl(value: String): Boolean`.
  - `class Collector` with `val issues: List<Issue>`, `fun add(path: String, code: IssueCode)`, and `val ok: Boolean`.

- [ ] **Step 1: Write the failing test**

`PrimitivesTest.kt` covers:

- `normalizeText("  Bench test  ")` is `"Bench test"`; `normalizeText` leaves interior spaces alone.
- `normalizeText` strips a leading and a trailing U+00A0 (no-break space) and a leading U+3000, matching the web validator's `\s`, which Java's `Char.isWhitespace()` does not treat as whitespace.
- **Review Focus 4:** `normalizeText("Cafe\u0301")` (e + combining acute) equals `"Caf\u00E9"` (precomposed), and the result's `scalarLength` is 4.
- `scalarLength("abc")` is 3; `scalarLength("\uD83D\uDE00")` (one emoji, two UTF-16 units) is 1; `scalarLength("a\uD83D\uDE00b")` is 3.
- **Review Focus 3:** a title of 80 emoji has `scalarLength` 80 even though its `length` is 160, so an 80-code-point limit accepts it.
- `isCuratedId("kasuya-4-6")` is true; `isCuratedId("ab")` is false (too short); `isCuratedId` of a 65-character slug is false; `isCuratedId("Kasuya")` is false (uppercase); `isCuratedId("kasuya_46")` is false (underscore); `isCuratedId("custom-foo")` is false even though it matches the slug pattern, because a curated id must not start with `custom-`.
- `isCustomId("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192")` is true; `isCustomId("custom-not-a-uuid")` is false; `isCustomId` of the same UUID with an uppercase hex digit is false; with version nibble `3` instead of `4` is false; with variant nibble `c` instead of `8`/`9`/`a`/`b` is false.
- `isCanonicalTimestamp("2026-01-02T03:04:05.006Z")` is true; `"2026-02-30T00:00:00.000Z"` is false; `"2026-13-01T00:00:00.000Z"` is false; `"2026-01-01T24:00:00.000Z"` is false; `"2026-01-01T00:00:00Z"` is false (no millisecond field); `"2026-01-01 00:00:00.000Z"` is false; `"2024-02-29T00:00:00.000Z"` is true (leap year); `"2023-02-29T00:00:00.000Z"` is false; `"1900-02-29T00:00:00.000Z"` is false (century non-leap); `"2000-02-29T00:00:00.000Z"` is true.
- `isValidSourceUrl("https://example.com/a")` is true; `"http://example.com/a"` is false; `"https://user:pass@example.com/a"` is false; `"https://"` is false; `"not a url"` is false; a 2049-character URL is false.
- `Collector` accumulates issues in call order, `ok` is true while empty and false after one `add`.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*PrimitivesTest' --console=plain
```

Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement `Limits.kt` and `Primitives.kt`**

`scalarLength` is `value.codePointCount(0, value.length)`.

`normalizeText` applies `java.text.Normalizer.normalize(value, Normalizer.Form.NFC)` and then trims the characters JavaScript's `\s` matches: `U+0009`–`U+000D`, `U+0020`, `U+00A0`, `U+1680`, `U+2000`–`U+200A`, `U+2028`, `U+2029`, `U+202F`, `U+205F`, `U+3000`, `U+FEFF`. Do not use `String.trim()`.

`isCuratedId` requires length 3 to 64 inclusive, the pattern `^[a-z0-9]+(?:-[a-z0-9]+)*$`, and not a `custom-` prefix. `isCustomId` uses `^custom-[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$`.

`isCanonicalTimestamp` checks the pattern `^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$` and then the calendar: year 1–9999, month 1–12, day 1–`daysInMonth`, hour ≤ 23, minute ≤ 59, second ≤ 59. Port `daysInMonth` and `isLeapYear` from the web source; do not use `java.time`, which would accept years and offsets the web validator rejects.

`isValidSourceUrl` rejects an empty string and anything over 2048 code points, then parses with `java.net.URI` inside a `try` that returns false on `URISyntaxException`, and requires `scheme == "https"`, a non-null non-empty `host`, and a null `userInfo`. `URI.host` is null for opaque and registry-based URIs, which is the rejection the web `URL` check produces for them.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*PrimitivesTest' --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/model/Limits.kt android/app/src/main/java/com/cuppa/coffee/core/validation android/app/src/test
git commit -m "feat(android): add validation primitives and shared limits"
```

## Task 3: Recipe, method, stage and provenance validators

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/validation/Validate.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/validation/ValidateRecipeTest.kt`

**Interfaces:**
- Consumes: everything from Task 2; `RecipeWire`, `MethodWire`, `StageWire`, `Provenance`, `Source`, `Category`, `Temperature`, `Brewer`, `Grind`, `StageKind`, `ProvenanceKind`, `CustomRecipe`, `CuratedRecipe` from plan A's `core/model/WireModels.kt`; `toTenths`, `hasTenthsQuantum` from `core/model/Tenths.kt`; `Result`, `ok`, `fail` from `core/model/Issues.kt`.
- Produces: `fun validateCustomRecipe(input: JsonElement): Result<CustomRecipe>` and `fun validateCuratedRecipe(input: JsonElement, base: String, collector: Collector): CuratedRecipe?`, both public; `validateProvenance`, `validateStages`, `validatePourOverMethod`, `validateEspressoMethod`, `validateRecipeShape`, `validateTimestamps` internal to the file.

- [ ] **Step 1: Write the failing test**

`ValidateRecipeTest.kt` decodes `shared/fixtures/validation.json` with `Fixtures.FixtureJson` into a test-only DTO whose `custom.valid` is a `JsonElement`, and covers:

- `validateCustomRecipe(custom.valid)` is `Ok`, and the value's `wire.id` is `custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192`, `wire.createdAt` is `2026-01-02T03:04:05.006Z`, and `wire.method.stages` is null.
- The `Ok` value's `wire.toDomain()` succeeds, proving the validator's output satisfies plan A's documented precondition.
- `validateCustomRecipe` of the same record with `id` replaced by `custom.invalidId` fails and its issues contain path `/id` with code `INVALID_FIELD`.
- `validateCustomRecipe` of the same record with `createdAt` and `updatedAt` both replaced by `custom.invalidTimestamp` fails and its issues contain path `/createdAt` with code `INVALID_FIELD`.
- A curated record with both `createdAt` and `updatedAt` fails with an issue at `/createdAt` code `INVALID_FIELD`, and also one at `/updatedAt`.
- A pour-over whose first stage is an `action` fails with path `/method/stages/0` code `SCHEDULE_INVALID`.
- A pour-over whose second stage `atSeconds` equals `durationSeconds` fails with path `/method/stages/1/atSeconds` code `SCHEDULE_INVALID`.
- A pour-over whose second stage `atSeconds` equals the first stage's `atSeconds` fails with path `/method/stages/1/atSeconds` code `SCHEDULE_INVALID`.
- A pour-over with two pour stages whose cumulative water is equal fails with path `/method/stages/1/cumulativeWaterGrams` code `SCHEDULE_INVALID`.
- A pour-over whose final pour exceeds `hotWaterGrams` fails with path `/method/stages/1/cumulativeWaterGrams` code `OUT_OF_RANGE`.
- An espresso method carrying `stages` fails with path `/method/stages` code `INVALID_FIELD`.
- A hot pour-over carrying `iceGrams` fails with path `/method/iceGrams` code `INVALID_FIELD`.
- An iced pour-over with no `iceGrams` fails with path `/method/iceGrams` code `REQUIRED`.
- An espresso with `milkTempCelsius` but no `milkMl` fails with path `/method/milkTempCelsius` code `INVALID_FIELD`.
- A hot espresso with `tonicMl` fails with path `/method/tonicMl` code `INVALID_FIELD`.
- An iced espresso with no `iceGrams` fails with path `/method/iceGrams` code `REQUIRED`.
- A provenance with a `http://` source fails with path `/provenance/sources/0/url` code `INVALID_FIELD`.
- A provenance with seven sources fails with path `/provenance/sources` code `OUT_OF_RANGE`.
- A curated record whose `provenance` is missing fails with an issue at `/provenance` code `REQUIRED`.
- A dose of `18.25` fails with path `/doseGrams` code `INVALID_FIELD`.
- A pour-over dose of `120` fails with path `/doseGrams` code `OUT_OF_RANGE`; an espresso dose of `31` fails the same way; an espresso dose of `4` fails the same way.
- A title of 81 characters fails with path `/title` code `OUT_OF_RANGE`; a title of 80 emoji passes the length check.
- A `preparation` array of 13 items fails with path `/preparation` code `OUT_OF_RANGE`; an empty `preparation` fails with path `/preparation` code `OUT_OF_RANGE`.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ValidateRecipeTest' --console=plain
```

Expected: FAIL, unresolved reference `validateCustomRecipe`.

- [ ] **Step 3: Implement the recipe-level validators in `Validate.kt`**

Port `web/src/core/validate.ts` lines 85–714. The rules that decide the fixture outcomes:

- A `Collector` accumulates issues; a validator returns null as soon as a field it needs is invalid, but keeps collecting so the caller sees every problem.
- `checkKeys(value, base, required, optional, collector)` adds `INVALID_FIELD` at `base/key` for each key in neither list, then `REQUIRED` at `base/key` for each absent required key. Key order follows document order.
- `checkText` normalizes, rejects the control pattern `[\u0000-\u001F\u007F-\u009F]` with `INVALID_FIELD`, and bounds `scalarLength`: below the minimum it is `REQUIRED` when the minimum is 1 and `OUT_OF_RANGE` otherwise; above the maximum it is `OUT_OF_RANGE`.
- `checkTextList` bounds the item count with `OUT_OF_RANGE` and checks each item with `checkText`.
- `checkQuantity` rejects a non-number, a non-finite number, and a number failing `hasTenthsQuantum` with `INVALID_FIELD`, then bounds with `OUT_OF_RANGE`.
- `checkInteger` rejects a non-number, a non-finite number and a non-integer with `INVALID_FIELD`, then bounds with `OUT_OF_RANGE`.
- `checkEnum` rejects anything not in the allowed list with `INVALID_FIELD`. Read the enum from the JSON string and map it to the plan A enum; a JSON value that is not a string is `INVALID_FIELD`.
- Bounds, copied from the web source: title 1–80, summary 1–180, preparation and assembly 1–12 items of 1–280, provenance note 1–600, source title 1–130, source publisher 1–100, source url 1–2048, 1–6 sources, stage label 1–48, stage instruction 1–280, 1–20 stages, `atSeconds` 0–1800, `cumulativeWaterGrams` 0.1–2000, `hotWaterGrams` 10–2000, pour-over `waterTempCelsius` 75–100, `durationSeconds` 15–1800, pour-over `iceGrams` 1–1500, `yieldGrams` 5–150, espresso `waterTempCelsius` 80–100, `shotTargetSeconds` 5–120, `milkMl` 1–600, `milkTempCelsius` 40–75, espresso `iceGrams` 1–500, `condensedMilkGrams` 1–200, `tonicMl` 1–600, `dilutionWaterMl` 1–600, dose 5–30 for espresso and 5–100 for pour-over.
- A category-specific method key that the category does not allow is `INVALID_FIELD` at `base/method/key`; `checkKeys` with the per-category required and optional lists produces exactly that, which is why the "espresso carries pour stages" vector reports `/recipes/0/method/stages`.
- Stages: `atSeconds` must be strictly increasing and strictly below `durationSeconds`, else `SCHEDULE_INVALID` at `.../atSeconds`; a pour stage's cumulative water must be strictly above the previous pour's and at most `hotWaterGrams`, else `SCHEDULE_INVALID` or `OUT_OF_RANGE` at `.../cumulativeWaterGrams`; an action stage carrying `cumulativeWaterGrams` is `INVALID_FIELD` at that path; the first stage must be a pour at `atSeconds` 0, else `SCHEDULE_INVALID` at `stages/0` or `stages/0/atSeconds`; the last pour's cumulative water must equal `hotWaterGrams`, else `SCHEDULE_INVALID` at that stage's `cumulativeWaterGrams`.
- Timestamps: both must pass `isCanonicalTimestamp`, and `createdAt` must not be greater than `updatedAt` (plain string comparison), else `INVALID_FIELD` at `/updatedAt`.
- The output DTO carries **normalized** text and only the fields the category allows; absent optional fields stay null so `explicitNulls=false` omits them on encode.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ValidateRecipeTest' --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/validation android/app/src/test
git commit -m "feat(android): add recipe, method, stage and provenance validators"
```

## Task 4: Catalog and backup validation, and the catalog seed

**Files:**
- Modify: `android/app/src/main/java/com/cuppa/coffee/core/validation/Validate.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/validation/CatalogSeed.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/validation/ValidateDocumentsTest.kt`

**Interfaces:**
- Consumes: everything from Tasks 1–3; `RecipeCatalog`, `Backup` from plan A's `core/model/WireModels.kt`; `Fixtures` and `FixtureJson` from plan A's test helper; the limits from Task 2.
- Produces: `data class CatalogOptions(val release: Boolean = false)`, `fun validateCatalog(input: JsonElement, options: CatalogOptions = CatalogOptions()): Result<RecipeCatalog>`, `fun validateBackup(input: JsonElement): Result<Backup>`, `fun parseImportBytes(bytes: ByteArray): Result<Backup>`, and `fun validateCatalogSeed(text: String): Result<RecipeCatalog>`.

- [ ] **Step 1: Write the failing test**

`ValidateDocumentsTest.kt` decodes both fixtures with `Fixtures.FixtureJson`, mapping each vector's `code` string to an `IssueCode` with `IssueCode.valueOf(code.uppercase())`, and covers:

- **Every** vector in `validation.json`'s `invalid` array: `validateCatalog(vector.input)` is `Fail` and its issues contain `Issue(vector.path, expectedCode)`. Assert the vector count is 15 so a fixture change cannot silently drop coverage.
- `validateCatalog` of the decoded `shared/recipes.json` element is `Ok`, with `schemaVersion` 1 and `recipes.size == expectCatalogEntries` (18).
- `validateCatalog` of that same element with `CatalogOptions(release = true)` is `Ok`, and `releaseEntryRange` is `[16, 20]`.
- `validateCatalog` with `release = true` on a catalog of 15 valid curated recipes fails with an issue at `/recipes` code `LIMIT_EXCEEDED`; on 21 it fails the same way; on 16 and 20 it is `Ok`. Build these by repeating the fixture's first catalog recipe with distinct valid curated ids.
- `validateCatalog` on a catalog of 1001 recipes fails with `/recipes` code `LIMIT_EXCEEDED`.
- A catalog with a duplicate id fails with `/recipes/1/id` code `DUPLICATE_ID`.
- A catalog whose `schemaVersion` is `2` fails with `/schemaVersion` code `UNSUPPORTED_VERSION`; a catalog with no `schemaVersion` fails with `/schemaVersion` code `REQUIRED`.
- `validateBackup` of each of the 3 vectors in `backup.json`'s `valid` array is `Ok`. Assert the vector count is 3.
- **Every** vector in `backup.json`'s `invalid` array: `validateBackup(vector.input)` is `Fail` and its issues contain `Issue(vector.path, expectedCode)`. Assert the vector count is 11.
- `validateBackup` of a backup whose `favoriteIds` has 1501 entries fails with `/favoriteIds` code `LIMIT_EXCEEDED`.
- `validateBackup` of a backup whose `recipes` has 501 entries fails with `/recipes` code `LIMIT_EXCEEDED`.
- `parseImportBytes` of the UTF-8 bytes of an empty valid backup is `Ok`; of 2 MiB + 1 bytes is `Fail` with path `""` code `TOO_LARGE`; of `not json` is `Fail` with path `""` code `INVALID_JSON`.
- `validateCatalogSeed(Fixtures.text("recipes.json"))` is `Ok` with 18 recipes, and every recipe maps to a domain `Recipe` through `toDomain()`.
- `validateCatalogSeed` of a catalog text with an unknown root key is `Fail` containing `/extra` code `INVALID_FIELD`.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ValidateDocumentsTest' --console=plain
```

Expected: FAIL, unresolved references `validateCatalog`, `validateBackup`, `parseImportBytes`, `validateCatalogSeed`.

- [ ] **Step 3: Implement the document validators in `Validate.kt`**

Port `web/src/core/validate.ts` lines 716–865:

- `validateCatalog` runs `checkKeys` on the root with required `schemaVersion` and `recipes` and no optional keys, so an unknown root key is `/extra` `INVALID_FIELD` and an absent one is `/recipes` `REQUIRED`. A non-integer `schemaVersion` present in the document is `/schemaVersion` `INVALID_FIELD`; an integer other than 1 is `UNSUPPORTED_VERSION`.
- A `recipes` value that is not an array is `/recipes` `INVALID_FIELD`; an array outside 1..`MAX_CATALOG_ENTRIES` is `/recipes` `LIMIT_EXCEEDED`; with `release = true` an array outside `RELEASE_MIN_ENTRIES`..`RELEASE_MAX_ENTRIES` adds a second `/recipes` `LIMIT_EXCEEDED`.
- Each entry is validated with `validateCuratedRecipe` at `/recipes/<index>`; a repeated id adds `/recipes/<index>/id` `DUPLICATE_ID` and drops that entry.
- `validateBackup` runs `checkKeys` on the root with required `format`, `schemaVersion`, `exportedAt`, `recipes`, `favoriteIds` and no optional keys. `format` must be exactly `cuppa-backup`; `exportedAt` must pass `isCanonicalTimestamp`; a present-but-wrong value is `INVALID_FIELD` at its path, and an absent one is `REQUIRED` from `checkKeys` — the fixture's "missing exportedAt" expects `REQUIRED`, so do not add a second `INVALID_FIELD`.
- A backup `recipes` array over `MAX_CUSTOM_RECIPES` is `/recipes` `LIMIT_EXCEEDED`; each entry is validated as a **custom** recipe at `/recipes/<index>`, so a `provenance` key is `/recipes/0/provenance` `INVALID_FIELD`.
- A backup `favoriteIds` array over `MAX_FAVORITE_IDS` is `/favoriteIds` `LIMIT_EXCEEDED`; each entry must be a string passing `isCuratedId` or `isCustomId`, else `/favoriteIds/<index>` `INVALID_FIELD`; a repeated id is `/favoriteIds/<index>` `INVALID_FIELD`.
- Both return `ok` only when the collector is empty, and the returned value is built from the validated pieces with normalized text.
- `parseImportBytes` composes Task 1's reader with `validateBackup`, returning the reader's failure unchanged.

- [ ] **Step 4: Implement `CatalogSeed.kt`**

```kotlin
fun validateCatalogSeed(text: String): Result<RecipeCatalog> =
    when (val parsed = parseStrictJson(text.toByteArray(Charsets.UTF_8))) {
        is Result.Fail -> parsed
        is Result.Ok -> validateCatalog(parsed.value, CatalogOptions(release = true))
    }
```

This is the pure half of doc 04's catalog load; plan C adds the asset read, the off-main-thread dispatch and the memoization.

- [ ] **Step 5: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ValidateDocumentsTest' --console=plain
```

Expected: PASS.

- [ ] **Step 6: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/validation android/app/src/test
git commit -m "feat(android): add catalog and backup validation and the catalog seed check"
```

## Task 5: Backup merge preview and export

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/backup/Library.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/backup/Import.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/backup/Export.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/backup/BackupTest.kt`

**Interfaces:**
- Consumes: `CustomRecipe`, `Backup` from plan A's `core/model/WireModels.kt`; `CuppaJson`; `Result`, `ok`, `fail`, `issue`, `IssueCode`; `MAX_CUSTOM_RECIPES` and `MAX_FAVORITE_IDS` from Task 2's `Limits.kt`; `validateCustomRecipe` from Task 3; `Fixtures` and `FixtureJson`.
- Produces:
  - `data class LibraryRecord(val revision: Long, val recipes: List<CustomRecipe>, val favoriteIds: List<String>)` and `fun emptyLibrary(): LibraryRecord`.
  - `data class ImportPreview(val added: List<CustomRecipe>, val replaced: List<CustomRecipe>, val kept: List<String>, val favoritesAdded: List<String>, val favoritesSkipped: List<String>, val merged: LibraryRecord)` and `fun prepareImport(current: LibraryRecord, incoming: Backup, curatedIds: List<String>): Result<ImportPreview>`.
  - `const val MAX_BACKUP_BYTES = 2 * 1024 * 1024`, `data class ExportResult(val json: String, val fileName: String, val byteLength: Int)`, and `fun exportBackup(library: LibraryRecord, curatedIds: List<String>, exportedAt: String): Result<ExportResult>`.

- [ ] **Step 1: Write the failing test**

`BackupTest.kt` decodes `shared/fixtures/backup.json` with `Fixtures.FixtureJson`, resolves each named record in `customRecipes` through `validateCustomRecipe` (so the test also proves every fixture record passes our validator), and covers:

- The `bounds` block matches our constants: `maxCustomRecipes == MAX_CUSTOM_RECIPES`, `maxFavoriteIds == MAX_FAVORITE_IDS`, `maxBackupBytes == MAX_BACKUP_BYTES`.
- **Every** case in the fixture's `merge` array, with `curatedIds` taken from the fixture: build `current` from its `revision`, named `recipes` and `favoriteIds`; build `incoming` as a `Backup` whose `recipes` are the named records, whose `favoriteIds` are the case's, `format = "cuppa-backup"`, `schemaVersion = 1`, `exportedAt = "2026-03-04T05:06:07.008Z"`; call `prepareImport`; assert the result is `Ok` and that `added`, `replaced`, `kept`, `favoritesAdded` and `favoritesSkipped` match the `expect` ids in order, that `merged.revision == expect.mergedRevision`, that `merged.favoriteIds == expect.mergedFavoriteIds` in order, and that `merged.recipes` map back to `expect.mergedRecipeNames` in order. Assert the case count is 8.
- Name resolution maps a merged recipe back to a fixture name by structural equality of its `wire` against each named record's validated `wire`; every name must resolve, and no two names may resolve to the same record.
- For the case with `applyTwice: true`, run `prepareImport` a second time with `current` set to the first preview's `merged`, and assert the second preview against the same `expect` block.
- **Every** case in the fixture's `export` array: build the library from its `revision`, named `recipes` and `favoriteIds`; call `exportBackup(library, fixture.curatedIds, case.exportedAt)`; assert `Ok`, `fileName == expect.fileName`, and that decoding `json` with `Fixtures.FixtureJson` into a `Backup` gives `recipes.map { it.id } == expect.recipeIds` and `favoriteIds == expect.favoriteIds`. Assert the case count is 4.
- `exportBackup` of an empty library at `2026-01-01T00:00:00.000Z` produces exactly this text, including the trailing newline and two-space indent:

```json
{
  "format": "cuppa-backup",
  "schemaVersion": 1,
  "exportedAt": "2026-01-01T00:00:00.000Z",
  "recipes": [],
  "favoriteIds": []
}
```

- `byteLength` equals `json.toByteArray(Charsets.UTF_8).size` for every export case.
- `exportBackup` of a library whose export would exceed `MAX_BACKUP_BYTES` fails with a single issue at path `""` code `LIMIT_EXCEEDED`.
- **Review Focus 5:** `prepareImport` with a current library of `MAX_CUSTOM_RECIPES` records and an incoming backup carrying one new id fails with an issue at `/recipes` code `LIMIT_EXCEEDED`, and the returned value is `Fail` — nothing is merged. Build the 500 records by cloning one valid fixture record with distinct valid custom ids.
- **Review Focus 5:** `prepareImport` with a current library of `MAX_FAVORITE_IDS` curated favourites and an incoming backup carrying one more curated favourite fails with an issue at `/favoriteIds` code `LIMIT_EXCEEDED`.
- `prepareImport` keeps the local record when the incoming `updatedAt` is equal to the local one, and replaces only when strictly newer — pinned by the fixture's "keeps the local record when timestamps are equal" and "replaces only for a strictly newer updatedAt" cases.
- `prepareImport` never rewrites an id and never merges two records that share a title — pinned by the fixture's "never rewrites ids or merges titles" case.
- `emptyLibrary()` is `LibraryRecord(0, emptyList(), emptyList())`.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*BackupTest' --console=plain
```

Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement `Library.kt`, `Import.kt` and `Export.kt`**

`prepareImport` ports `web/src/core/backup.ts` exactly:

- Start from `current.recipes` as a mutable list with an id-to-index map.
- For each incoming recipe: if the id is absent, append it and record it in `added`; if present and `incoming.updatedAt > local.updatedAt` (plain string comparison, which is correct for canonical timestamps), replace at that index and record it in `replaced`; otherwise record the id in `kept`.
- `known` is `curatedIds` plus every merged recipe id. For each incoming favourite id: skip silently if already in the merged favourites; if `known`, append and record in `favoritesAdded`; otherwise record in `favoritesSkipped`.
- If the merged recipe count exceeds `MAX_CUSTOM_RECIPES`, return `fail(listOf(issue("/recipes", IssueCode.LIMIT_EXCEEDED)))`. If the merged favourite count exceeds `MAX_FAVORITE_IDS`, return `fail(listOf(issue("/favoriteIds", IssueCode.LIMIT_EXCEEDED)))`.
- `merged.revision` is `current.revision`, unchanged — the preview never bumps it.

`exportBackup` ports the web export:

- `known` is `curatedIds` plus the library's recipe ids.
- Recipes sorted by id ascending; favourites filtered to `known`, deduplicated, sorted ascending. Kotlin `String` ordering is UTF-16 code-unit order, which matches the web comparison.
- Encode with a dedicated instance that inherits `CuppaJson` and adds pretty printing:

```kotlin
private val ExportJson: Json = Json(CuppaJson) {
    prettyPrint = true
    prettyPrintIndent = "  "
}
```

- `json` is the encoded text plus a trailing `"\n"`. The DTO declaration order in plan A's `Backup`, `RecipeWire`, `MethodWire` and `StageWire` already matches the web object's key order, so the bytes match the web export.
- `byteLength` is the UTF-8 byte length; over `MAX_BACKUP_BYTES` returns `fail(listOf(issue("", IssueCode.LIMIT_EXCEEDED)))`.
- `fileName` is `"cuppa-backup-${exportedAt.substring(0, 10)}.json"`.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*BackupTest' --console=plain
```

Expected: PASS, including all 8 merge cases and all 4 export cases.

- [ ] **Step 5: Run the full verification command from doc 04**

```powershell
.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug --console=plain
```

Expected: BUILD SUCCESSFUL. Lint may report warnings; it must not report errors.

- [ ] **Step 6: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/backup android/app/src/test
git commit -m "feat(android): add backup merge preview and export"
```

## Definition of done

- `.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug` succeeds from `android/`.
- All 15 `validation.json` invalid vectors, the 3 `backup.json` valid vectors, the 11 `backup.json` invalid vectors, the 8 merge cases and the 4 export cases are asserted by a passing test, and each test asserts its vector count so a fixture change cannot silently drop coverage.
- `validateCatalogSeed` accepts the repository's `shared/recipes.json` under release options with 18 entries.
- The five Review Focus tests exist and pass.
- No file outside `android/` and this plan document has been changed, and no dependency was added.
