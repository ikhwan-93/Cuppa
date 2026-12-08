# 00 — Cuppa implementation blueprint

**Audience:** DeepSeek 4 Pro. Implement against these contracts, not against screen mockups alone. This handoff ships specifications and an immutable seed catalog, not an application. V1 is local-first, English (UI strings centralized for future localization), metric. Accounts and sync are optional on every platform and follow `docs/superpowers/specs/2026-12-07-accounts-and-sync.md`: a device that never signs in keeps working with no account. Only espresso-based drinks and hot/flash-chilled pour-over; no cold brew, immersion, moka, equipment marketplace, telemetry or subscriptions. Espresso-based drinks may be dairy-free or have no milk. Do not add a third category.

## Repository map (target at implementation)

```text
/
  docs/00-ARCHITECTURE.md … 06-UNSLOP-QA-CHECKLIST.md
  shared/
    recipes.json                  # canonical versioned catalog; checked in now
    recipe-catalog.schema.json    # future structural schema; doc 02 is authoritative
    backup.schema.json
    fixtures/{scaling,timer,validation,backup}.json
  web/
    package.json
    package-lock.json
    next.config.ts
    postcss.config.mjs
    src/app/                     # see doc 03
    src/components/{shell,explorer,recipe,brew,editor,settings,ui}/
    src/core/{model,validate,scale,timer,backup}.ts
    src/platform/{storage,audio,clock}.ts
    src/assets/{fonts,textures}/
    tests/{unit,e2e}/
  android/
    gradlew / gradlew.bat
    gradle/wrapper/
    settings.gradle.kts
    build.gradle.kts
    app/build.gradle.kts
    app/schemas/                 # exported Room migrations
    app/src/main/{java/com/cuppa/coffee,res}/
    app/src/{test,androidTest}/
  ios/
    project.yml                  # XcodeGen is the only project definition; doc 05
    Cuppa/{App,Core,Data,Features,Design,Resources}/
    CuppaTests/
    scripts/build-ipa.sh
  codemagic.yaml                 # root; doc 05
  .github/workflows/{checks,android-build,ios-build}.yml
  .gitignore
```

One canonical data file; never hand-copy data into platform sources. Web imports it at build time from `web/src/core/catalog.ts` via `../../../shared/recipes.json`; import on the server where practical, not across every client bundle. Android adds only the canonical file via a generated assets source (doc 04). iOS explicitly adds it to Copy Bundle Resources through XcodeGen. Separate per-platform pure core modules implement the same math and consume the same fixture JSON in tests; no shared runtime or cross-platform bridge. Preflight rejects an invalid catalog before app release. If a native shipped bundle nevertheless fails to decode, show “Recipe catalog unavailable” with Settings and custom recipes still usable; never substitute invented data or silently drop catalog rows. Curated IDs are permanent. Custom IDs use a disjoint namespace.

## Scaling contract (normative)

In JSON, quantities are positive metric decimal numbers with at most one decimal digit. Convert validated base amounts to integer tenths by parsing the decimal representation (or `round(x*10)` after checking quantum within `1e-7` of an integer). Parse UI dose directly to tenths. All arithmetic below is integer, signed 64-bit or safe JS `number` integer; divide by integer floor, not floating midpoint rounding. For `n ≥ 0, d > 0`, define `R(n,d) = floor((2*n + d)/(2*d))` (nearest; ties up). Base dose `B` and requested dose `D` in tenths of a gram, factor `D/B`. For any base mass or volume `X` in tenths, `scaledTenths = R(X*D,B)`. Do not round the scale factor, convert mass to volume twice, or feed displayed values back into calculations. `undefined` stays absent. Do not scale time, temperatures, grind, vessel or brewer. The bounds in doc 02 keep all products well below JS safe-integer limits.

| Domain | Computation | Display and meaning |
|---|---|---|
| Hot brew water | `W = R(baseHotWaterTenths * D,B)` | `W/10 g`; optional secondary `≈ W/10 mL` by convention `1 g ≈ 1 mL`, not true at kettle temperature. Scale instructions always use grams. |
| Ice | `I = R(baseIceTenths * D,B)` | `I/10 g`; never as volume or in the cumulative hot-water targets. |
| Total brew water | `W + (I or 0)` | Potential input mass only, not beverage yield or melt guarantee. Hot-only ratio optional on iced, labeled separately. |
| Milk / tonic / dilution water | independently scale each original mL quantity | Liquid milk is measured before steaming, not foam volume. Dilution water is post-shot and unrelated to reservoir water. |
| Espresso yield / condensed milk | independently scale each original gram quantity | Yield is liquid on the cup scale, not input water or shot volume. Condensed milk weighed separately. |
| Cumulative pour | `C_i = R(baseCumulativeTenths_i * D, B)` | Show `C_i/10 g` as scale target; incremental dose `C_i - C_prev`, with `C_prev = 0` initially, action rows skipped. Last target equals `W` exactly. If scaling collapses two targets or an ingredient rounds to zero, show “This dose is too small for this recipe” and disable Start; don't silently drop/merge. |
| Coffee ratio | `ratioTenths = R(10 * numerator, B)` | `1:<value>` using **unrounded base** numerator in tenths (`hot water + ice`, or espresso yield). Espresso label “Coffee : yield”; filter “Coffee : total water”; iced secondary “Coffee : hot water”. |
| Ice share | `R(100 * baseIceTenths, baseHotWaterTenths + baseIceTenths)` | whole percent of total brew water for iced pour-over only. |

At most one decimal, strip `.0`; V1 display `.` and no thousands grouping in measures. Use ASCII `:` in ratios and `mm:ss` with zero-padded digits (all duration bounds <60 min). Apply numeric type to figures and tokens in authored text (digit runs with internal `.:,+–-` when between digits, plus clocks/ratios as one span); annotate speech (“one to fifteen”, “one minute thirty seconds”) where punctuation may be read poorly. Units are `g`, `mL`, `°C`; dynamic figures and units get a nonbreaking separator. Calculator starts at base dose each fresh detail, not a saved mutation; UI draft filters must accept partial strings without applying invalid state. Start enabled only for valid applied dose; retain last valid preview marked as stale while invalid. Scale guidance: “Check brewer, cup and basket capacity before scaling”; do not promise scaled recipes preserve extraction timing, do not infer capacities. Each guided session freezes all scaled results and displayed recipe instructions.

### Golden examples

| Recipe / requested dose | Expected |
|---|---|
| Kasuya / 23.3 g | 349.5 g hot; cumulative 69.9, 139.8, 209.7, 279.6, 349.5 g; five 69.9 g increments; ratio 1:15. |
| Japanese Iced V60 / 21.7 g | 130.2 g hot; 86.8 g ice; 217 g total; cumulative 26, 52.1, 78.1, 104.2, 130.2 g; increments 26, 26.1, 26, 26.1, 26 g; 1:10 total, 1:6 hot, 40% ice. |
| Iced Spanish Latte / 19.5 g | Espresso 39 g; milk 130 mL; ice 108.3 g; condensed milk 21.7 g; 1:2; shot check 28 seconds. |
| `B=200,D=205,X=50` | 51 tenths; half case `B=200,D=205,X=20` → 21 tenths. |

## Guided timer contract

Pure reducer uses integer milliseconds; state: `idle → running ↔ paused → finished`; `Reset` from any non-idle → idle (confirmation if running/paused); espresso `Stop shot` or pour-over `Finish brew` may end early (no auto-equipment control). `Start over` after finished returns to idle for the same snapshot; start separately. At most one running/paused session per installation/tab leader. Opening another recipe doesn't end it; its Start offers `Return to brew` / `Discard and start new`. Never put scalding or pressurized equipment under app control.

At start capture monotonic time. Running elapsed = `min(durationMs, accumulatedMs + max(0, nowMono - startMono))`. On pause, materialize elapsed and cancel scheduled cues. Elapsed seconds are floor of elapsedMs/1000; timer updates only when displayed seconds/stage/state change. Reconcile before handling any action; when elapsed reaches duration, mark finished once. Pour stages use latest `atSeconds*1000 <= elapsed`; `pour` displays the target and increment, `action` shows instructions without a faux zero or repeated target. Idle preview shows first stage; explicit Start sets stage zero without a beep. For espresso show one extraction phase with yield target and label “Stop at target weight”; at duration or early stop show assembly, with “Time check — stop at target weight” at automatic finish (timer cannot sense yield). For pour-over duration use “Check drawdown,” not “remove immediately,” unless a recipe explicitly calls for it. No editable time or unit swapping in the running session. Do not narrate seconds through screen readers; announce stage, pause/resume, and completion only.

A cue is logical `(sessionId, boundaryIndex)` and is evaluated once at crossing, with platform delivery caveats. On a normal ticking UI play only the latest newly crossed cue, including finish if both; on resume/reload/restoration/reconciliation mark crossed indices handled with **no** catch-up audio/haptics. Use at most one live output owner (Web tab, Android service, iOS foreground or system notification). Paused time advancement is always zero. Test exact-boundary events, duplicate ticks, late wake, finish once and idempotent reset with fake clocks.

Serialize a local-only, versioned session snapshot (not a backup field): `version:1`, `sessionId` UUID string, `state` (`running|paused|finished`), `recipe` full canonical record, `doseTenths`, `elapsedMsAtSave`, `savedWallEpochMs` (UTC), optional `runningAnchorMonotonicMs` with platform context, `lastLogicalCueIndex`. Initial boundary index 0, finish index = stage count (espresso finish index 1). Save on transitions and moving to background; do not write every tick. Live elapsed ignores wall-clock jumps. On recovery use a trusted same-clock monotonic anchor where provable, otherwise use `max(0, currentWall - savedWall)` for running only; defensively cap at duration and snap to finished if necessary. A clock change between process restarts can alter elapsed; no catch-up cues. Snapshot may outlive recipe edits/deletion; link still uses frozen data and missing originals remove only the back-to-original action. If invalid, discard just snapshot. Keep a finished snapshot until explicit reset/back-to-recipe dismissal or another session replaces it. Expose “Return to brew” for running/paused sessions across screens.

## Conventions and execution order

1. **Contracts:** Read docs 00–06 and parse seed. Implement exact DTOs, validation/errors, reducers and integer scaling on all targets. Write shared fixtures first; signatures `validateCatalog`, `validateCustomRecipe`, `scaleRecipe`, `reduceTimer`, `prepareImport`. Use immutable DTOs; domain computations have no UI, storage, clock globals or accessibility copy. Errors use stable path/code; no leaked raw JSON, URLs or exceptions in errors. Reject new major schemas, do not guess migrations.
2. **Storage:** Implement repositories, ID uniqueness and all-or-nothing import before UI. Version persistence and fixtures. No network fitness dependencies on timer, fonts or catalog after load/install. No cloud/user telemetry. Keep generated build directories, local secrets, `.xcodeproj` and certificates untracked; check in lockfiles, Gradle wrapper and Room SQL schema history.
3. **UI foundation:** Token primitives, type/texture assets, accessible modal/nav, shell and empty/error states. Light/Dark/System, no styling duplication across features. Components present sorted, formatted view data; I/O lives in platform adapters. Favor feature-sized modules and single updates per interaction. Use TypeScript strict/noUncheckedIndexedAccess, Kotlin explicit serialization names at wire boundaries, Swift value types for DTOs and `@MainActor` UI models. UTC in data, seconds on screen.
4. **Feature order:** Explorer + detail → scale → timer → custom editor and favorite states → import/export and settings. Execute on web, then native parity with the shared vectors. Avoid pulling web UX patterns into system file picker, Back, notifications or Share sheet workflows.
5. **Reliability/release:** Run lint, unit, accessibility, device/background and persistence parity tests (doc 06). Verify Vercel preview, Android debug build, iOS unsigned package and signed export (signed only with operator-supplied identities). Document OS versions and screenshot each quality gate. Never claim TestFlight availability from archive creation alone.
