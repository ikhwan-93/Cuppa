# 02 — Recipe and backup data contract

`shared/recipes.json` is JSON UTF-8, schema version `1`. Stock data is immutable; users may duplicate it as an editable custom recipe. `category` is the method discriminator, `temperature` is serving temperature (iced espresso still extracts hot), and `kind` is the stage discriminator. All wire keys are case-sensitive. Optional fields are **omitted**, never `null`; numbers are JSON numbers, not strings, dates, or booleans. Domain serializers emit the keys shown below. The input validator runs before constructing typed DTOs and is authoritative for cross-field rules. A language decoder alone is insufficient (ignore-unknown, optional/null, or default behaviors differ across runtimes).

## TypeScript (canonical discriminated DTOs)

Target: `web/src/core/model.ts`. `CustomRecipe` has the identical method shapes but custom identity and timestamps; a backup never contains curated recipes.

```ts
export type Category = 'espresso' | 'pour-over';
export type Temperature = 'hot' | 'iced';
export type Brewer = 'v60' | 'kalita-wave' | 'chemex' | 'other';
export type Grind = 'fine' | 'medium-fine' | 'medium' | 'medium-coarse' | 'coarse';
export interface Source { title: string; publisher: string; url: string }
export interface Provenance {
  kind: 'published-baseline' | 'adaptation' | 'house';
  note: string;
  sources: Source[];
}
export interface StageFields { atSeconds: number; label: string; instruction: string }
export interface PourStage extends StageFields { kind: 'pour'; cumulativeWaterGrams: number }
export interface ActionStage extends StageFields { kind: 'action'; cumulativeWaterGrams?: never }
export type Stage = PourStage | ActionStage;
export interface PourOverMethod {
  brewer: Brewer;
  hotWaterGrams: number;
  iceGrams?: number;
  waterTempCelsius: number;
  grind: Grind;
  durationSeconds: number;
  stages: Stage[];
}
export interface EspressoMethod {
  yieldGrams: number;
  waterTempCelsius: number;
  shotTargetSeconds: number;
  milkMl?: number;
  milkTempCelsius?: number;
  iceGrams?: number;
  condensedMilkGrams?: number;
  tonicMl?: number;
  dilutionWaterMl?: number;
  cocoaGrams?: number;
  sugarGrams?: number;
  syrupMl?: number;
  caramelMl?: number;
}
export interface RecipeBase {
  id: string;
  title: string;
  summary: string;
  temperature: Temperature;
  doseGrams: number;
  preparation: string[];
  assembly: string[];
}
export interface PourOverRecipe extends RecipeBase { category: 'pour-over'; method: PourOverMethod }
export interface EspressoRecipe extends RecipeBase { category: 'espresso'; method: EspressoMethod }
export type Recipe = PourOverRecipe | EspressoRecipe;
export type CuratedRecipe = Recipe & { provenance: Provenance; createdAt?: never; updatedAt?: never };
export type CustomRecipe = Recipe & { createdAt: string; updatedAt: string; provenance?: never };
export interface RecipeCatalog { schemaVersion: 1; recipes: CuratedRecipe[] }
export interface Backup {
  format: 'cuppa-backup';
  schemaVersion: 1;
  exportedAt: string;
  recipes: CustomRecipe[];
  favoriteIds: string[];
}
```

## Kotlin JSON DTOs

Target `android/app/src/main/java/com/cuppa/coffee/core/model/WireModels.kt`. Shared `MethodWire` and `RecipeWire` **wire-only** supersets avoid hidden class discriminators. After verifying exact keys, category, temperature and identity, expose a sealed domain projection with methods specialized for brewing. Kotlinx serialization: `encodeDefaults=false`, `explicitNulls=false`, no `classDiscriminator` on these concrete classes, `isLenient=false`, `ignoreUnknownKeys=false`, `coerceInputValues=false`, `allowSpecialFloatingPointValues=false`. Preserve by encoding the validated DTO, not a polymorphic subclass.

```kotlin
package com.cuppa.coffee.core.model
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable enum class Category {
    @SerialName("espresso") ESPRESSO, @SerialName("pour-over") POUR_OVER
}
@Serializable enum class Temperature {
    @SerialName("hot") HOT, @SerialName("iced") ICED
}
@Serializable enum class Brewer {
    @SerialName("v60") V60, @SerialName("kalita-wave") KALITA_WAVE,
    @SerialName("chemex") CHEMEX, @SerialName("other") OTHER
}
@Serializable enum class Grind {
    @SerialName("fine") FINE, @SerialName("medium-fine") MEDIUM_FINE,
    @SerialName("medium") MEDIUM, @SerialName("medium-coarse") MEDIUM_COARSE,
    @SerialName("coarse") COARSE
}
@Serializable enum class StageKind {
    @SerialName("pour") POUR, @SerialName("action") ACTION
}
@Serializable enum class ProvenanceKind {
    @SerialName("published-baseline") PUBLISHED_BASELINE,
    @SerialName("adaptation") ADAPTATION, @SerialName("house") HOUSE
}
@Serializable data class Source(val title: String, val publisher: String, val url: String)
@Serializable data class Provenance(val kind: ProvenanceKind, val note: String, val sources: List<Source>)
@Serializable data class StageWire(
    val atSeconds: Int, val kind: StageKind, val label: String, val instruction: String,
    val cumulativeWaterGrams: Double? = null
)
@Serializable data class MethodWire(
    val waterTempCelsius: Int,
    val brewer: Brewer? = null,
    val hotWaterGrams: Double? = null,
    val iceGrams: Double? = null,
    val grind: Grind? = null,
    val durationSeconds: Int? = null,
    val stages: List<StageWire>? = null,
    val yieldGrams: Double? = null,
    val shotTargetSeconds: Int? = null,
    val milkMl: Double? = null,
    val milkTempCelsius: Int? = null,
    val condensedMilkGrams: Double? = null,
    val tonicMl: Double? = null,
    val dilutionWaterMl: Double? = null,
    val cocoaGrams: Double? = null,
    val sugarGrams: Double? = null,
    val syrupMl: Double? = null,
    val caramelMl: Double? = null
)
@Serializable data class RecipeWire(
    val id: String, val title: String, val summary: String, val category: Category,
    val temperature: Temperature, val doseGrams: Double, val method: MethodWire,
    val preparation: List<String>, val assembly: List<String>, val provenance: Provenance? = null,
    val createdAt: String? = null, val updatedAt: String? = null
)
@Serializable data class RecipeCatalog(val schemaVersion: Int, val recipes: List<RecipeWire>)
@Serializable data class Backup(val format: String, val schemaVersion: Int, val exportedAt: String,
    val recipes: List<RecipeWire>, val favoriteIds: List<String>)
// Not wire wrappers: create only from corresponding validated decode paths.
@JvmInline value class CuratedRecipe internal constructor(val wire: RecipeWire)
@JvmInline value class CustomRecipe internal constructor(val wire: RecipeWire)
```

## Swift `Codable` DTOs

Target `ios/Cuppa/Core/WireModels.swift`. Use standard `JSONDecoder`/`JSONEncoder` after the same pre-validation; default coding-key strategy. Keep timestamps as validated strings on wire. SwiftData entities are distinct persistence records (doc 05), not these DTOs. Codable synthesis omits nil optionals. Memberwise construction with optional fields defaults to nil only if you add a convenience factory; construct in one domain mapper.

```swift
import Foundation

enum Category: String, Codable, Sendable { case espresso; case pourOver = "pour-over" }
enum Temperature: String, Codable, Sendable { case hot, iced }
enum Brewer: String, Codable, Sendable { case v60, chemex, other; case kalitaWave = "kalita-wave" }
enum Grind: String, Codable, Sendable {
    case fine, medium, coarse
    case mediumFine = "medium-fine", mediumCoarse = "medium-coarse"
}
enum StageKind: String, Codable, Sendable { case pour, action }
enum ProvenanceKind: String, Codable, Sendable {
    case publishedBaseline = "published-baseline", adaptation, house
}
struct Source: Codable, Sendable { let title: String; let publisher: String; let url: String }
struct Provenance: Codable, Sendable {
    let kind: ProvenanceKind; let note: String; let sources: [Source]
}
struct StageWire: Codable, Sendable {
    let atSeconds: Int; let kind: StageKind; let label: String; let instruction: String
    let cumulativeWaterGrams: Double?
}
struct MethodWire: Codable, Sendable {
    let waterTempCelsius: Int
    let brewer: Brewer?
    let hotWaterGrams: Double?
    let iceGrams: Double?
    let grind: Grind?
    let durationSeconds: Int?
    let stages: [StageWire]?
    let yieldGrams: Double?
    let shotTargetSeconds: Int?
    let milkMl: Double?
    let milkTempCelsius: Int?
    let condensedMilkGrams: Double?
    let tonicMl: Double?
    let dilutionWaterMl: Double?
    let cocoaGrams: Double?
    let sugarGrams: Double?
    let syrupMl: Double?
    let caramelMl: Double?
}
struct RecipeWire: Codable, Sendable {
    let id: String; let title: String; let summary: String; let category: Category
    let temperature: Temperature; let doseGrams: Double; let method: MethodWire
    let preparation: [String]; let assembly: [String]; let provenance: Provenance?
    let createdAt: String?; let updatedAt: String?
}
struct RecipeCatalog: Codable, Sendable { let schemaVersion: Int; let recipes: [RecipeWire] }
struct Backup: Codable, Sendable {
    let format: String; let schemaVersion: Int; let exportedAt: String
    let recipes: [RecipeWire]; let favoriteIds: [String]
}
// Domain wrappers only, initialized by the corresponding validated repository path.
struct CuratedRecipe: Sendable { let wire: RecipeWire }
struct CustomRecipe: Sendable { let wire: RecipeWire }
```

## Validation, in evaluation order

1. **Framing.** For imports, at most 2 MiB (`2 * 1024 * 1024`) uncompressed UTF-8 bytes, optional single UTF-8 BOM, depth ≤12 (root object depth 1); reject malformed UTF-8, unpaired surrogates, duplicate object keys (including escape-equivalent names), NaN/Infinity, duplicate IDs and unexpected keys. Duplicate keys/depth require a token-level strict reader before a JSON parser that collapses duplicate keys; avoid ad hoc regex scanning. For catalog validate root keys, `schemaVersion === 1`, 1–1000 objects; release additionally asserts 16–24 curated entries. Unknown version → `unsupported_version`; bad syntax/encoding → `invalid_json`; wrong keys or shape → `invalid_field`; refuse whole input. Check exact required keys and type before semantic constraints. Values in the `Int` fields must be mathematically integral; normalize number nodes to integral representation before typed decoding (e.g. `1.0` → `1`). Only built-in containers and scalar fields shown above are allowed.
2. **ID and text.** Catalog slug length 3–64 matching `^[a-z0-9]+(?:-[a-z0-9]+)*$`, not prefixed `custom-`. Custom ID `custom-` followed by canonical lowercase RFC 4122 UUID v4 (`[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}`), generated on create/duplicate only. IDs never edited. Normalize editable strings NFC; trim Unicode White_Space at both ends and reject C0/C1 controls including LF in each field after trimming, except the editor handles CR/LF as row separators before applying trim; all limits count Unicode scalar values after trim, not UTF-16 units or graphemes. `title` 1–80, `summary` 1–180, stage `label` 1–48, stage `instruction` and each `preparation` / `assembly` item 1–280. Preparation and assembly each have 1–12 items, all nonblank. Display as plain text; never parse as HTML/Markdown. Title need not be unique. Time stamps on custom records only, UTC canonical `YYYY-MM-DDTHH:mm:ss.SSSZ`, years `0001–9999`, real Gregorian datetime, no leap second; require `createdAt <= updatedAt`. New saves use wall UTC; edit sets `updatedAt = max(now, previous.updatedAt + 1 ms)`; if that overflows, reject with Save error. Exports always canonicalize timestamps and normalized text.
3. **Quantities and serving.** All g/mL numeric ranges below are inclusive and use the tenths rules in doc 00; optional blank form fields → absent, not zero. All temperatures and times are finite integers. UI fields may accept `.` or `,` as decimal separator for quantities, never grouping or exponent; trim surrounding spaces, match `[0-9]+(?:[.,][0-9])?` for final quantities (allow partial input while typing). Time accepts `m:ss` with 2-digit seconds 00–59 or whole seconds, parses once, then validates ranges. Kelvin/Fahrenheit not stored. Seed and user records use the same bounds:

   | Field | Requirements |
   |---|---|
   | `doseGrams` | Espresso `5–30`, pour-over `5–100`; calculator uses same input bounds. |
   | `hotWaterGrams` / pour-over `iceGrams` | `10–2000` / iced `1–1500` required, hot forbidden. |
   | `waterTempCelsius` | Pour-over `75–100`, espresso `80–100`; required in both. |
   | `durationSeconds` / `stages` | Pour-over `15–1800`, 1–20 stages, first is pour at `0`. |
   | `yieldGrams` / `shotTargetSeconds` | Espresso `5–150` / `5–120`; required. |
   | `milkMl` / `milkTempCelsius` | Espresso optional `1–600`; optional `40–75` only when milk exists and hot. |
   | espresso `iceGrams` | Required iced `1–500`, forbidden hot. |
   | `condensedMilkGrams`, `tonicMl`, `dilutionWaterMl` | Espresso optional `1–200`, `1–600`, `1–600`; tonic allowed iced only. No inference that condensed milk requires other milk. |
   | `cocoaGrams`, `sugarGrams`, `syrupMl`, `caramelMl` | Espresso optional flavourings `1–200`, `1–200`, `1–600`, `1–600`; allowed hot or iced; scaled with the dose. |

   `brewer` and `grind` required for pour-over; only common field names plus those listed for the chosen category are allowed. Boundaries are app guardrails, not extraction standards. V1 does not force acceptable taste or make density assumptions. Calculator may output quantities above base input validation maxima because it never saves those as recipe base quantities. Never normalize a forbidden field away on import.
4. **Pour schedule.** `atSeconds` integers strictly increasing, in `[0,durationSeconds)`; no sort on import. `pour` requires `cumulativeWaterGrams` > previous pour, in `[0.1, hotWaterGrams]`; `action` forbids that key and has no numeric target. Final **pour** must equal `hotWaterGrams` at tenths precision, even if action rows follow it. Stage time is when to start doing the action, not necessarily when its weight must be reached. All pour targets are cumulative hot water after a fresh tare, never ice. Reject all-zero, repeated times/weights, play past duration and missing initial pour (`schedule_invalid`). Espresso never carries timed pour stages.
5. **Attribution.** Curated only, required, title 1–130, publisher 1–100, note 1–600, 1–6 sources, each URL a valid absolute `https` URL 1–2048 characters, with non-empty host and no credentials. No URL fetch/prefetch is required to load the catalog. UI displays “Published baseline”, “Adapted by Cuppa” or “Cuppa recipe” plus note and sources; published baseline does not imply every field is published. Catalog links reviewed by an editor; open only on explicit user action. Custom recipes accept no source/provenance fields. Duplicating leaves curated recipe/attribution intact; editor's new user-owned copy is not represented as verified.

## Form contract (all targets)

Default new: pour-over, hot; one stage draft at 00:00 of type Pour, blank target; brewer V60, grind medium-fine, water temperature 94, duration 180, blank dose/water and blank required text. Espresso defaults `93 °C`/`28 s`, blank dose/yield. Switching category or Hot/Iced keeps common fields; stash category/temp-specific draft in memory and restore if toggled back within the same editor. Hide and omit irrelevant fields when saving, require ice once iced, do not inject an automatic ratio. Stage rows have draft-only stable IDs (create once, not index keys). Add Pour/Action below last with blank time (no implicit shifts), remove and move up/down (keyboard accessible); reflect entered order in draft and flag invalid times after reorder. First row constrained to Pour at zero (delete only if the next row is deliberately reconfigured; offer explicit UI correction, do not silently rewrite time/weight). Row fields include cumulative target only for Pour; a disabled explanatory row reads “Actions have no water target.” Prep/finish ordered list editors add/remove at bounds. Validate on blur and Save, show first invalid field and inline messages, retain full draft on failure, no autosave. Error paths are JSON Pointers (e.g. `/method/stages/2/atSeconds`); stable codes: `invalid_json`, `too_large`, `unsupported_version`, `invalid_field`, `required`, `out_of_range`, `duplicate_id`, `schedule_invalid`, `limit_exceeded`, `storage_failed`. Show actionable localized text; never clear another field to hide an error.

## Backup and merge

`format: "cuppa-backup"`, version 1, `exportedAt` timestamp, `recipes` and `favoriteIds` may be empty. Max 500 custom records and 1500 unique favorite IDs. Export UTF-8 JSON with `application/json`, name `cuppa-backup-YYYY-MM-DD.json` (UTC), sort custom recipes by ID and favorites lexicographically. Export only committed valid custom recipes and favorites referencing existing curated/custom recipes. No settings, timer, draft fields, computed quantities or catalog. If encoding exceeds 2 MiB, fail explicitly (UI offers deletion/export cleanup, never truncated output). Input may favorite syntactically valid IDs unknown to the current install. Preview merge on full validation: add missing custom IDs, replace for strictly newer `updatedAt`, keep local when incoming older or same (for equal timestamp/different content show “Local version kept” in preview). Compare by canonical timestamp lexicographically. Union favorites; skip and count IDs unresolved **after** merge; a newer remote edit does not clear a favorite. Ignore only unresolved favorites, not malformed IDs/recipes. Report counts `added`, `replaced`, `kept`, `favoritesAdded`, `favoritesSkipped`; reject if merged store exceeds bounds. User must confirm; verify store revision at commit and re-preview if stale. Single storage transaction/key update, no partial effects on parse, quota, cancellation or schema mismatch; import twice is idempotent. Delete custom and its favorite atomically. No merging titles, rewriting IDs or replacing curated records. Native storage and web adapters map errors to the same user-visible behavior.
