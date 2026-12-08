# Android Phase 2, Plan C — Local storage: Room, DataStore, SAF and the catalog seed

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The app stores the user's own recipes, favourites and settings on the device, loads and validates its bundled catalog off the main thread, and reads and writes backup files through the Storage Access Framework — all with a revision that every write checks.

**Architecture:** Room owns the library (`cuppa.db`, version 1) with the exact schema doc 04 specifies; a repository is the only writer and wraps every mutation in `withTransaction`, checks the revision it was given, and bumps the stored revision only when something actually changed. DataStore owns two separate preference files: `cuppa_settings` for theme/sound/haptics/background cues, and `cuppa_session` for the brew snapshot, which only the application `BrewController` writes. The catalog is read from `assets/recipes.json`, validated with Plan B's `validateCatalogSeed` off the main thread, and memoized. File transfer goes through `ContentResolver` streams, but the byte cap and the write-then-close rule live in pure helpers that JVM unit tests cover.

**Tech Stack:** Kotlin 2.2.21, Room 2.8.3 (runtime, ktx, compiler via KSP, testing in androidTest), DataStore Preferences 1.1.7, kotlinx.serialization 1.9.0, kotlinx-coroutines 1.10.2 (android + test), JUnit 4.13.2, androidx.test runner 1.7.0 / ext-junit 1.3.0. No new dependency beyond doc 04's block; this plan adds the `androidx.room` **Gradle plugin** at the pinned 2.8.3 and nothing else.

**Spec:** `docs/04-ANDROID-SPEC.md` (toolchain, dependency block, package layout, "Room and local storage", catalog load, SAF rules, verification), `docs/02-DATA-SCHEMA.md` (custom record shape, backup format, limits), `docs/00-ARCHITECTURE.md`, `shared/recipes.json` (the seed), `shared/fixtures/backup.json` (merge vectors already covered by Plan B).

## Global Constraints

- `android/` is the Gradle root. `namespace` and `applicationId` are `com.cuppa.coffee`; `minSdk 24`, `compileSdk 36`, `targetSdk 36`; `versionCode 1`, `versionName "1.0.0"`.
- Gradle Wrapper **8.13**; JDK/toolchain **17**; Java and Kotlin JVM target **17**.
- AGP **8.13.2**; `org.jetbrains.kotlin.android`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization` all **2.2.21**; `com.google.devtools.ksp` **2.3.4**; `androidx.room` **2.8.3**; desugaring `com.android.tools:desugar_jdk_libs:2.1.5` already wired.
- Plugin management repositories: `google()`, `mavenCentral()`, `gradlePluginPortal()`. Dependency resolution uses only `google()` and `mavenCentral()` with `FAIL_ON_PROJECT_REPOS`.
- Exact versions only. No dynamic versions, no `latest`. Check in the wrapper and the lockfile.
- **This plan adds no library.** It adds the `androidx.room` Gradle plugin at 2.8.3 (doc 04 pins it) and regenerates `app/gradle.lockfile`. If a step seems to need anything else, stop and report it.
- Room: database `cuppa.db`, version **1**, `exportSchema = true`, WAL where supported. **No** `fallbackToDestructiveMigration`, no silent database replacement.
- Kotlinx serialization: the six doc 02 settings, preserved by encoding the validated DTO through `CuppaJson` and never a polymorphic subclass.
- All quantity arithmetic is integer tenths; displayed values are never fed back into a calculation.
- No API routes, server actions, env vars, service worker, runtime network or telemetry in the app.
- Every production change is preceded by a test that failed first. A fix without a failing test is not verified.
- **Working directories:** every `.\gradlew.bat` command runs with `android/` as the working directory. Every `git` command runs from the repository root.
- Work continues on branch `android-phase-2`. Commits stay small and frequent. Never stage `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`; it is unrelated untracked work.
- Lint must report no errors. `lintAnalyzeDebug` does not track `local.properties`, so after editing that file force the analysis with `.\gradlew.bat :app:lintAnalyzeDebug --rerun`.
- Instrumented tests need a booted device. The AVD `Cuppa_API_24` exists and boots; if `$env:ANDROID_HOME` is empty in the shell, set it to `C:\Users\Ikhwan\AppData\Local\Android\Sdk` before running `adb` or the emulator.

## Review Focus

Five inputs the spec implies but that no fixture vector exercises, most likely to bite first:

1. **A row whose `recipe_json` disagrees with its SQL columns.** `recipe_json` is the canonical record and the columns duplicate `id`, `created_at` and `updated_at`; a hand-edited or corrupted row must not be silently trusted. Reads must refuse it and writes must be disabled for the whole library — never delete the row. Test added in Task 2.
2. **A read while a merge is being applied.** Recipes, favourite ids and the revision must come from one transaction; a screen that reads them separately can show a revision that does not match its rows. Test added in Task 2.
3. **A merge preview applied after another writer bumped the revision.** The apply must refuse rather than overwrite the newer state; the user re-previews. Test added in Task 3.
4. **An import stream that never ends, or whose reported size lies.** The read must stop at `MAX_BACKUP_BYTES + 1` bytes and refuse with `TOO_LARGE`, without trusting the MIME type or the reported length. Test added in Task 5.
5. **A favourite naming a bundled catalog record.** There is no foreign key, so the row must survive a catalog change and must never be dropped on read; only an explicit unfavourite removes it. Test added in Task 2.

## Scope note

This plan delivers `data/{room,repository,catalog,preferences,backup}/`. Deliberately **not** here, because each has a later consumer:

- `upsertCustom`, `deleteCustom` and `toggleFavorite` **as editor/library actions** — plan E drives them through this plan's repository.
- The `BrewController`, the snapshot write policy and every service — plan F; this plan only provides `SessionStore`.
- Theme application, settings screens and the transfer UI — plan D/E; this plan provides the stores and the transfer functions.
- The storage-reset **confirmation UI** — plan E; this plan provides `resetLibrary()` and nothing that calls it without confirmation.

---

## Task 1: Room schema, database and the build wiring it needs

**Files:**
- Modify: `android/build.gradle.kts`
- Modify: `android/app/build.gradle.kts`
- Modify: `android/app/src/main/AndroidManifest.xml`
- Create: `android/app/src/main/res/xml/data_extraction_rules.xml`
- Create: `android/app/src/main/res/xml/backup_rules.xml`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/room/CustomRecipeEntity.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/room/FavoriteEntity.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/room/LibraryMetaEntity.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/room/LibraryDao.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/room/CuppaDatabase.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/data/room/CuppaDatabaseTest.kt`

**Interfaces:**
- Consumes: nothing from Plan B.
- Produces:
  - `@Entity(tableName = "custom_recipes", indices = [Index(value = ["updated_at"])]) data class CustomRecipeEntity(@PrimaryKey @ColumnInfo(name = "id") val id: String, @ColumnInfo(name = "created_at") val createdAt: String, @ColumnInfo(name = "updated_at") val updatedAt: String, @ColumnInfo(name = "recipe_json") val recipeJson: String)`.
  - `@Entity(tableName = "favorites") data class FavoriteEntity(@PrimaryKey @ColumnInfo(name = "recipe_id") val recipeId: String)`.
  - `@Entity(tableName = "library_meta") data class LibraryMetaEntity(@PrimaryKey @ColumnInfo(name = "id") val id: Int, @ColumnInfo(name = "revision") val revision: Long)`.
  - `interface LibraryDao` with the queries Task 2 and Task 3 name.
  - `abstract class CuppaDatabase : RoomDatabase()` with `abstract fun libraryDao(): LibraryDao`, `companion object { const val NAME = "cuppa.db"; fun build(context: Context): CuppaDatabase }`.

- [ ] **Step 1: Write the failing test**

`CuppaDatabaseTest.kt` (androidTest, `@RunWith(AndroidJUnit4::class)`) covers:

- `Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), CuppaDatabase::class.java).allowMainThreadQueries().build()` opens; `libraryDao().revision()` returns `0`.
- The `library_meta` singleton exists with `id = 1`: `libraryDao().metaRows()` returns exactly one row and it is `LibraryMetaEntity(1, 0)`.
- Inserting `CustomRecipeEntity("custom-…", "2026-01-01T00:00:00.000Z", "2026-02-01T00:00:00.000Z", "{}")` and reading it back returns an equal row; two rows with different `updated_at` come back ordered `updated_at DESC, id ASC`.
- A `FavoriteEntity("latte")` round-trips, and inserting the same id twice replaces rather than duplicating (`favoriteIds()` has size 1).
- The database class is annotated `@Database(entities = [CustomRecipeEntity::class, FavoriteEntity::class, LibraryMetaEntity::class], version = 1, exportSchema = true)` — assert both values through `CuppaDatabase::class.java.getAnnotation(Database::class.java)`.
- The generated schema file exists: assert `File("../app/schemas/com.cuppa.coffee.data.room.CuppaDatabase/1.json")` or the module-relative `schemas/...` path resolves from the instrumentation's working directory, and that it contains the three table names.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*CuppaDatabaseTest' --console=plain
```

Expected: FAIL — unresolved references `CustomRecipeEntity`, `LibraryDao`, `CuppaDatabase`.

- [ ] **Step 3: Add the Room Gradle plugin and the schema directory**

`android/build.gradle.kts` gains `id("androidx.room") version "2.8.3" apply false`. `android/app/build.gradle.kts` gains `id("androidx.room")` in `plugins` and, inside `android { }`:

```kotlin
room {
    schemaDirectory("$projectDir/schemas")
}
```

- [ ] **Step 4: Declare the entities, the DAO and the database**

`LibraryDao` exposes exactly these, and nothing else:

```kotlin
@Query("SELECT * FROM custom_recipes ORDER BY updated_at DESC, id ASC")
fun observeRecipes(): Flow<List<CustomRecipeEntity>>

@Query("SELECT recipe_id FROM favorites ORDER BY recipe_id ASC")
fun observeFavoriteIds(): Flow<List<String>>

@Query("SELECT * FROM custom_recipes ORDER BY updated_at DESC, id ASC")
suspend fun recipes(): List<CustomRecipeEntity>

@Query("SELECT recipe_id FROM favorites ORDER BY recipe_id ASC")
suspend fun favoriteIds(): List<String>

@Query("SELECT revision FROM library_meta WHERE id = 1")
suspend fun revision(): Long

@Query("SELECT * FROM library_meta")
suspend fun metaRows(): List<LibraryMetaEntity>

@Insert(onConflict = OnConflictStrategy.REPLACE)
suspend fun upsertRecipes(rows: List<CustomRecipeEntity>)

@Query("DELETE FROM custom_recipes WHERE id = :id")
suspend fun deleteRecipe(id: String)

@Insert(onConflict = OnConflictStrategy.REPLACE)
suspend fun upsertFavorites(rows: List<FavoriteEntity>)

@Query("DELETE FROM favorites WHERE recipe_id = :id")
suspend fun deleteFavorite(id: String)

@Query("UPDATE library_meta SET revision = :revision WHERE id = 1")
suspend fun setRevision(revision: Long)
```

`CuppaDatabase` is `@Database(entities = [CustomRecipeEntity::class, FavoriteEntity::class, LibraryMetaEntity::class], version = 1, exportSchema = true)`. Its `build(context)` uses `Room.databaseBuilder(context, CuppaDatabase::class.java, NAME)` with **no** `fallbackToDestructiveMigration`, and adds a `Callback` whose `onCreate` runs `db.execSQL("INSERT INTO library_meta (id, revision) VALUES (1, 0)")`.

- [ ] **Step 5: Add the backup exclusion rules and point the manifest at them**

`res/xml/data_extraction_rules.xml` and `res/xml/backup_rules.xml` exclude `database`, `sharedpref` and the `datastore` file directory from cloud backup and device transfer. The manifest keeps `android:allowBackup="false"` and adds `android:dataExtractionRules="@xml/data_extraction_rules"` and `android:fullBackupContent="@xml/backup_rules"`.

- [ ] **Step 6: Regenerate the lockfile and run the tests**

```powershell
.\gradlew.bat :app:dependencies --write-locks --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*CuppaDatabaseTest' --console=plain
```

Expected: PASS, and `app/schemas/com.cuppa.coffee.data.room.CuppaDatabase/1.json` exists.

- [ ] **Step 7: Commit**

```powershell
git add android/build.gradle.kts android/app/build.gradle.kts android/app/src/main android/app/src/androidTest android/app/gradle.lockfile android/app/schemas
git commit -m "feat(android): add the Room library schema and database"
```

## Task 2: Entity mapping and the read paths

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/data/room/RoomMapping.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/repository/LibrarySnapshot.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/repository/LibraryRepository.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/data/repository/LibraryReadTest.kt`

**Interfaces:**
- Consumes: `CustomRecipeEntity`, `FavoriteEntity`, `LibraryMetaEntity`, `LibraryDao`, `CuppaDatabase` from Task 1; `CustomRecipe`, `RecipeWire`, `CuppaJson`, `Result`, `Issue`, `IssueCode`, `ok`, `fail`, `issue` from Plan A; `validateCustomRecipe` is **not** used here.
- Produces:
  - `fun CustomRecipeEntity.toCustomRecipe(): Result<CustomRecipe>` — decodes `recipeJson` with `CuppaJson.decodeFromString(RecipeWire.serializer(), recipeJson)` inside a `try` that maps any throw to `fail(listOf(issue("/recipes/$id", IssueCode.STORAGE_FAILED)))`, and returns the same failure when the decoded `id`, `createdAt` or `updatedAt` differ from the columns.
  - `fun CustomRecipe.toEntity(): CustomRecipeEntity` — encodes `wire` with `CuppaJson.encodeToString(RecipeWire.serializer(), wire)` and copies `id`, `createdAt`, `updatedAt` from the wire.
  - `data class LibrarySnapshot(val revision: Long, val recipes: List<CustomRecipe>, val favoriteIds: List<String>, val unreadableIds: List<String>)`.
  - `interface LibraryRepository { fun observeLibrary(): Flow<LibrarySnapshot>; suspend fun readLibrary(): Result<LibrarySnapshot> }` and `class RoomLibraryRepository(database: CuppaDatabase, scope: CoroutineScope) : LibraryRepository`.

- [ ] **Step 1: Write the failing test**

`LibraryReadTest.kt` (androidTest) builds an in-memory `CuppaDatabase` and covers:

- A library with two valid custom records and two favourites reads back as `Ok` with `revision == 0`, the recipes in `updated_at DESC, id ASC` order, and `favoriteIds` sorted ascending.
- `observeLibrary()` emits the same snapshot, and emits again after a favourite is inserted.
- **Review Focus 1:** a row whose `recipe_json` says `id = "custom-…a"` while the column says `id = "custom-…b"` makes `readLibrary()` return `Fail` containing `Issue("/recipes/custom-…b", IssueCode.STORAGE_FAILED)`; the row is still present afterwards (`recipes()` still returns it) and `observeLibrary()` reports the id in `unreadableIds`.
- **Review Focus 1:** a row whose `recipe_json` is not valid JSON produces the same `STORAGE_FAILED` failure and is not deleted.
- **Review Focus 2:** `observeLibrary()` never emits a snapshot whose `revision` disagrees with its rows — assert that every emission's `revision` equals the revision read in the same emission's transaction by writing a revision bump and a row insert inside one `withTransaction` and collecting two emissions.
- **Review Focus 5:** a favourite naming a curated id (`"latte"`) survives a `readLibrary()` with no custom recipes and appears in `favoriteIds`; it is not dropped.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*LibraryReadTest' --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the mapping and the repository read paths**

`observeLibrary()` must never emit a torn snapshot, so it does **not** combine the three DAO flows into one value. It is:

```kotlin
override fun observeLibrary(): Flow<LibrarySnapshot> =
    combine(dao.observeRecipes(), dao.observeFavoriteIds()) { _, _ -> Unit }
        .map { readSnapshot() }
        .distinctUntilChanged()
```

Every emission is one full read inside `database.withTransaction { }`, so the revision, the rows and the favourites in any emission always come from the same committed state. A revision-only change cannot happen in this app — every revision bump accompanies a row change — so the two row flows are a complete trigger.

`readSnapshot()` maps every row; a row that fails to map goes into `unreadableIds` and is **not** deleted. `readLibrary()` is `readSnapshot()` plus `fail(...)` with one `Issue("/recipes/<id>", IssueCode.STORAGE_FAILED)` per unreadable row.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*LibraryReadTest' --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/data android/app/src/androidTest
git commit -m "feat(android): add library entity mapping and read paths"
```

## Task 3: Repository writes, the revision and the merge apply

**Files:**
- Modify: `android/app/src/main/java/com/cuppa/coffee/data/repository/LibraryRepository.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/repository/LibraryWrites.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/data/repository/LibraryWriteTest.kt`

**Interfaces:**
- Consumes: everything from Task 2; `prepareImport`, `ImportPreview`, `LibraryRecord`, `emptyLibrary` from Plan B's `core/backup/`; `Backup`, `CustomRecipe` from Plan A; `MAX_CUSTOM_RECIPES`, `MAX_FAVORITE_IDS` from Plan B's `Limits.kt`.
- Produces, added to `LibraryRepository`:
  - `suspend fun upsertCustom(recipe: CustomRecipe, expectedRevision: Long): Result<Long>` — returns the new revision.
  - `suspend fun deleteCustom(id: String, expectedRevision: Long): Result<Long>` — deletes the row **and** its favourite in one transaction.
  - `suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long): Result<Long>`.
  - `suspend fun applyImport(preview: ImportPreview, expectedRevision: Long): Result<Long>`.
  - `suspend fun resetLibrary(): Result<Long>` — the only destructive path, for a confirmed storage reset.
  - `class StaleRevisionException(val expected: Long, val actual: Long)` is **not** used; a stale revision is `fail(listOf(issue("/library_meta/revision", IssueCode.STORAGE_FAILED)))`.

- [ ] **Step 1: Write the failing test**

`LibraryWriteTest.kt` (androidTest) covers:

- `upsertCustom` of a new record returns `Ok(1)` and the row is readable; `upsertCustom` again with a newer `updatedAt` returns `Ok(2)` and replaces the row.
- `upsertCustom` with the same record and the same `updatedAt` returns `Ok(1)` — the revision does **not** move when nothing changed.
- `upsertCustom` with `expectedRevision = 0` after the stored revision is `2` returns `Fail` containing `Issue("/library_meta/revision", IssueCode.STORAGE_FAILED)` and writes nothing.
- **Review Focus 3:** `applyImport` with a preview computed against revision 1 and a stored revision of 2 returns `Fail` at `/library_meta/revision` and leaves every row unchanged.
- `deleteCustom` removes the row and its favourite in one transaction, and returns the new revision.
- `setFavorite("latte", true, …)` adds a curated favourite with no matching custom row; `setFavorite("latte", false, …)` removes it; repeating the same value does not bump the revision.
- `setFavorite` refuses an id that is neither a curated id nor an existing custom id: `Fail` containing `Issue("/favorites/$id", IssueCode.INVALID_FIELD)` — pass the curated id list into the repository constructor for this check.
- `applyImport` of the Plan B merge preview for "adds missing custom ids" writes the incoming record and returns `Ok(1)`.
- `applyImport` whose merged recipes would exceed `MAX_CUSTOM_RECIPES` returns `Fail` at `/recipes` `LIMIT_EXCEEDED` and writes nothing.
- **Import atomicity:** `applyImport` of a preview whose `merged.favoriteIds` contains an id that is neither a curated id nor a merged recipe id returns `Fail` containing `Issue("/favorites/<id>", IssueCode.INVALID_FIELD)` and leaves **both** tables exactly as they were — the recipe rows and the favourites are written in one transaction, so a failure anywhere rolls the whole thing back. This is also the out-of-space guarantee: no fault-injection hook is added, because the same single-transaction rollback is what an out-of-space failure relies on.
- An **unreadable** library disables writes: with one row whose `recipe_json` disagrees with its columns, `upsertCustom` returns `Fail` containing `STORAGE_FAILED` and writes nothing.
- `resetLibrary()` empties both tables and sets the revision to `0`.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*LibraryWriteTest' --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the writes**

Every write follows the same shape, inside `database.withTransaction { }`:

1. Read `dao.revision()`; if it differs from `expectedRevision`, return the stale-revision failure.
2. Read and map every row; if any row is unreadable, return that failure (writes are disabled against an unreadable library).
3. Check the id and the bounds for the operation; refuse with the operation's own path and code.
4. Apply the change.
5. If anything changed, `dao.setRevision(current + 1)` and return `Ok(current + 1)`; otherwise return `Ok(current)`.

`applyImport` re-derives nothing: it writes `preview.merged.recipes` and `preview.merged.favoriteIds` inside one transaction, after checking the merged counts against `MAX_CUSTOM_RECIPES` and `MAX_FAVORITE_IDS` and after refusing when `preview.merged.revision != expectedRevision` — that is the Review Focus 3 check. Every favourite id it writes must be a curated id or a merged recipe id; anything else refuses with `/favorites/<id>` `INVALID_FIELD` before a single row is written.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*LibraryWriteTest' --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/data android/app/src/androidTest
git commit -m "feat(android): add revision-checked library writes and the merge apply"
```

## Task 4: Settings store, session store and the catalog seed

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/data/preferences/SettingsStore.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/preferences/SessionStore.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/catalog/CatalogRepository.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/data/preferences/SettingsStoreTest.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/data/catalog/CatalogRepositoryTest.kt`

**Interfaces:**
- Consumes: `validateCatalogSeed`, `parseStrictJson` from Plan B; `RecipeCatalog`, `CuppaJson`, `Result` from Plan A; `SessionSnapshot`, `SNAPSHOT_VERSION`, `restoreSessionSnapshot` from Plan A's `core/timer/`.
- Produces:
  - `enum class ThemeSetting { SYSTEM, LIGHT, DARK }`.
  - `data class Settings(val theme: ThemeSetting, val sound: Boolean, val haptics: Boolean, val backgroundCues: Boolean)`.
  - `class SettingsStore(private val dataStore: DataStore<Preferences>)` with `val settings: Flow<Settings>`, `suspend fun setTheme(theme: ThemeSetting)`, `suspend fun setSound(enabled: Boolean)`, `suspend fun setHaptics(enabled: Boolean)`, `suspend fun setBackgroundCues(enabled: Boolean)`, and `companion object { const val NAME = "cuppa_settings"; fun create(context: Context): SettingsStore }`.
  - `class SessionStore(private val dataStore: DataStore<Preferences>)` with `suspend fun read(): Result<SessionSnapshot?>`, `suspend fun write(snapshot: SessionSnapshot)`, `suspend fun clear()`, and `companion object { const val NAME = "cuppa_session"; fun create(context: Context): SessionStore }`.
  - `class CatalogRepository(private val readAsset: suspend () -> ByteArray, private val dispatcher: CoroutineDispatcher)` with `suspend fun catalog(): Result<RecipeCatalog>`, `suspend fun curatedIds(): Result<List<String>>`, and a memoized result; `companion object { fun create(context: Context): CatalogRepository }` reads `context.assets.open("recipes.json")`.

- [ ] **Step 1: Write the failing test**

`SettingsStoreTest.kt` (androidTest) builds a `PreferenceDataStoreFactory.create { context.cacheDir.resolve("test_settings.preferences_pb") }` and covers:

- Defaults are `Settings(ThemeSetting.SYSTEM, sound = true, haptics = true, backgroundCues = false)`.
- Each setter round-trips, and an unknown stored `theme` string falls back to `SYSTEM` rather than throwing.
- `SessionStore.write` then `read` returns the same snapshot; `clear` then `read` returns `Ok(null)`; a stored value that is not a valid snapshot returns `Fail` at `"/snapshot"` with `STORAGE_FAILED` rather than throwing.

`CatalogRepositoryTest.kt` (androidTest) covers:

- `CatalogRepository.create(context).catalog()` is `Ok` with 18 recipes and `schemaVersion == 1`.
- `curatedIds()` returns the 18 ids in catalog order.
- Memoization: a counting `readAsset` lambda is invoked exactly once across two `catalog()` calls.
- A corrupt asset (`readAsset` returning `{"schemaVersion":1,"recipes":[],"extra":true}`) returns `Fail` containing `Issue("/extra", IssueCode.INVALID_FIELD)`.
- `catalog()` runs off the calling thread: with `dispatcher = Dispatchers.Default` and a `readAsset` that records `Thread.currentThread().name`, assert it is not the instrumentation main thread.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*SettingsStoreTest' --tests '*CatalogRepositoryTest' --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the three stores**

`SettingsStore` reads `stringPreferencesKey("theme")`, `booleanPreferencesKey("sound")`, `booleanPreferencesKey("haptics")`, `booleanPreferencesKey("background_cues")`, defaulting an unrecognised theme token to `SYSTEM`. `SessionStore` reads and writes `stringPreferencesKey("snapshot_json")`, encoding with `CuppaJson.encodeToString(SessionSnapshot.serializer(), snapshot)` and decoding through Plan A's `restoreSessionSnapshot` so a corrupt or foreign snapshot is refused rather than restored. `CatalogRepository` uses a `Mutex`-guarded `Result<RecipeCatalog>?` cache.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*SettingsStoreTest' --tests '*CatalogRepositoryTest' --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/data android/app/src/androidTest
git commit -m "feat(android): add settings, session and catalog stores"
```

## Task 5: Backup file transfer through the Storage Access Framework

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/data/backup/CappedStream.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/data/backup/BackupTransfer.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/data/backup/CappedStreamTest.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/data/backup/BackupTransferTest.kt`

**Interfaces:**
- Consumes: `MAX_BACKUP_BYTES`, `parseImportBytes`, `prepareImport`, `ImportPreview`, `exportBackup`, `ExportResult` from Plan B; `LibraryRepository`, `LibrarySnapshot` from Tasks 2–3; `CatalogRepository` from Task 4.
- Produces:
  - `const val MAX_IMPORT_BYTES = MAX_BACKUP_BYTES + 1`.
  - `fun readCapped(input: InputStream, maxBytes: Int = MAX_IMPORT_BYTES): Result<ByteArray>` — reads at most `maxBytes`; when it read `maxBytes` bytes and the stream still has more, returns `fail(listOf(issue("", IssueCode.TOO_LARGE)))`.
  - `fun writeAll(output: OutputStream, bytes: ByteArray): Result<Unit>` — writes everything, flushes and closes, and reports `fail(listOf(issue("", IssueCode.STORAGE_FAILED)))` when the stream throws; it never reports success before the close returns.
  - `class BackupTransfer(private val repository: LibraryRepository, private val catalog: CatalogRepository)` with `suspend fun prepareImport(bytes: ByteArray): Result<ImportPreview>` and `suspend fun export(exportedAt: String): Result<ExportResult>`.
  - `object BackupContracts { val openDocument = arrayOf("application/json", "text/plain", "*/*"); const val createDocumentMime = "application/json" }`.

- [ ] **Step 1: Write the failing test**

`CappedStreamTest.kt` (JVM unit test) covers:

- `readCapped` of a 10-byte stream with `maxBytes = 10` returns `Ok` with 10 bytes.
- **Review Focus 4:** `readCapped` of an endless stream (`Sequence` of zeros fed through a `PipedInputStream`, or a custom `InputStream` that never returns `-1`) with the default cap returns `Fail` containing `Issue("", IssueCode.TOO_LARGE)` and reads no more than `MAX_IMPORT_BYTES` bytes — assert with a counting stream that `read` was called at most `MAX_IMPORT_BYTES / 8192 + 2` times.
- `readCapped` of a stream that throws mid-read returns `Fail` containing `Issue("", IssueCode.STORAGE_FAILED)`.
- `writeAll` to a `ByteArrayOutputStream` writes every byte and returns `Ok`.
- `writeAll` to a stream whose `close()` throws returns `Fail` containing `Issue("", IssueCode.STORAGE_FAILED)` — success is never reported before the close returns.

`BackupTransferTest.kt` (androidTest) covers, with a real `ContentResolver` and a temp file in `context.cacheDir` exposed through a `FileProvider`-free `Uri.fromFile` read path (read only):

- `prepareImport` of the UTF-8 bytes of the fixture's "empty backup" vector against an empty library is `Ok` with empty `added`, `replaced` and `kept`.
- `prepareImport` of `not json` bytes is `Fail` at `""` with `INVALID_JSON`.
- `prepareImport` of a 2 MiB + 1 byte array is `Fail` at `""` with `TOO_LARGE`.
- `export` of an empty library at `2026-01-01T00:00:00.000Z` returns `Ok` whose `json` matches Plan B's exact empty-export text.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*CappedStreamTest' --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*BackupTransferTest' --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the capped reader, the writer and the transfer**

`readCapped` reads in 8 KiB chunks into a `ByteArrayOutputStream` and stops as soon as it has `maxBytes` bytes; it then attempts one more read and, if that read returns anything, returns the `TOO_LARGE` failure. It never consults a reported length. `BackupTransfer.prepareImport` calls `parseImportBytes(bytes)`, reads the current library through `repository.readLibrary()`, and calls `prepareImport(current, backup, curatedIds)`; it returns the reader's or validator's failure unchanged.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*CappedStreamTest' --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --tests '*BackupTransferTest' --console=plain
```

Expected: PASS.

- [ ] **Step 5: Run the full verification command from doc 04**

```powershell
.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --console=plain
```

Expected: BUILD SUCCESSFUL for both. Lint may report warnings; it must not report errors.

- [ ] **Step 6: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/data android/app/src/test android/app/src/androidTest
git commit -m "feat(android): add backup file transfer through the Storage Access Framework"
```

## Definition of done

- `.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug` and `.\gradlew.bat :app:connectedDebugAndroidTest` both succeed from `android/`.
- The Room schema in `app/schemas/com.cuppa.coffee.data.room.CuppaDatabase/1.json` matches doc 04's SQL: three tables, the `updated_at` index, no foreign key on `favorites`.
- Every write checks the revision it was given, refuses a stale one, refuses to write against an unreadable library, and bumps the revision only when something changed.
- The catalog seed loads off the main thread, validates under release options with 18 entries, and is memoized.
- The import read stops at `MAX_BACKUP_BYTES + 1` bytes and never trusts a reported size; the export reports success only after the stream closes.
- All five Review Focus tests exist and pass.
- No library was added beyond doc 04's block, and no file outside `android/` and this plan document has been changed.
