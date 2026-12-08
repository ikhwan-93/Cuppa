# Android Phase 2, Plan A — Scaffold and pure core

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A buildable Android project whose pure domain logic — wire models, tenths, formatting, dose scaling and the brew timer — reproduces the web app's numbers exactly, proven against the shared fixtures.

**Architecture:** `android/` is the Gradle root with a single `:app` module. All core logic is plain Kotlin with no Android imports, so it runs in JVM unit tests without a device. The bundled catalog reaches the app through a cacheable generated-assets task; the shared fixtures reach the tests through a generated test-resources directory. This plan adds no UI beyond a placeholder activity, no Room entities and no service — those are later plans.

**Tech Stack:** Kotlin 2.2.21, Android Gradle Plugin 8.13.2, Gradle 8.13, JDK toolchain 17, kotlinx.serialization 1.9.0, JUnit 4.13.2. KSP 2.3.4 and Room 2.8.3 are declared and resolved now so their versions are proven, but no processor runs until a later plan.

**Spec:** `docs/04-ANDROID-SPEC.md` (toolchain, package layout, catalog task, verification commands), `docs/02-DATA-SCHEMA.md` (Kotlin JSON DTOs and serialization settings), `docs/00-ARCHITECTURE.md` (integer-tenths and timer rules), `shared/fixtures/*.json` (the parity contract).

## Global Constraints

- `android/` is the Gradle root. `namespace` and `applicationId` are `com.cuppa.coffee`; `minSdk 24`, `compileSdk 36`, `targetSdk 36`; `versionCode 1`, `versionName "1.0.0"`.
- Gradle Wrapper **8.13**; JDK/toolchain **17**; Java and Kotlin JVM target **17**.
- AGP **8.13.2**; `org.jetbrains.kotlin.android`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization` all **2.2.21**; `com.google.devtools.ksp` **2.3.4**; `androidx.room` **2.8.3**.
- Plugin management repositories: `google()`, `mavenCentral()`, `gradlePluginPortal()`. Dependency resolution uses only `google()` and `mavenCentral()` with `FAIL_ON_PROJECT_REPOS`.
- Exact versions only. No dynamic versions, no `latest`. Check in the wrapper and the lockfile.
- Compose build feature enabled; the Kotlin Compose plugin supplies the compiler, so no `kotlinCompilerExtensionVersion`.
- Core library desugaring enabled, pinned to `com.android.tools:desugar_jdk_libs:2.1.5`.
- `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`.
- The dependency block is copied verbatim from `docs/04-ANDROID-SPEC.md`, including the Compose BOM `androidx.compose:compose-bom:2025.10.01`.
- Kotlinx serialization: `encodeDefaults=false`, `explicitNulls=false`, `isLenient=false`, `ignoreUnknownKeys=false`, `coerceInputValues=false`, `allowSpecialFloatingPointValues=false`. Preserve by encoding the validated DTO, never a polymorphic subclass.
- All quantity arithmetic is integer tenths. The scale factor is never rounded and displayed values are never fed back into a calculation.
- No API routes, server actions, env vars, service worker, runtime network or telemetry in the app.
- Every production change is preceded by a test that failed first. A fix without a failing test is not verified.
- **Working directories:** every `.\gradlew.bat` command runs with `android/` as the working directory. Every `git` command runs from the repository root.
- Commits stay small and frequent. Never stage `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`; it is unrelated untracked work.

## Review Focus

Five inputs the spec implies but that no ordinary task test would catch, most likely to bite first:

1. **A quantity carrying two decimal digits** (`18.55`) must be refused, not rounded to `18.6`. Rounding here silently corrupts every scaled figure downstream. Test added in Task 3.
2. **`roundDiv` at the top of the pour-over dose bounds** must not overflow. `baseTenths * doseTenths` with a 1000-tenth dose and a large base water reaches the edge of `Int`; a wrapped result would be a negative gram figure on screen. Test added in Task 4.
3. **A dose outside the category bounds** must throw rather than clamp. A clamped dose shows numbers the recipe never had. Test added in Task 4.
4. **A monotonic reading earlier than the anchor** (clock moved backwards, or a restored anchor from the future) must not produce negative elapsed time or a spurious cue. Test added in Task 5.
5. **A snapshot whose boot count does not match the current boot** must fall back to the wall clock rather than trusting the monotonic anchor. Trusting it after a reboot would freeze the brew at its saved elapsed time. Test added in Task 5.

## Follow-on plans

Doc 04 describes a whole app, so it is split into plans that each ship working software. This is plan A of seven.

| Plan | Deliverable |
| --- | --- |
| **A (this one)** | Buildable project; wire models, tenths, formatting, scaling and timer proven against the shared fixtures |
| B | Validation, catalog seed and backup merge, proven against `validation.json` and `backup.json` |
| C | Room storage, DataStore settings and session, repository, and SAF import/export |
| D | Design system, fonts, theme, navigation shell, and the read-only Explore / Recipe / Library / Settings screens |
| E | Custom recipe editor, favourites, sorting and draft retention |
| F | Brew clock controller, foreground service, notification, cue audio and haptics |
| G | Release gates: lint, unit, assemble, connected tests on API 24 and 36, TalkBack, rotation, process death |

## Task 1: Gradle scaffold, catalog assets and fixture resources

**Files:**
- Create: `android/settings.gradle.kts`
- Create: `android/build.gradle.kts`
- Create: `android/gradle.properties`
- Create: `android/local.properties` (gitignored, machine-local)
- Create: `android/app/build.gradle.kts`
- Create: `android/app/src/main/AndroidManifest.xml`
- Create: `android/app/src/main/res/values/strings.xml`
- Create: `android/app/src/main/java/com/cuppa/coffee/CuppaApplication.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/MainActivity.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/ScaffoldTest.kt`
- Generated: `android/gradlew`, `android/gradlew.bat`, `android/gradle/wrapper/gradle-wrapper.properties`, `android/gradle/wrapper/gradle-wrapper.jar`, `android/app/gradle.lockfile`

**Interfaces:**
- Consumes: nothing. This is the first task.
- Produces: a Gradle root at `android/` whose unit tests can read `shared/recipes.json` and `shared/fixtures/*.json` from the test classpath as `/recipes.json`, `/scaling.json`, `/timer.json`, `/validation.json`, `/backup.json`; an `:app` debug APK whose `assets/recipes.json` is the repository catalog and which contains none of the fixture files; and the commands `.\gradlew.bat :app:testDebugUnitTest` and `.\gradlew.bat :app:assembleDebug`.

- [ ] **Step 1: Create the branch and confirm a clean starting point**

```powershell
git switch -c android-phase-2 main
git status --porcelain
```

Expected: the only line is `?? docs/superpowers/reports/2026-12-07-recipe-fidelity.md`. Leave it untracked for the whole plan.

- [ ] **Step 2: Write `android/settings.gradle.kts`**

```kotlin
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Cuppa"
include(":app")
```

- [ ] **Step 3: Generate the Gradle wrapper from the cached 8.13 distribution**

```powershell
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13\bin\gradle.bat" -p android wrapper --gradle-version 8.13 --distribution-type bin
```

Expected: `android/gradlew`, `android/gradlew.bat` and `android/gradle/wrapper/gradle-wrapper.jar` appear. No distribution download should occur; the cached copy is reused.

- [ ] **Step 4: Write `android/build.gradle.kts`**

Declare the plugin versions with `apply false`, exactly as Global Constraints pins them, and turn on dependency locking for every subproject:

```kotlin
plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.21" apply false
    id("com.google.devtools.ksp") version "2.3.4" apply false
}

subprojects { dependencyLocking { lockAllConfigurations() } }
```

- [ ] **Step 5: Write `android/gradle.properties`**

```
org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8
org.gradle.parallel=true
org.gradle.caching=true
android.useAndroidX=true
android.nonTransitiveRClass=true
kotlin.code.style=official
```

- [ ] **Step 6: Write `android/local.properties`**

`sdk.dir=C\:\\Users\\Ikhwan\\AppData\\Local\\Android\\Sdk`

This file is gitignored and machine-local. It is required because the harness shell does not inherit the user-level `ANDROID_HOME` set during toolchain preparation.

- [ ] **Step 7: Write `android/app/build.gradle.kts` without the generated-source tasks**

Apply `com.android.application`, `org.jetbrains.kotlin.android`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization` and `com.google.devtools.ksp`. KSP is applied now so its pinned version is proven against AGP 8.13.2 and Kotlin 2.2.21; no processor runs in this plan.

`android { }` must set: `namespace`, `compileSdk = 36`, the `defaultConfig` block from Global Constraints, `buildFeatures { compose = true }`, `compileOptions` with `isCoreLibraryDesugaringEnabled = true` plus `sourceCompatibility`/`targetCompatibility` of `JavaVersion.VERSION_17`, and a top-level `kotlin { jvmToolchain(17) }`.

The `dependencies { }` block is copied verbatim from `docs/04-ANDROID-SPEC.md`, plus `coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")`.

Do not add the `room { schemaDirectory(...) }` block. Doc 04 asks for it but does not list the `androidx.room` Gradle plugin among the plugins it applies, so the DSL would not resolve. That inconsistency is recorded for plan C to settle.

- [ ] **Step 8: Write the manifest and strings**

`AndroidManifest.xml` declares `android:name=".CuppaApplication"` and one activity `.MainActivity` with `android:exported="true"` and a `LAUNCHER` intent filter. No permissions are declared in this plan.

`strings.xml` contains `<string name="app_name">Cuppa</string>`.

- [ ] **Step 9: Write the placeholder application and activity**

`CuppaApplication.kt` is an empty `Application` subclass. `MainActivity.kt` is a `ComponentActivity` that calls `enableEdgeToEdge()` and sets a `Text` reading `R.string.app_name`. Plan D replaces this body; it exists so the APK is installable and later instrumentation has a launch target.

- [ ] **Step 10: Write the failing test**

`android/app/src/test/java/com/cuppa/coffee/ScaffoldTest.kt` asserts that each of `/recipes.json`, `/scaling.json`, `/timer.json`, `/validation.json` and `/backup.json` is non-null on the test classpath via `javaClass.getResource`, and that the text of `/recipes.json` contains `"schemaVersion"`.

- [ ] **Step 11: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Expected: FAIL. The module compiles, but every classpath assertion fails because no fixture or catalog resource has been wired into the test source set yet. If this run fails for any other reason — an unresolved dependency, a toolchain error — stop and report it rather than continuing; this is the run that proves every pinned version resolves.

- [ ] **Step 12: Register the catalog assets task**

In `android/app/build.gradle.kts`, define `CopyCatalogTask` as an `abstract class` extending `DefaultTask`, annotated `@CacheableTask`, exposing `@get:InputFile source: RegularFileProperty` and `@get:OutputDirectory outputDir: DirectoryProperty`. Its single `@TaskAction` copies the source file to `outputDir/recipes.json` and nothing else.

Register it per variant:

```kotlin
androidComponents {
    onVariants { variant ->
        val task = tasks.register<CopyCatalogTask>("copy${variant.name.replaceFirstChar(Char::uppercase)}Catalog") {
            source.set(rootProject.layout.projectDirectory.file("../shared/recipes.json"))
            outputDir.set(layout.buildDirectory.dir("generated/cuppaAssets/${variant.name}"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(task, CopyCatalogTask::outputDir)
    }
}
```

- [ ] **Step 13: Register the fixture test-resource task**

Register a `Copy` task named `copyTestFixtures` that takes `../shared/fixtures` filtered to `*.json` plus the single file `../shared/recipes.json`, writes them into `build/generated/cuppaTestResources`, and is added to the unit-test resources:

```kotlin
android.sourceSets.getByName("test").resources.srcDir(copyTestFixtures)
```

If the task-provider form does not carry the task dependency, use `srcDir(copyTestFixtures.map { it.destinationDir })` and add `tasks.withType<Test> { dependsOn(copyTestFixtures) }`.

- [ ] **Step 14: Run the build to make it pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Expected: BUILD SUCCESSFUL.

- [ ] **Step 15: Verify the toolchain and the packaged catalog**

```powershell
.\gradlew.bat -q javaToolchains
Add-Type -AssemblyName System.IO.Compression.FileSystem
$apk = [System.IO.Compression.ZipFile]::OpenRead("app\build\outputs\apk\debug\app-debug.apk")
$apk.Entries | Where-Object FullName -like '*recipes.json*' | Select-Object FullName, Length
$apk.Entries | Where-Object { $_.FullName -match '(scaling|timer|validation|backup)\.json$' } | Select-Object FullName
$apk.Dispose()
```

Expected: the toolchain list includes a 17; the first listing shows `assets/recipes.json`; the second listing is empty, proving the fixtures were not shipped with the app as doc 04 requires.

- [ ] **Step 16: Verify the assets task is cacheable**

Run `.\gradlew.bat :app:assembleDebug` a second time.

Expected: the catalog copy task reports `UP-TO-DATE` and no task re-runs.

- [ ] **Step 17: Generate the lockfile**

```powershell
.\gradlew.bat :app:dependencies --write-locks
```

Expected: `android/app/gradle.lockfile` appears. If AGP exposes a configuration that cannot be locked, exclude it explicitly in `dependencyLocking { }` and note the exclusion in the commit message rather than disabling locking.

- [ ] **Step 18: Commit**

```powershell
git add android docs/superpowers/plans/2026-12-07-android-core.md
git commit -m "feat(android): scaffold Gradle project with catalog assets and fixture resources"
```

## Task 2: Wire models, domain projection and JSON configuration

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/model/WireModels.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/model/Domain.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/model/CuppaJson.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/testing/Fixtures.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/model/WireModelsTest.kt`

**Interfaces:**
- Consumes: the test classpath resources from Task 1.
- Produces:
  - the enums, DTOs and value classes exactly as `docs/02-DATA-SCHEMA.md` specifies;
  - `val CuppaJson: Json`, configured per Global Constraints;
  - `sealed interface Recipe` with `PourOverRecipe` and `EspressoRecipe`, plus `sealed interface Stage` with `PourStage` and `ActionStage`;
  - `fun RecipeWire.toDomain(): Recipe`;
  - `CuratedRecipe` and `CustomRecipe` value classes;
  - the test helper `object Fixtures { fun text(name: String): String; val catalog: RecipeCatalog; fun recipe(id: String): RecipeWire; val FixtureJson: Json }`.

- [ ] **Step 1: Write the failing test**

`WireModelsTest.kt` covers:

- `Fixtures.catalog.schemaVersion == 1` and `Fixtures.catalog.recipes.size == 18`.
- The 18 decoded ids are distinct.
- Every decoded recipe maps to a domain `Recipe` through `toDomain()`.
- Decoding a JSON object carrying an unknown root key throws `SerializationException`, proving `ignoreUnknownKeys=false`.
- Encoding a `RecipeWire` whose optional fields are all null produces a string containing neither `"provenance"` nor `"createdAt"`, proving `explicitNulls=false` and `encodeDefaults=false`.
- A `StageWire` for an action stage decodes with `cumulativeWaterGrams == null`.
- `Fixtures.recipe("hoffmann-ultimate-v60")` returns the catalog record with that id.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*WireModelsTest'
```

Expected: FAIL, unresolved references to the model types and to `Fixtures`.

- [ ] **Step 3: Write `WireModels.kt`**

Copy the Kotlin DTO block from `docs/02-DATA-SCHEMA.md` verbatim: `Category`, `Temperature`, `Brewer`, `Grind`, `StageKind`, `ProvenanceKind`, `Source`, `Provenance`, `StageWire`, `MethodWire`, `RecipeWire`, `RecipeCatalog`, `Backup`, and the two `@JvmInline value class` wrappers with `internal constructor`.

`MethodWire` and `RecipeWire` stay wire-only supersets. Do not introduce a sealed `@Serializable` hierarchy for them.

- [ ] **Step 4: Write `CuppaJson.kt`**

A single `Json` instance with the six settings from Global Constraints. Every production decode and encode in the app uses it.

- [ ] **Step 5: Write `Domain.kt`**

```kotlin
sealed interface Recipe {
    val id: String
    val title: String
    val summary: String
    val temperature: Temperature
    val doseGrams: Double
    val preparation: List<String>
    val assembly: List<String>
}

data class PourOverRecipe(
    override val id: String, override val title: String, override val summary: String,
    override val temperature: Temperature, override val doseGrams: Double,
    override val preparation: List<String>, override val assembly: List<String>,
    val brewer: Brewer, val hotWaterGrams: Double, val iceGrams: Double?,
    val waterTempCelsius: Int, val grind: Grind, val durationSeconds: Int, val stages: List<Stage>
) : Recipe

data class EspressoRecipe(
    override val id: String, override val title: String, override val summary: String,
    override val temperature: Temperature, override val doseGrams: Double,
    override val preparation: List<String>, override val assembly: List<String>,
    val yieldGrams: Double, val waterTempCelsius: Int, val shotTargetSeconds: Int,
    val milkMl: Double?, val milkTempCelsius: Int?, val iceGrams: Double?,
    val condensedMilkGrams: Double?, val tonicMl: Double?, val dilutionWaterMl: Double?
) : Recipe
```

`Stage` is a sealed interface over `PourStage(atSeconds, label, instruction, cumulativeWaterGrams)` and `ActionStage(atSeconds, label, instruction)`.

`RecipeWire.toDomain()` reads `category` and returns the matching projection, throwing `IllegalStateException` when a field that projection requires is null. Document on the function that it must only be called on wire data that has already passed validation; plan B supplies that validation.

- [ ] **Step 6: Write `Fixtures.kt`**

A test-only helper that reads a classpath resource by name and decodes `recipes.json` with `CuppaJson`. `FixtureJson` is a separate `Json { ignoreUnknownKeys = true; explicitNulls = false }` used only for the fixture documents, because they carry `note` and `conventions` keys that no DTO models. Production wire data never uses `FixtureJson`.

- [ ] **Step 7: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*WireModelsTest'
```

Expected: PASS.

- [ ] **Step 8: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/model android/app/src/test
git commit -m "feat(android): add wire models, domain projection and strict JSON configuration"
```

## Task 3: Tenths, formatting and issues

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/model/Tenths.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/model/Format.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/model/Issues.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/model/TenthsTest.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/model/FormatTest.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/model/IssuesTest.kt`

**Interfaces:**
- Consumes: nothing from Task 2 beyond the package name.
- Produces: `fun toTenths(value: Double): Int`, `fun hasTenthsQuantum(value: Double): Boolean`, `fun formatTenths(tenths: Int): String`, `fun formatRatio(ratioTenths: Int): String`, `fun formatClock(milliseconds: Long): String`, `fun formatPercent(percent: Int): String`, `enum class IssueCode`, `data class Issue(path: String, code: IssueCode)`, `sealed interface Result<out T>` with `Ok` and `Fail`, and the helpers `ok`, `fail`, `issue`, `firstIssue`.

- [ ] **Step 1: Write the failing tests**

`TenthsTest.kt`:
- `toTenths(18.0) == 180`, `toTenths(0.1) == 1`, `toTenths(199.9) == 1999`.
- `toTenths(18.55)` throws, and `hasTenthsQuantum(18.55)` is false. **This is the Review Focus 1 test.**
- `toTenths(Double.NaN)` and `toTenths(Double.POSITIVE_INFINITY)` throw.
- `hasTenthsQuantum(18.5)` is true.

`FormatTest.kt`:
- `formatTenths(180) == "18"`, `formatTenths(185) == "18.5"`, `formatTenths(0) == "0"`, `formatTenths(-185) == "-18.5"`.
- `formatTenths(12345) == "1234.5"` — no thousands separator.
- `formatRatio(167) == "1:16.7"`, `formatRatio(150) == "1:15"`.
- `formatClock(0) == "00:00"`, `formatClock(210_000) == "03:30"`, `formatClock(-5) == "00:00"`, `formatClock(59_999) == "00:59"`.
- `formatPercent(40) == "40%"`.
- `formatTenths(Int.MIN_VALUE)` does not throw.

`IssuesTest.kt`:
- `ok(1)` is a success carrying 1; `fail(listOf(issue("/a", IssueCode.REQUIRED)))` carries exactly that issue.
- `firstIssue` returns the head, and null for an empty list.
- `IssueCode` has exactly the ten values the web app defines: `invalid_json`, `too_large`, `unsupported_version`, `invalid_field`, `required`, `out_of_range`, `duplicate_id`, `schedule_invalid`, `limit_exceeded`, `storage_failed`.

- [ ] **Step 2: Run them to verify they fail**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TenthsTest' --tests '*FormatTest' --tests '*IssuesTest'
```

Expected: FAIL, unresolved references.

- [ ] **Step 3: Write `Tenths.kt`**

`toTenths` rejects non-finite input, multiplies by ten, rounds, and throws `IllegalArgumentException` when the scaled value sits more than `1e-7` from an integer. `hasTenthsQuantum` is the same check returning a Boolean.

- [ ] **Step 4: Write `Format.kt`**

`formatTenths` renders at most one decimal and strips a `.0` fraction, never grouping thousands. `formatClock` floors to seconds and pads both fields to two digits with ASCII `:`.

- [ ] **Step 5: Write `Issues.kt`**

```kotlin
enum class IssueCode {
    INVALID_JSON, TOO_LARGE, UNSUPPORTED_VERSION, INVALID_FIELD, REQUIRED,
    OUT_OF_RANGE, DUPLICATE_ID, SCHEDULE_INVALID, LIMIT_EXCEEDED, STORAGE_FAILED
}
data class Issue(val path: String, val code: IssueCode)
sealed interface Result<out T> {
    data class Ok<T>(val value: T) : Result<T>
    data class Fail(val issues: List<Issue>) : Result<Nothing>
}
```

Core modules never leak raw JSON, URLs or exceptions; the UI maps codes to localised copy in a later plan.

- [ ] **Step 6: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TenthsTest' --tests '*FormatTest' --tests '*IssuesTest'
```

Expected: PASS.

- [ ] **Step 7: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/model android/app/src/test
git commit -m "feat(android): add integer-tenths conversion, display formatting and issue codes"
```

## Task 4: Dose scaling

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/scaling/Scale.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/scaling/ScaleTest.kt`

**Interfaces:**
- Consumes: `toTenths` from Task 3; `Recipe`, `Stage`, `Category`, `Temperature` from Task 2; `Fixtures` and `FixtureJson` from Task 2.
- Produces: `fun roundDiv(n: Int, d: Int): Int`, `val DOSE_BOUNDS_TENTHS: Map<Category, IntRange>`, `fun parseQuantity(text: String): Int?`, `data class ScaledStage`, `data class ScaledRecipe`, `fun scaleRecipe(recipe: Recipe, doseTenths: Int): ScaledRecipe`.

- [ ] **Step 1: Write the failing test**

`ScaleTest.kt` is driven by `shared/fixtures/scaling.json`, decoded into test-only DTOs with `FixtureJson`.

- `roundDiv` cases: every entry in the fixture's `roundDiv` array produces its `expected` value.
- `roundDiv(1, 0)` and `roundDiv(1, -2)` throw `IllegalArgumentException`.
- `roundDiv(2_000_000_000, 2)` and `roundDiv(Int.MAX_VALUE, 1)` both return the mathematically correct value rather than a negative one. **This is the Review Focus 2 test.**
- For every entry in the fixture's `cases` array: resolve the recipe from `recipeId` through `Fixtures.recipe(id)` or from the inline `recipe` object, map it with `toDomain()`, call `scaleRecipe(recipe, doseTenths)`, and assert every field present in that case's `expected` block. `tooSmall` is asserted in every case.
- `scaleRecipe` throws `IllegalArgumentException` for a dose of 49 tenths and 301 tenths on an espresso recipe, and for 49 and 1001 on a pour-over recipe. **This is the Review Focus 3 test.**
- `parseQuantity` accepts `"18"`, `"18.5"`, `"18,5"` and `" 18.5 "`, and returns null for `""`, `"18.55"`, `".5"`, `"18."`, `"1e2"` and `"-18"`.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ScaleTest'
```

Expected: FAIL, unresolved references.

- [ ] **Step 3: Write the arithmetic helpers in `Scale.kt`**

`roundDiv(n, d)` requires `n >= 0` and `d > 0` and computes `floor((2n + d) / (2d))`. Do the intermediate arithmetic in `Long` and check the result fits `Int` before returning, so the Review Focus 2 case cannot wrap.

`DOSE_BOUNDS_TENTHS` maps espresso to `50..300` and pour-over to `50..1000`.

`parseQuantity` matches `^([0-9]+)(?:[.,]([0-9]))?$` against the trimmed text.

- [ ] **Step 4: Write the scaled shapes and `scaleRecipe` in `Scale.kt`**

`ScaledStage` and `ScaledRecipe` mirror the web shapes: `ScaledStage` carries `atSeconds`, `kind`, `label`, `instruction`, and for pour stages `cumulativeTenths` and `incrementTenths`; `ScaledRecipe` carries the nullable quantity fields, `ratioTenths`, `secondaryRatioTenths`, `iceSharePercent` and `tooSmall`.

`scaleRecipe` ports `web/src/core/scale.ts` exactly, including these rules the fixtures depend on:

- Pour-over: scale hot water, then ice, then each stage's cumulative water; `totalWaterTenths` is hot plus ice; `tooSmall` becomes true when hot water, ice or any stage increment scales to zero or below the previous cumulative.
- `ratioTenths` is computed from the **unrounded base** quantities: `roundDiv(10 * (baseHot + baseIce), baseDose)`.
- Iced pour-over only: `secondaryRatioTenths = roundDiv(10 * baseHot, baseDose)` and `iceSharePercent = roundDiv(100 * baseIce, baseHot + baseIce)`.
- Espresso: scale yield, then each present optional quantity among milk, ice, condensed milk, tonic and dilution water; `shotTargetSeconds` and `milkTempCelsius` are copied unscaled; `tooSmall` becomes true when yield or any present optional quantity scales to zero.
- Espresso `ratioTenths = roundDiv(10 * baseYield, baseDose)`.

- [ ] **Step 5: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ScaleTest'
```

Expected: PASS, including all five fixture cases and all six `roundDiv` vectors.

- [ ] **Step 6: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/scaling android/app/src/test
git commit -m "feat(android): add dose scaling proven against the shared scaling fixtures"
```

## Task 5: Timer reducer and session snapshot

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/core/timer/Timer.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/core/timer/SessionSnapshot.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/timer/TimerTest.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/core/timer/SessionSnapshotTest.kt`

**Interfaces:**
- Consumes: `Recipe` and `RecipeWire` from Task 2; `CuppaJson` from Task 2; `Fixtures` and `FixtureJson` from Task 2.
- Produces:
  - `enum class TimerStatus`, `data class TimerState`, `data class TimerContext`, `enum class CueKind`, `data class CueEvent`, `sealed interface TimerAction`, `data class ReduceResult`;
  - `fun initialTimerState(): TimerState`, `fun displayedSeconds(elapsedMs: Long): Long`, `fun timerBoundaries(recipe: Recipe): TimerContext`, `fun reduceTimer(state: TimerState, action: TimerAction, context: TimerContext): ReduceResult`, `fun reconcileTimer(state: TimerState, nowMonoMs: Long, context: TimerContext): ReduceResult`;
  - `enum class SnapshotState`, `data class AnchorContext`, `data class SessionSnapshot`, `data class CreateSnapshotInput`, `data class RestoreClock`, `sealed interface RestoreResult`;
  - `fun createSessionSnapshot(input: CreateSnapshotInput): SessionSnapshot?` and `fun restoreSessionSnapshot(text: String, context: TimerContext, clock: RestoreClock): RestoreResult`.

- [ ] **Step 1: Write the failing timer test**

`TimerTest.kt` is driven by `shared/fixtures/timer.json`.

- For the fixture's `pourOver` context: starting at monotonic 0 and ticking at each boundary delivers exactly one cue per boundary, each `STAGE` until `finishIndex`, then one `FINISH` at `finishIndex`; the state reaches `FINISHED` and `elapsedMs` never exceeds `durationMs`.
- For the fixture's `espresso` context: a tick at 28 000 ms delivers one `FINISH` cue and the state becomes `FINISHED`.
- For the fixture's `boundary` vector: a tick at 44 999 ms delivers no cue and leaves `lastCueIndex` at 0; a tick at 45 000 ms delivers one `STAGE` cue with `boundaryIndex == 1`.
- `timerBoundaries` on a decoded catalog pour-over recipe returns `boundariesMs` equal to that recipe's stage `atSeconds` times 1000 and `finishIndex` equal to its stage count; on an espresso recipe it returns `boundariesMs == listOf(0L)` and `finishIndex == 1`.
- A tick whose `nowMonoMs` is earlier than `startMonoMs` yields `elapsedMs == 0`, no cue, and leaves the state running. **This is the Review Focus 4 test.**
- `displayedSeconds(59_999) == 59L` and `displayedSeconds(-1) == 0L`.
- `reset` from any state returns `initialTimerState()`.
- `pause` then `resume` across a boundary delivers no cue for a boundary crossed while paused.

- [ ] **Step 2: Write the failing snapshot test**

`SessionSnapshotTest.kt`:

- `createSessionSnapshot` returns null for an idle state.
- A running state produces a snapshot with `runningAnchorMonotonicMs == nowMonoMs` and `anchorContext == AnchorContext(platform = "android", bootCount = <input>)`.
- A paused state produces a snapshot with no anchor and no anchor context.
- Restoring a running snapshot whose `bootCount` matches the clock adds `clock.monoMs - runningAnchorMonotonicMs` to `elapsedMsAtSave`.
- Restoring a running snapshot whose `bootCount` differs falls back to `clock.wallEpochMs - savedWallEpochMs`. **This is the Review Focus 5 test.**
- Restoring never returns cues and never lowers `lastCueIndex` below the boundary the restored elapsed time has already passed.
- A snapshot with `version == 2` restores as `RestoreResult.Invalid`.
- A snapshot whose JSON is malformed, or that carries an unknown key, restores as `RestoreResult.Invalid`.

- [ ] **Step 3: Run them to verify they fail**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TimerTest' --tests '*SessionSnapshotTest'
```

Expected: FAIL, unresolved references.

- [ ] **Step 4: Write `Timer.kt`**

```kotlin
enum class TimerStatus { IDLE, RUNNING, PAUSED, FINISHED }
data class TimerState(
    val status: TimerStatus, val sessionId: String?, val accumulatedMs: Long,
    val startMonoMs: Long?, val elapsedMs: Long, val stageIndex: Int, val lastCueIndex: Int
)
data class TimerContext(val durationMs: Long, val boundariesMs: List<Long>, val finishIndex: Int)
enum class CueKind { STAGE, FINISH }
data class CueEvent(val kind: CueKind, val boundaryIndex: Int)
sealed interface TimerAction {
    data class Start(val sessionId: String, val nowMonoMs: Long) : TimerAction
    data class Pause(val nowMonoMs: Long) : TimerAction
    data class Resume(val nowMonoMs: Long) : TimerAction
    data class Tick(val nowMonoMs: Long) : TimerAction
    data class FinishEarly(val nowMonoMs: Long) : TimerAction
    data object Reset : TimerAction
}
data class ReduceResult(val state: TimerState, val cues: List<CueEvent>)
```

Port `web/src/core/timer.ts` exactly. The rules the fixtures and doc 04 depend on:

- Reconciliation always runs before an action is handled.
- `tick` is the only action that may deliver a cue, and it delivers at most the latest newly crossed boundary.
- `pause`, `resume` and `finishEarly` reconcile without delivering.
- Elapsed time is clamped to `durationMs`, and a delta is never negative.
- A boundary is crossed at exactly its millisecond, not one millisecond before.
- `stageIndex` is capped at `boundariesMs.size - 1`.
- On finishing, `startMonoMs` becomes null and `accumulatedMs` becomes the final elapsed time.

- [ ] **Step 5: Write `SessionSnapshot.kt`**

```kotlin
enum class SnapshotState { RUNNING, PAUSED, FINISHED }
@Serializable data class AnchorContext(val platform: String, val bootCount: Int)
@Serializable data class SessionSnapshot(
    val version: Int = 1, val sessionId: String, val state: SnapshotState,
    val recipe: RecipeWire, val doseTenths: Int, val elapsedMsAtSave: Long,
    val savedWallEpochMs: Long, val runningAnchorMonotonicMs: Long? = null,
    val anchorContext: AnchorContext? = null, val lastLogicalCueIndex: Int
)
data class CreateSnapshotInput(
    val state: TimerState, val recipe: Recipe, val doseTenths: Int,
    val nowMonoMs: Long, val nowWallEpochMs: Long, val bootCount: Int
)
data class RestoreClock(val monoMs: Long, val wallEpochMs: Long, val bootCount: Int)
sealed interface RestoreResult {
    data class Restored(val state: TimerState) : RestoreResult
    data object Invalid : RestoreResult
}
```

The recipe is stored as the validated `RecipeWire`, per doc 02's rule to preserve by encoding the validated DTO. `createSessionSnapshot` converts the domain `Recipe` back to wire before storing.

`restoreSessionSnapshot` decodes with `CuppaJson`, rejects `version != 1`, and returns `RestoreResult.Invalid` on any `SerializationException`. There is no Kotlin analogue of the web `isSessionSnapshot` guard, because kotlinx.serialization already enforces the shape; `ignoreUnknownKeys=false` means an unknown key is rejected, which is stricter than the web guard's tolerance and matches doc 02.

Restore never returns cues: crossed boundaries are marked handled, so recovery never plays catch-up. This is a deliberate simplification of the web shape, which returns an always-empty cue list.

`RestoreClock` supplies the values doc 04 describes: the monotonic reading from `SystemClock.elapsedRealtime()`, the wall clock, and the boot identifier. The platform code that reads `Settings.Global.BOOT_COUNT` arrives in plan F; this task only takes the value as input.

- [ ] **Step 6: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*TimerTest' --tests '*SessionSnapshotTest'
```

Expected: PASS.

- [ ] **Step 7: Run the full verification command from doc 04**

```powershell
.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

Expected: BUILD SUCCESSFUL. Lint may report warnings; it must not report errors.

- [ ] **Step 8: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/core/timer android/app/src/test
git commit -m "feat(android): add timer reducer and session snapshot proven against the shared timer fixtures"
```

## Definition of done

- `.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug` succeeds from `android/`.
- Every vector in `shared/fixtures/scaling.json` and `shared/fixtures/timer.json` is asserted by a passing test.
- The debug APK contains `assets/recipes.json` identical to `shared/recipes.json`, and contains none of the four fixture files.
- The five Review Focus tests exist and pass.
- No file outside `android/` and this plan document has been changed.
