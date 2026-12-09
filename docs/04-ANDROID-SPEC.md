# 04 — Android native specification

## Toolchain and project

`android/` is the Gradle root. Android application `namespace` / `applicationId` `com.cuppa.coffee`, `minSdk 24`, `compileSdk 36`, `targetSdk 36`; `versionCode 1`, `versionName "1.0.0"`. Gradle Wrapper **8.13**, JDK/toolchain **17** and Java/Kotlin JVM target 17. Apply AGP **8.13.2**, `org.jetbrains.kotlin.android`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization` all **2.2.21**, `com.google.devtools.ksp` **2.3.4**, `androidx.room` **2.8.3**. Play submissions may require raising target API later; review current policy before releasing. Use `google()`, `mavenCentral()`, `gradlePluginPortal()` in plugin management; dependency resolution only `google()`/`mavenCentral()` with `FAIL_ON_PROJECT_REPOS`. Check in wrapper/lockfile, no dynamic versions. Enable Compose build feature; Kotlin Compose plugin handles compiler, no `kotlinCompilerExtensionVersion`.

`app/build.gradle.kts` dependency block (Compose modules without versions use this BOM):

```kotlin
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.room:room-runtime:2.8.3")
    implementation("androidx.room:room-ktx:2.8.3")
    ksp("androidx.room:room-compiler:2.8.3")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.room:room-testing:2.8.3")
}
```

Set `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"` and `room { schemaDirectory("$projectDir/schemas") }`. For future timestamp/date arithmetic on API 24 use core library desugaring (pin `com.android.tools:desugar_jdk_libs:2.1.5`, enable `isCoreLibraryDesugaringEnabled`), or use dependency-free calendar implementation with tests; baseline uses desugaring. Register a cacheable generated assets task with AGP `androidComponents.onVariants` and `variant.sources.assets?.addGeneratedSourceDirectory(taskProvider, CopyCatalogTask::outputDir)`; input `rootProject.layout.projectDirectory.file("../shared/recipes.json")`, output `build/generated/cuppaAssets/<variant>/recipes.json`. Expose `@InputFile`/`@OutputDirectory`; task copies only the file. Load with `context.assets.open("recipes.json")`, parse/validate off main thread, memoize valid seed. Copy shared fixtures as unit test resources without shipping them with the app.

## Structure and presentation

```text
app/src/main/java/com/cuppa/coffee/
  CuppaApplication.kt / MainActivity.kt
  core/{model,validation,scaling,timer,backup}/
  data/{catalog,room,repository,preferences}/
  service/{BrewTimerService,BrewNotification,CuePlayer}.kt
  ui/{theme,components,navigation,explorer,recipe,brew,library,editor,settings}/
app/src/main/res/{font,drawable,values,raw,xml}/
```

One `ComponentActivity`, `enableEdgeToEdge()`, `Scaffold` padding with `WindowInsets.safeDrawing` plus `imePadding` for editor actions. Composition root supplies repositories, `CoroutineScope(SupervisorJob() + Dispatchers.Default)` for timer controller and `ViewModelProvider.Factory` injection (no DI framework). Screen `StateFlow<UiState>` collected via `collectAsStateWithLifecycle`; events report stable domain failures; save/restore navigation/drafts (`SavedStateHandle` for small route/filter keys only, repository not bundled). Dirty draft retained across rotation by ViewModel, not process death; warn before route/back dismissal via `BackHandler` and dialog.

Navigation: `explore`, `recipe/{id}`, `library`, `editor/new?from={slug}`, `editor/edit/{id}`, `brew`, `settings`. Pass ID only; validate before lookup. Three top-level destinations Explore/My recipes/Settings; compact NavigationBar, ≥960 NavigationRail, per docs 01/03 labels and controls; back pops nearest route, Back from brew keeps running/paused. ViewModels load from repo; missing custom ID gives explicit not-found. Maintain screen model parity: featured split, both filter groups, Favorites only, sorting and zero states from doc 03; detail with scaled numbers and source disclosure; one ready/active brew; custom editor as route compact and same composer in modal dialog expanded. Source URL via explicit tapped `ACTION_VIEW` with validation and ActivityNotFound error. Use inline `OutlinedTextField`/numeric keyboard as hint only, shared parse contract on submit. Stage move buttons have accessible labels. Use Compose `LazyVerticalGrid` with fixed 1/2/3 columns based on available window width, full-span featured/headers. No nested vertical scrolling. Standard Back behaviors override Web-only URL/query and history rules.

Map doc 01 to static `lightColorScheme` / `darkColorScheme`; `surfaceTint = Color.Transparent`; design components use custom semantic tokens in `CompositionLocal`, not default Material tonal elevations. Set status/nav bar contrast and icon appearance using resolved scheme; no automatic wallpaper colors. Font asset names `playfair_display_medium.ttf`, `playfair_display_semibold.ttf`, `manrope_regular.ttf`, `manrope_medium.ttf`, `manrope_semibold.ttf`, `ibm_plex_mono_medium.ttf`, all in `res/font`; use Plex on numeric subspans in `AnnotatedString`. dp/sp mapping and styling per doc 01, scroll for large font or short keyboard viewport. `semantics { liveRegion = LiveRegionMode.Polite }` only on a dedicated stage/state message, not on the changing clock. Honor system animator scale and remove positional motion if reduced. Use string resources for all chrome and make TalkBack navigate headings, controls and separate favorites correctly.

Launcher icon: adaptive from API 26 through `mipmap-anydpi-v26/ic_launcher.xml` - background `@color/ic_launcher_background` `#2A201B` (the logo's own backdrop, measured from the master; the web cool palette is not carried here), foreground `@mipmap/ic_launcher_foreground` cropped to the mark's bounding box and scaled so its longest side is 56% of the 108 dp canvas, which keeps it inside the 66 dp safe zone, and a `<monochrome>` layer for Android 13 themed icons. API 24-25 keep rounded `ic_launcher.png` plus circular `ic_launcher_round.png`. Regenerate all layers after a logo change with `powershell -File android/scripts/make-adaptive-icon.ps1`: it keys the brass mark out of the JPEG by luminance, unmixes it against the measured background, crops the mark before scaling, and writes every density (the legacy icons are re-cropped to a rounded plate and a circle in the same run).

## Room and local storage

Database `cuppa.db`, version **1**, `exportSchema=true`, WAL where supported; no `fallbackToDestructiveMigration` or silent DB replacement. Entities (nonnullable):

```sql
CREATE TABLE custom_recipes (id TEXT NOT NULL PRIMARY KEY,
  created_at TEXT NOT NULL, updated_at TEXT NOT NULL, recipe_json TEXT NOT NULL);
CREATE INDEX index_custom_recipes_updated_at ON custom_recipes(updated_at);
CREATE TABLE favorites (recipe_id TEXT NOT NULL PRIMARY KEY);
CREATE TABLE library_meta (id INTEGER NOT NULL PRIMARY KEY, revision INTEGER NOT NULL);
```

`library_meta` singleton `id=1` inserted with revision 0 on create (repository may also initialize transactionally if missing). No FK on favorites: IDs may name bundled records. `recipe_json` is canonical `CustomRecipe`; SQL metadata duplicates identical wire fields, assert match on reads. Screen database queries `Flow<List<CustomRecipeEntity>>` ordered updated_at DESC, id ASC, favorite IDs flow; expose coherent revision plus combined rows from one read transaction invalidated by any library table. Use `RoomDatabase.withTransaction` to delete row + favorite, merge preview against revision and upsert, or mutate favorites; check ID and bounds inside transaction, revision increments on actual mutation. Audit timestamps with doc 02, stale editor compares original `updatedAt`. Never delete on decoding/read error; disable writes against unreadable library, report an error and offer a separate confirmed storage reset. Keep DataStore `cuppa_settings` keys `theme`=`system|light|dark`, `sound` defaults true, `haptics` defaults true, `background_cues` defaults false. Separate single-record Preferences DataStore `cuppa_session`, key `snapshot_json`, solely owned by application `BrewController`, no direct service file edits. Await persistence at transitions/background where possible.

Use Storage Access Framework `ActivityResultContracts.OpenDocument` (`application/json`, `text/plain`, offer `*/*` fallback) / `CreateDocument("application/json")`; `ContentResolver` streaming reads capped at 2 MiB + 1 byte, never trust MIME or reported size; prepare all bytes before writing, preview/merge as doc 02. No broad storage/storage manager permissions. Save reports success only after stream closes without error; a provider failure may leave a partial destination, not modify library. File I/O on dispatcher `IO`. Disable Android auto backup (`android:allowBackup="false"` and data extraction rules exclude database and preferences for cloud/device transfer on supported versions); explain manual backups.

## Brew clock, foreground service, haptics

- Single process lifetime controller serializes events on one dispatcher or `Mutex`; state doc 00. Use `SystemClock.elapsedRealtime()` including sleep; persist anchor with boot identifier only where verifiable (e.g. API 24+ non-null `Settings.Global.BOOT_COUNT`, compare on recovery). Otherwise use saved wall fallback. UI displays flow, not competing timers. Periodic display work present only while subscribed; service owns at most one cue scheduler when active. Reconcile foreground return silently if scheduler was inactive.
- Foreground-only works without asking for permissions. Optional “Background brew cues” gives plain disclosure and asks `POST_NOTIFICATIONS` on API 33+ only after opt-in. If denied or notifications/channel disabled, run in-app timer and explain elapsed can recover after returning but background cues are off. Start service from a **visible user Start/Resume interaction**, never from arbitrary receivers/background work. Manifest: `INTERNET` (account sync only, see `docs/superpowers/specs/2026-12-07-accounts-and-sync.md`), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `VIBRATE`. Service `exported=false`, `foregroundServiceType="specialUse"`, property `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE` value `User-started short coffee brewing timer with ongoing controls and time-sensitive stage cues while the screen is not visible`. API 34+ pass `ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE` to `ServiceCompat.startForeground`; use compatible no-type value on older devices. Declare special use honestly in Play Console; approval is not guaranteed. If disallowed, ship a variant without specialUse service/permissions and disable background cues, not a fake foreground service type. Catch `ForegroundServiceStartNotAllowedException`/`SecurityException`, degrade visibly. No exact alarms, full-screen intents, receiver restarts, media playback service masquerade, or battery optimization prompts.
- Immediately call `startForeground` with silent `LOW` channel `cuppa_brew_status_v1` and ID `101`. Show active stage/title, tap opens `brew`; chronometer may use `when = wallNow - elapsed` as a visual hint, not as clock input. Pause/Resume and Finish use distinct immutable explicit `PendingIntent`s scoped to session ID; reject stale actions and only let current app session mutate. Remain foreground if user pauses an existing service, no cues until resume; stop and remove notification promptly on finish/reset, use `START_NOT_STICKY`. Opening “Return to brew” must not create a competing cue owner. Dispatch handoff controller→service and back with shared last cue index. Service finish event is optional quiet completion notification only if background enabled and granted; no duplicate sound. App force-stop, OEM policies, lock/sleep and Android system Task Manager can prevent/delay cues; next opening reconciles, no guaranteed delivery. Do not auto-restart after force-stop/reboot.
- Foreground and service use one `CuePlayer`: on permitted event short local tones matching doc 03 (res/raw WAV, SoundPool `USAGE_ASSISTANCE_SONIFICATION`, release/cancel on finish/reset; never loop); haptic stage one pulse `35 ms`, finish `35 / 60 gap / 50 ms`. `VibratorManager.defaultVibrator` on API 31+, `Vibrator` earlier, `VibrationEffect.createOneShot/createWaveform` API 26+, compatible fallback API 24–25; honor system/user settings and only use background when opt-in/service live. Fail silently on devices without hardware. Paused/resumed ticks never emit retrospective cues.

## Verification

From `android/`: `./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug`; `:app:connectedDebugAndroidTest` on API 24 and 36, plus real-device background permissions/audio and rotation. Unit shared scaling/validation/timer fixtures; test Room blank create, import atomicity, conflict/out-of-space, revision observer; test actual navigation Back, Dynamic font, TalkBack, notification granted/denied/revoked, app process death and finish-reset. CI builds debug APK with pinned JDK and SDK 36, stores reports; no Play upload or signing without explicit release setup.
