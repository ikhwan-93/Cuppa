# Android Phase 2, Plan D — Design system, shell and the browse screens

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The app looks and reads like the brew ledger doc 01 specifies — its own colours, its own fonts, its own components — and a user can browse the bundled catalog and their own recipes, filter them, read a full recipe with a working dose calculator, and mark favourites, with nothing written except favourites.

**Architecture:** Doc 01's tokens become plain Kotlin values in `ui/theme/`, exposed through a `CompositionLocal` rather than Material's tonal palette, and applied to a `MaterialTheme` whose `colorScheme` is derived from them so stock components stay legible. Layout decisions come from the **available width** (`BoxWithConstraints`), never from a device name. Screens are stateless composables driven by a `StateFlow<UiState>` from a `ViewModel` that reads the repositories plan C built; the composition root is a hand-written `AppContainer` on `CuppaApplication`, with no DI framework. Pure screen logic (library sorting, filtering, dose draft parsing) lives in plain Kotlin files with JVM unit tests, so the Compose tests only have to prove the wiring.

**Tech Stack:** Kotlin 2.2.21, Compose (BOM 2025.10.01), Material 3, `androidx.navigation:navigation-compose:2.9.5`, `androidx.lifecycle` 2.9.4 (`viewmodel-compose`, `runtime-compose`), `androidx.compose.ui:ui-test-junit4` for instrumented Compose tests, JUnit 4.13.2, kotlinx-coroutines 1.10.2. No dependency is added: every one of these is already in doc 04's block.

**Spec:** `docs/01-DESIGN-SYSTEM.md` (colour, type, spacing, shape, elevation, motion, texture, signature rule), `docs/04-ANDROID-SPEC.md` (structure and presentation, navigation, fonts, verification), `docs/03-WEB-SPEC.md` (screen model, labels, zero-state copy), `docs/02-DATA-SCHEMA.md` (record shape), `docs/00-ARCHITECTURE.md`. Parity sources: `web/src/components/**`, `web/src/core/library.ts`, `web/src/components/recipe/dose.ts`, `web/src/components/labels.ts`, `web/src/app/globals.css`.

## Global Constraints

- Everything from plan C's Global Constraints still applies: exact versions, no new library, no dynamic versions, `android/` is the Gradle root, git runs from the repository root, never stage `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`.
- Doc 01 is the design authority. **No framework-generated colour, no dynamic wallpaper colour, no Material tonal elevation, no opacity on text, no pills, no emoji.** `surfaceTint = Color.Transparent`.
- The brewer's rule appears **below a recipe title or beside the live target heading, never both on the same screen**, and is decorative: it must be hidden from assistive technology.
- Control minimum height and minimum tap area `48 × 48`; adjacent distinct tap targets keep at least `4` gap.
- Width cutoffs by available width: compact `< 600`, medium `600–959`, expanded `≥ 960`; type uses compact sizes below 960 and regular at 960+.
- Zoom and accessibility text sizes must keep working: no fixed-height text containers, wrap/stack/scroll before reducing type, never truncate a recipe title at large text sizes.
- All chrome copy comes from string resources, not literals, so TalkBack reads the same words the web app shows.
- Numbers inside prose and every figure use IBM Plex Mono with `fontFeatureSettings = "'tnum' 1, 'lnum' 1"`.
- Every production change is preceded by a test that failed first.
- Instrumented tests need the emulator. If `$env:ANDROID_HOME` is empty, set it to `C:\Users\Ikhwan\AppData\Local\Android\Sdk` first. Filter one class at a time with `-Pandroid.testInstrumentationRunnerArguments.class=<fqcn>` — repeating that argument does **not** select two classes.

## Review Focus

Five inputs the spec implies but no fixture exercises, most likely to bite first:

1. **A font that fails to load.** A missing or unreadable `res/font` entry makes Compose fall back silently, and the ledger's whole character disappears with no error. Task 1 pins all six files, their licences, and that each one actually resolves at runtime.
2. **A layout that decides from the device, not the width.** A phone in landscape and a small tablet must get the medium/expanded layouts. Task 3 pins the width source, and Task 4 pins the grid columns at all three widths.
3. **A favourite toggle that writes against a stale revision or an unreadable library.** The toggle must refuse, keep the UI honest, and never leave a checkmark that the database does not have. Task 4 pins both.
4. **A dose field the user is still typing in.** Partial input must never become applied state, the preview must be marked stale while the draft is invalid, and the stepper must clamp to the category bounds. Task 5 pins all three.
5. **A source link that opens something untrusted.** The provenance URL is user-adjacent data: it is validated before an `ACTION_VIEW` intent, and a device with no browser shows an error instead of crashing. Task 5 pins both.

## Scope note

This plan delivers `ui/{theme,components,navigation,explorer,recipe,library}/`, the composition root and `MainActivity`. Deliberately **not** here:

- The editor routes (`editor/new?from={slug}`, `editor/edit/{id}`), delete-with-confirmation, duplicate, the settings screen, import/export UI and the confirmed storage reset — **plan E**. Plan D therefore ships two top-level destinations (Explore, My recipes); Settings arrives with plan E.
- The brew screen, the brew controller, the foreground service, cues and haptics, and the "Start guided brew" action — **plan F**. The detail screen's start area is not rendered in plan D.
- The "Add recipe" call to action on the empty library state — **plan E**, because its route does not exist yet.

**One deliberate change to plan C's code:** `RoomLibraryRepository` takes `curatedIds: suspend () -> List<String>` instead of a `List<String>`, so the composition root never has to block on the catalog load to build the repository. Task 3 makes that change behind a failing test.

---

## Task 1: Fonts, licences and the theme tokens

**Files:**
- Create: `android/app/src/main/res/font/playfair_display_medium.ttf`
- Create: `android/app/src/main/res/font/playfair_display_semibold.ttf`
- Create: `android/app/src/main/res/font/manrope_regular.ttf`
- Create: `android/app/src/main/res/font/manrope_medium.ttf`
- Create: `android/app/src/main/res/font/manrope_semibold.ttf`
- Create: `android/app/src/main/res/font/ibm_plex_mono_medium.ttf`
- Create: `android/licenses/OFL-PlayfairDisplay.txt`, `OFL-Manrope.txt`, `OFL-IBMPlexMono.txt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Color.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Type.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Dimens.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Shape.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Elevation.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Motion.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/WindowSize.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/theme/Theme.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/ui/theme/ThemeTokensTest.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/ui/theme/FontAssetsTest.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/ui/theme/TypographyTest.kt`

**Interfaces:**
- Consumes: nothing from plans A–C.
- Produces:
  - `data class CuppaColors(val canvas: Color, val surface: Color, val raised: Color, val recessed: Color, val ink: Color, val secondaryInk: Color, val mutedInk: Color, val accentInk: Color, val accentFill: Color, val onAccent: Color, val selected: Color, val controlLine: Color, val hairline: Color, val errorInk: Color, val successInk: Color, val shadowInk: Color, val modalWash: Color, val linenOpacity: Float, val fiberOpacity: Float)` and `val LightCuppaColors`, `val DarkCuppaColors`.
  - `val LocalCuppaColors: ProvidableCompositionLocal<CuppaColors>`.
  - `enum class CuppaWidth { COMPACT, MEDIUM, EXPANDED }`, `fun cuppaWidthFor(maxWidthDp: Int): CuppaWidth`, `val LocalCuppaWidth: ProvidableCompositionLocal<CuppaWidth>`.
  - `data class CuppaType(val wordmark: TextStyle, val display: TextStyle, val recipeTitle: TextStyle, val section: TextStyle, val cardTitle: TextStyle, val body: TextStyle, val control: TextStyle, val meta: TextStyle, val figure: TextStyle, val live: TextStyle, val numericInline: TextStyle)` and `fun cuppaType(width: CuppaWidth): CuppaType`.
  - `data class CuppaSpacing(val margin: Dp, val cardPadding: Dp, val contentGap: Dp, val sectionGap: Dp, val gridGap: Dp)` and `fun cuppaSpacing(width: CuppaWidth): CuppaSpacing`.
  - `object CuppaShape { val control = RoundedCornerShape(8.dp); val card = RoundedCornerShape(12.dp); val featured = RoundedCornerShape(16.dp); val overlay = RoundedCornerShape(20.dp) }`.
  - `data class CuppaElevation(val e1: List<Shadow>, val e2: List<Shadow>, val e3: List<Shadow>)` where `Shadow` is `offsetX, offsetY, blur, alpha`; the values are doc 01's table.
  - `object CuppaMotion { const val GESTURE_MS = 100; const val STATE_MS = 140; const val MODAL_ENTER_MS = 200; const val MODAL_EXIT_MS = 140; val Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f) }`.
  - `@Composable fun CuppaTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)`.
  - `object CuppaFonts { val Playfair: FontFamily; val Manrope: FontFamily; val Plex: FontFamily }`.

- [ ] **Step 1: Write the failing tests**

`FontAssetsTest.kt` (JVM unit test; the working directory is the module directory `android/app`):
- All six files exist under `src/main/res/font` with exactly the names doc 04 lists, and each is larger than 20 000 bytes.
- Each file starts with the TrueType signature `0x00010000` or `true`/`OTTO`, so a truncated download cannot pass.
- The three licence files exist at `../licenses/OFL-PlayfairDisplay.txt`, `../licenses/OFL-Manrope.txt`, `../licenses/OFL-IBMPlexMono.txt` and each contains the text `SIL OPEN FONT LICENSE`.

`ThemeTokensTest.kt` (JVM unit test):
- Every light and dark token equals the doc 01 hex, asserted as `Color(0xFFF3EDE2)`-style ARGB longs — one assertion per token, so a drift names the token.- `modalWash` is `shadowInk`-derived at alpha `0.44` light and `0.64` dark over the wash base `#120D0A`.
- `linenOpacity` is `0.035f` light and `0.022f` dark; `fiberOpacity` is `0.018f` light and `0.014f` dark.
- `cuppaWidthFor(599) == COMPACT`, `cuppaWidthFor(600) == MEDIUM`, `cuppaWidthFor(959) == MEDIUM`, `cuppaWidthFor(960) == EXPANDED`.
- `cuppaSpacing(COMPACT)` is margin 16 / card padding 16 / content gap 16 / section gap 40; `MEDIUM` is 24 / 20 / 24 / 64; `EXPANDED` is 32 / 24 / 24 / 64.
- The compact display size is 36 sp with 44 sp line height and the regular one is 56 sp with 64 sp line height; the compact recipe title is 32/40 and the regular 44/52; the compact figure is 22/32 and the regular 24/32; the compact live is 48/56 and the regular 64/72.
- The figure and live styles carry `fontFeatureSettings == "'tnum' 1, 'lnum' 1"`.

If constructing `cuppaType()` in a JVM unit test turns out to need the Android runtime — `Font(R.font.…)` may resolve resources eagerly — move the four type-size assertions and the feature-settings assertion into `TypographyTest.kt` (androidTest) and leave only the colour, opacity, width and spacing assertions in the unit test. Record which route was taken.

`TypographyTest.kt` (androidTest, `@RunWith(AndroidJUnit4::class)`, `createAndroidComposeRule<ComponentActivity>()`):
- Each of the six font resources resolves: `ResourcesCompat.getFont(context, R.font.<name>)` is non-null, and the 500 and 600 Playfair faces are different instances.
- Rendering `"0123456789"` and `"1111111111"` with `CuppaType.figure` gives the same measured width, and rendering them with `CuppaType.body` does **not** — that is the tabular-figure guarantee doc 01 asks for.

- [ ] **Step 2: Run them to verify they fail**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ThemeTokensTest' --tests '*FontAssetsTest' --console=plain
```

Expected: FAIL — the files and the theme package do not exist.

- [ ] **Step 3: Produce the six static TTFs and copy the licences**

Doc 01 requires static upright instances at the listed weights. Fetch the full variable families from the `google/fonts` repository and instance them with `fonttools`:

- `https://raw.githubusercontent.com/google/fonts/main/ofl/playfairdisplay/PlayfairDisplay%5Bwght%5D.ttf` → instance at `wght=500` and `wght=600`.
- `https://raw.githubusercontent.com/google/fonts/main/ofl/manrope/Manrope%5Bwght%5D.ttf` → instance at `wght=400`, `500`, `600`.
- `https://raw.githubusercontent.com/google/fonts/main/ofl/ibmplexmono/IBMPlexMono-Medium.ttf` → already static, copy as is.

Command shape (run from a temp directory, **not** committed):

```powershell
python -m pip install fonttools
python -m fontTools.varLib.instancer "PlayfairDisplay[wght].ttf" wght=500 -o playfair_display_medium.ttf
```

If `fonttools` cannot be installed, the fallback is the Google Fonts CSS API with a legacy user agent, which serves static TTFs at the requested weights: `https://fonts.googleapis.com/css2?family=Playfair+Display:wght@500;600` with `-UserAgent "Mozilla/4.0"` returns `fonts.gstatic.com/...ttf` URLs. Those files are the **latin subset**; record which route was used.

Copy `web/src/assets/fonts/OFL-PlayfairDisplay.txt`, `OFL-Manrope.txt` and `OFL-IBMPlexMono.txt` to `android/licenses/`. Do not put licence text in `res/font`: aapt rejects non-font files there.

- [ ] **Step 4: Write the theme package**

`Color.kt` holds the two `CuppaColors` values and the `CompositionLocal`. `Type.kt` builds `CuppaType` from `CuppaFonts` and the doc 01 table, with the tracking values as `em` (`-0.015.em` for the wordmark, `-0.025.em` display, `-0.020.em` recipe title, `-0.010.em` section, `0` card title/body/control/figure/live, `0.015.em` meta) and `fontFeatureSettings` on the three numeric styles. `Dimens.kt` holds the space scale `0, 4, 8, 12, 16, 20, 24, 28, 32, 40, 48, 56, 64, 80, 96` plus the three `CuppaSpacing` values. `Shape.kt`, `Elevation.kt` and `Motion.kt` are the tables above. `WindowSize.kt` is the width enum and the two cutoffs.

`Theme.kt` composes them: `CuppaTheme` provides `LocalCuppaColors` and `LocalCuppaWidth` (defaulting to the width derived from `LocalConfiguration` only as a fallback; the shell provides the real one from `BoxWithConstraints`), and wraps `MaterialTheme` with a `colorScheme` derived from the tokens — `surfaceTint = Color.Transparent`, `background = canvas`, `surface = surface`, `onSurface = ink`, `primary = accentFill`, `onPrimary = onAccent`, `error = errorInk` — so stock Material components stay legible without becoming the design.

- [ ] **Step 5: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ThemeTokensTest' --tests '*FontAssetsTest' --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.theme.TypographyTest" --console=plain
```

Expected: both PASS.

- [ ] **Step 6: Commit**

```powershell
git add android/app/src/main/res/font android/licenses android/app/src/main/java/com/cuppa/coffee/ui/theme android/app/src/test android/app/src/androidTest
git commit -m "feat(android): add the bundled fonts and the brew ledger theme tokens"
```

## Task 2: The shared components

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/BrewersRule.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/CuppaCard.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/CuppaButton.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/Segmented.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/Figure.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/CuppaIcon.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/Wordmark.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/BrewerIllustration.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/LinenTexture.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/StorageNotice.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/components/Skeleton.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/ui/components/ComponentsTest.kt`

**Interfaces:**
- Consumes: the theme package from Task 1; `IssueCode` from plan A for `StorageNotice`.
- Produces:
  - `@Composable fun BrewersRule(modifier: Modifier = Modifier)` — a 1 dp `accentInk` rule with three 1 dp ticks (heights 4/6/4 dp, 4 dp apart) at the right end, `Modifier.clearAndSetSemantics {}` so it is invisible to assistive technology.
  - `@Composable fun CuppaCard(modifier: Modifier = Modifier, elevation: CuppaElevationLevel = E1, content: @Composable ColumnScope.() -> Unit)` — the `surface` face, 1 dp `hairline` border, the doc 01 radius, and the E1/E2/E3 shadows drawn with `Modifier.shadow` approximations.
  - `@Composable fun CuppaButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, variant: CuppaButtonVariant = PRIMARY, enabled: Boolean = true)` with `enum class CuppaButtonVariant { PRIMARY, NEUTRAL, DESTRUCTIVE }`; `Modifier.defaultMinSize(minHeight = 48.dp, minWidth = 48.dp)`, `control` radius, `control` type, focus ring 2 dp `accentInk` outside with a 2 dp surface gap.
  - `@Composable fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier)` — a radio group: each option is `Modifier.selectable(selected = …, role = Role.Radio)`, the selected one gets the `selected` fill **and** an `accentInk` outline **and** a check icon, never colour alone.
  - `@Composable fun Figure(text: String, modifier: Modifier = Modifier, style: TextStyle = cuppaType(LocalCuppaWidth.current).figure)` — Plex with tabular figures, right-aligned when `modifier` asks for it.
  - `object CuppaIcons { val Heart; val HeartFilled; val ChevronRight; val ExternalLink; val Check; val Clock; val Plus; val Trash; val ArrowLeft }` — a checked-in Lucide-geometry subset, 18 dp in a 24 dp box with a 1.5 dp stroke, drawn as `ImageVector`s built in code (no PNG, no emoji).
  - `@Composable fun Wordmark(modifier: Modifier = Modifier)` — "Cuppa" in `wordmark` type.
  - `@Composable fun BrewerIllustration(modifier: Modifier = Modifier)` — the monochrome brewer profile from `web/src/components/explorer/BrewerIllustration.tsx`, ported to Compose paths, 3:2 aspect, `clearAndSetSemantics {}`.
  - `@Composable fun LinenTexture(modifier: Modifier = Modifier, fiber: Boolean = false)` — the 64 × 64 tile drawn once into an `ImageBitmap` and repeated with `ImageShader(TileMode.Repeated, TileMode.Repeated)`, at the theme's capped opacity.
  - `@Composable fun StorageNotice(state: StorageNoticeState, modifier: Modifier = Modifier)` with `enum class StorageNoticeState { NONE, UNREADABLE }` — the persistent warning "Couldn't load your saved data." with the corrective sentence that seeded recipes are still available.
  - `@Composable fun Skeleton(modifier: Modifier = Modifier)` — a reserved-size loading placeholder with localized text, never an indefinite spinner.

- [ ] **Step 1: Write the failing test**

`ComponentsTest.kt` (androidTest, `createAndroidComposeRule<ComponentActivity>()`) covers:
- `BrewersRule` contributes no semantics: `onNodeWithTag("rule").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) not)` — concretely, `rule.onAllNodes(isAccessibilityElement()).fetchSemanticsNodes()` does not include the rule.
- `CuppaButton` measures at least 48 dp high and 48 dp wide, and its text is the accessible name.
- A `Segmented` of three options exposes three radio-role nodes, exactly one selected, and the selected node also has a check icon child so the state is not colour-only.
- `Figure("12.5")` uses the Plex family: assert through `TextStyle` on the captured style rather than pixels — the component exposes its resolved style through a `semantics` test tag for this assertion.
- `BrewerIllustration` and `LinenTexture` expose no accessibility element.
- `StorageNotice(UNREADABLE)` shows "Couldn't load your saved data." and the seeded-recipes sentence.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.components.ComponentsTest" --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the components**

Port `BrewersRule.tsx` geometry exactly: the rule is a full-width 1 dp line vertically centred in a 12 dp tall box; the three ticks are 1 dp wide, 4/6/4 dp tall, at the right edge, 5 dp and 10 dp in from the right. Port `BrewerIllustration.tsx` path data into Compose `Path`s. The linen tile draws the same geometry as `web/src/app/globals.css`: horizontal lines at y = 8, 24, 40, 56 with `PathEffect.dashPathEffect(floatArrayOf(7f, 1f, 5f, 2f))`, vertical lines at x = 8, 24, 40, 56 with `dashPathEffect(floatArrayOf(6f, 2f, 8f, 1f))`, stroke 1 px, colour `shadowInk` at the theme opacity. The fibre tile is the six curved paths from the same file, used only on the featured plate.

- [ ] **Step 4: Run the test to verify it passes**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.components.ComponentsTest" --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/ui/components android/app/src/androidTest
git commit -m "feat(android): add the brew ledger components"
```

## Task 3: Composition root, shell and navigation

**Files:**
- Modify: `android/app/src/main/java/com/cuppa/coffee/CuppaApplication.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/MainActivity.kt`
- Modify: `android/app/src/main/java/com/cuppa/coffee/data/repository/LibraryRepository.kt`
- Modify: `android/app/src/androidTest/java/com/cuppa/coffee/data/repository/LibraryWriteTest.kt`
- Modify: `android/app/src/androidTest/java/com/cuppa/coffee/data/repository/LibraryReadTest.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/AppContainer.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/navigation/CuppaNavHost.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/navigation/Shell.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/navigation/Routes.kt`
- Create: `android/app/src/main/res/values/strings.xml` (extend the existing file)
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/ui/navigation/ShellTest.kt`

**Interfaces:**
- Consumes: `CuppaDatabase`, `CatalogRepository`, `RoomLibraryRepository`, `SettingsStore`, `SessionStore` from plan C; the theme and components from Tasks 1–2.
- Produces:
  - `class AppContainer(context: Context)` with `val catalog: CatalogRepository`, `val library: LibraryRepository`, `val settings: SettingsStore`, `val session: SessionStore`, `val viewModelFactory: ViewModelProvider.Factory`, and `val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)`.
  - `val CuppaApplication.container: AppContainer` — created in `onCreate`.
  - `object Routes { const val EXPLORE = "explore"; const val RECIPE = "recipe/{id}"; const val LIBRARY = "library"; fun recipe(id: String) = "recipe/${java.net.URLEncoder.encode(id, "UTF-8")}" }`.
  - `@Composable fun CuppaApp(container: AppContainer)` — `enableEdgeToEdge()` is called by `MainActivity`; this composable owns the `NavHost`, the `Shell` and the width provider.
  - `@Composable fun Shell(currentRoute: String?, onNavigate: (String) -> Unit, content: @Composable () -> Unit)` — header with the wordmark and the primary nav: a `NavigationBar` when `LocalCuppaWidth` is compact, a `NavigationRail` at medium and expanded; `Scaffold` padding with `WindowInsets.safeDrawing`, and the brewer's rule **not** rendered here (it belongs to content).
  - `RoomLibraryRepository(database: CuppaDatabase, curatedIds: suspend () -> List<String>)`.

- [ ] **Step 1: Write the failing tests**

`LibraryWriteTest.kt` gains:
- **Lazy curated ids:** a repository built with a counting `suspend` provider is constructed without calling it; `readLibrary()` does not call it; `setFavorite("latte", true, 0)` calls it exactly once and still returns `Ok(1)`.

`ShellTest.kt` (androidTest) covers:
- At compact width the primary nav is a `NavigationBar` with the labels "Explore" and "My recipes"; at expanded width it is a `NavigationRail` with the same labels.
- Tapping "My recipes" navigates to `library`; the header still shows the wordmark.
- From `recipe/{id}`, the system Back pops to `explore` — asserted through `navController.currentBackStackEntry?.destination?.route`.
- A malformed route id (`recipe/%zz`) shows the not-found copy instead of crashing.

- [ ] **Step 2: Run them to verify they fail**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.navigation.ShellTest" --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Change the repository to a lazy curated-id provider**

`RoomLibraryRepository` takes `curatedIds: suspend () -> List<String>`; `setFavorite` and `applyImport` call it inside the transaction they already run in. Update `LibraryReadTest` and `LibraryWriteTest` to pass `{ curated }`. This is the only change to plan C's code, and the existing 18 instrumented repository tests must still pass.

- [ ] **Step 4: Implement the container, the shell and the routes**

`AppContainer` builds the database through `CuppaDatabase.build(context)`, the catalog through `CatalogRepository.create(context)`, the repository through `RoomLibraryRepository(database) { (catalog.curatedIds() as Result.Ok).value }`, and both stores through their `create(context)`. Its `viewModelFactory` is a hand-written `ViewModelProvider.Factory` that switches on the requested `ViewModel` class; no DI framework, per doc 04.

`MainActivity` calls `enableEdgeToEdge()`, sets the status/navigation bar appearance from the resolved scheme, and renders `CuppaApp(container)`. `Shell` computes the width from `BoxWithConstraints` and provides `LocalCuppaWidth`; the nav uses `NavigationBar` below 600 dp and `NavigationRail` at 600 dp and above. Route ids are decoded and validated before lookup; an invalid id renders the not-found state rather than a crash.

Add every chrome string to `res/values/strings.xml`: "Explore", "My recipes", "Settings", "Cuppa", "Recipes", "No recipes match these filters.", "Reset filters", "No favorites yet.", "Show all recipes", "No custom recipes yet", "Recipe not found", "Couldn't load your saved data.", and the seeded-recipes sentence.

- [ ] **Step 5: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.navigation.ShellTest" --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.data.repository.LibraryWriteTest" --console=plain
```

Expected: both PASS, and the read suite still passes.

- [ ] **Step 6: Commit**

```powershell
git add android/app/src/main android/app/src/androidTest
git commit -m "feat(android): add the composition root, shell and navigation"
```

## Task 4: The Explorer

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/explorer/ExplorerState.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/explorer/ExplorerViewModel.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/explorer/ExplorerScreen.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/explorer/FeaturedSpread.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/explorer/RecipeCard.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/explorer/ExplorerFilters.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/ui/explorer/ExplorerStateTest.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/ui/explorer/ExplorerScreenTest.kt`

**Interfaces:**
- Consumes: `CatalogRepository`, `LibraryRepository`, `LibrarySnapshot` from plan C; `RecipeWire`, `CustomRecipe`, `Recipe`, `RecipeWire.toDomain()` from plan A; the components from Task 2.
- Produces:
  - `enum class CategoryFilter { ALL, ESPRESSO, POUR_OVER }`, `enum class TemperatureFilter { ALL, HOT, ICED }`.
  - `data class ExplorerFilters(val category: CategoryFilter = ALL, val temperature: TemperatureFilter = ALL, val favoritesOnly: Boolean = false)`.
  - `fun sortLibrary(curated: List<RecipeWire>, custom: List<CustomRecipe>): List<RecipeWire>` — curated in catalog order, then custom by `updatedAt` descending, ties by id ascending; exactly `web/src/core/library.ts`.
  - `enum class ZeroState { NONE, NO_MATCHES, NO_FAVORITES }`.
  - `data class ExplorerContent(val featured: RecipeWire?, val results: List<RecipeWire>, val zeroState: ZeroState, val favoriteIds: Set<String>, val revision: Long, val storageUnreadable: Boolean)`.
  - `fun explorerContent(curated: List<RecipeWire>, custom: List<CustomRecipe>, favoriteIds: List<String>, filters: ExplorerFilters): ExplorerContent` — pure.
  - `sealed interface ExplorerUiState { data object Loading; data class Ready(val content: ExplorerContent); data class Failed(val message: String) }`.
  - `class ExplorerViewModel(catalog: CatalogRepository, library: LibraryRepository) : ViewModel()` with `val state: StateFlow<ExplorerUiState>`, `fun setCategory(...)`, `fun setTemperature(...)`, `fun setFavoritesOnly(...)`, `fun clearFilters()`, `fun toggleFavorite(id: String)`.

- [ ] **Step 1: Write the failing tests**

`ExplorerStateTest.kt` (JVM unit test) covers, using records built through `validateCustomRecipe` and the real bundled catalog read from the unit-test classpath (`shared/recipes.json` is on it):
- `sortLibrary` keeps catalog order, then custom by `updatedAt` descending, and breaks an `updatedAt` tie by id ascending.
- The default filters produce the featured `hoffmann-ultimate-v60` and all 18 curated recipes.
- Any non-default filter removes the featured spread.
- Category, temperature and favourites are ANDed.
- An empty result with `favoritesOnly` and no favourites is `NO_FAVORITES`; an empty result otherwise is `NO_MATCHES`; a non-empty result is `NONE`.
- A custom recipe appears in the merged list after every curated recipe.

`ExplorerScreenTest.kt` (androidTest) covers:
- The default state renders the featured spread, the two filter groups, "Recipes" and a result count of 18.
- **Review Focus 2:** at compact width the grid is one column, at medium two, at expanded three — asserted by the grid's `columns` count exposed through a test tag.
- Choosing "Pour-Over" leaves only pour-over recipes and removes the featured spread; "Reset filters" restores the default state.
- "Favorites only" with no favourites shows "No favorites yet." and "Show all recipes".
- **Review Focus 3:** tapping a card's favourite control with a repository whose revision has moved writes nothing and leaves the control unchecked; with an unreadable library the control is disabled and the storage notice is shown.
- Card titles are not truncated at a 200 % font scale — assert the title node has no `TextOverflow.Ellipsis` in its style and that the card grows.

- [ ] **Step 2: Run them to verify they fail**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ExplorerStateTest' --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.explorer.ExplorerScreenTest" --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the state, the ViewModel and the screen**

`ExplorerState.kt` is pure and mirrors `Explorer.tsx` plus `sortLibrary`. The featured spread is the regular 5:7 leading-text / trailing-illustration split with a 24 dp gap at medium and expanded, stacking copy then visual at compact; it uses `LinenTexture(fiber = true)` on the plate only. Filters are two `Segmented` radio groups ("All", "Espresso & milk", "Pour-over" and "All", "Hot", "Iced"), a "Favorites only" toggle and a "Reset filters" action, with no search. The grid is a `LazyVerticalGrid` with 1/2/3 columns from `LocalCuppaWidth`, full-span featured and headers, and no nested vertical scrolling.

`ExplorerViewModel` loads the catalog and observes the library, combines them into `ExplorerContent`, and exposes the filter state. `toggleFavorite` reads the current revision from the last snapshot, calls `library.setFavorite(id, !isFavorite, revision)` and, on a stale-revision or unreadable-library failure, refreshes from the repository and leaves the control honest — it never flips the checkmark optimistically and then leaves it wrong.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*ExplorerStateTest' --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.explorer.ExplorerScreenTest" --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/ui/explorer android/app/src/test android/app/src/androidTest
git commit -m "feat(android): add the explorer screen"
```

## Task 5: The recipe detail

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/DoseState.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/RecipeViewModel.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/RecipeDetailScreen.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/RecipeHeader.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/AtAGlance.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/ScaleCalculator.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/PourSchedule.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/ShotSpec.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/StepList.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/ProvenanceDisclosure.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/recipe/Labels.kt`
- Create: `android/app/src/test/java/com/cuppa/coffee/ui/recipe/DoseStateTest.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/ui/recipe/RecipeDetailTest.kt`

**Interfaces:**
- Consumes: `DOSE_BOUNDS_TENTHS`, `parseQuantity`, `scaleRecipe`, `ScaledRecipe` from plan A; `formatTenths`, `formatRatio`, `formatClock` from plan A; `CatalogRepository`, `LibraryRepository` from plan C; the components from Task 2.
- Produces:
  - `sealed interface DoseDraft { data class Valid(val tenths: Int); data object Format; data object Range }`.
  - `fun parseDoseDraft(text: String, category: Category): DoseDraft`, `fun stepDose(appliedTenths: Int, direction: Int, category: Category): Int` (half-gram steps, clamped), `fun doseRangeCopy(category: Category): String` — exactly `web/src/components/recipe/dose.ts`.
  - `data class DoseState(val appliedTenths: Int, val draft: String, val draftResult: DoseDraft, val stale: Boolean)`.
  - `object Labels { fun category(category: Category): String; fun temperature(temperature: Temperature): String; fun brewer(brewer: Brewer): String; fun grind(grind: Grind): String; fun provenance(kind: ProvenanceKind): String }` — the same words as `web/src/components/labels.ts`.
  - `sealed interface RecipeUiState { data object Loading; data class Ready(val recipe: Recipe, val scaled: ScaledRecipe, val dose: DoseState, val isFavorite: Boolean, val revision: Long, val storageUnreadable: Boolean); data object NotFound }`.
  - `class RecipeViewModel(id: String, catalog: CatalogRepository, library: LibraryRepository) : ViewModel()` with `val state: StateFlow<RecipeUiState>`, `fun setDraft(text: String)`, `fun step(direction: Int)`, `fun resetDose()`, `fun toggleFavorite()`.
  - `@Composable fun ProvenanceDisclosure(sources: List<Source>, onOpen: (String) -> Unit)` — the source rows are buttons that call `onOpen` only after `isValidHttpUrl` passes.

- [ ] **Step 1: Write the failing tests**

`DoseStateTest.kt` (JVM unit test) covers:
- `parseDoseDraft("18")` is `Valid(180)`; `"18.5"` is `Valid(185)`; `""`, `"abc"`, `"1.234"` are `Format`; a value below the category minimum or above its maximum is `Range`.
- `stepDose` moves in half-gram steps and clamps at both bounds.
- `doseRangeCopy` reads like `"15–22 g"` for pour-over.
- A draft that is not `Valid` leaves `appliedTenths` untouched and sets `stale = true`; a valid draft clears `stale`.

`RecipeDetailTest.kt` (androidTest) covers:
- A curated recipe renders the title, the brewer's rule **below the title**, the at-a-glance figures, the preparation and assembly lists and the provenance disclosure — and no second rule anywhere on the screen.
- A custom recipe renders the same sections and its provenance label.
- **Review Focus 4:** typing `"1"` into the dose field marks the preview stale and leaves the figures at the base dose; typing `"20"` applies it and updates the pour targets; the ±0.5 g stepper clamps at the category maximum; "Reset dose" returns to the base.
- A malformed id shows "Recipe not found" with a link back to Explore.
- **Review Focus 5:** tapping a source opens an `ACTION_VIEW` intent only for a valid http(s) URL; an invalid URL shows the error copy and opens nothing; a device with no browser shows the "no app can open this link" copy instead of crashing.

- [ ] **Step 2: Run them to verify they fail**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*DoseStateTest' --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.recipe.RecipeDetailTest" --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the detail screen**

Structure follows doc 03: title/method/temperature → figures and ratio calculator → preparation/schedule/assembly → attribution. At a glance shows brew water and ice separately and discloses an optional water estimate; espresso shows yield and only the ingredients that apply. Pour targets show both the cumulative grams and this pour's grams; action rows show neither. Numbers are right-aligned in stages and calculator rows. The dose field is an `OutlinedTextField` with a decimal keyboard as a hint only, parsed by `parseDoseDraft` on change; the error appears on blur or on a start attempt, and the preview is marked stale whenever the draft is invalid. The sticky compact start area is **not** rendered in this plan.

The source link uses an explicit tapped `Intent(Intent.ACTION_VIEW, Uri.parse(url))`, guarded by the URL predicate plan B already provides, wrapped in `try`/`catch (ActivityNotFoundException)`.

- [ ] **Step 4: Run the tests to verify they pass**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*DoseStateTest' --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.recipe.RecipeDetailTest" --console=plain
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add android/app/src/main/java/com/cuppa/coffee/ui/recipe android/app/src/test android/app/src/androidTest
git commit -m "feat(android): add the recipe detail screen and dose calculator"
```

## Task 6: The library list

**Files:**
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/library/LibraryViewModel.kt`
- Create: `android/app/src/main/java/com/cuppa/coffee/ui/library/LibraryScreen.kt`
- Create: `android/app/src/androidTest/java/com/cuppa/coffee/ui/library/LibraryScreenTest.kt`

**Interfaces:**
- Consumes: `LibraryRepository`, `LibrarySnapshot` from plan C; `sortLibrary` from Task 4; the components from Task 2.
- Produces:
  - `sealed interface LibraryUiState { data object Loading; data class Ready(val recipes: List<RecipeWire>, val favoriteIds: Set<String>, val revision: Long, val storageUnreadable: Boolean) }`.
  - `class LibraryViewModel(library: LibraryRepository) : ViewModel()` with `val state: StateFlow<LibraryUiState>` and `fun toggleFavorite(id: String)`.
  - `@Composable fun LibraryScreen(state: LibraryUiState, onOpen: (String) -> Unit, onToggleFavorite: (String) -> Unit)`.

- [ ] **Step 1: Write the failing test**

`LibraryScreenTest.kt` (androidTest) covers:
- An empty library shows "No custom recipes yet" and no cards. The "Add recipe" call to action is **not** rendered in this plan.
- Two custom recipes render newest-first, each card linking to its detail route.
- An unreadable library shows the storage notice and disables the favourite controls.
- Tapping a card opens `recipe/{id}` for that id.

- [ ] **Step 2: Run it to verify it fails**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.library.LibraryScreenTest" --console=plain
```

Expected: FAIL — unresolved references.

- [ ] **Step 3: Implement the library screen**

The list reuses `RecipeCard` from Task 4 so the two grids cannot drift. The state is the observed `LibrarySnapshot`; an unreadable row is reported through `StorageNotice` and the favourite controls are disabled, with no delete action offered — deletion arrives with plan E's confirmation dialog.

- [ ] **Step 4: Run the test to verify it passes**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.cuppa.coffee.ui.library.LibraryScreenTest" --console=plain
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
git add android/app/src/main/java/com/cuppa/coffee/ui/library android/app/src/androidTest
git commit -m "feat(android): add the library list screen"
```

## Definition of done

- The six doc 04 font files and the three OFL licences are in the repo, and an instrumented test proves each font resolves and that figures are tabular.
- Every doc 01 colour, type size, spacing value, radius, shadow and motion duration is pinned by a unit test.
- The shell chooses a `NavigationBar` or a `NavigationRail` from the available width, and the Explorer grid is 1/2/3 columns at compact/medium/expanded.
- The brewer's rule appears below the recipe title on detail and nowhere else on that screen, and is hidden from assistive technology.
- A favourite toggle writes through the revision-checked repository and never leaves a checkmark the database does not have.
- The dose field never turns partial input into applied state, and the preview is marked stale while the draft is invalid.
- A source link is validated before the intent and degrades to an error when no app can open it.
- All five Review Focus tests exist and pass.
- No library was added beyond doc 04's block, and no file outside `android/` and this plan document has been changed.
