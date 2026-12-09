# 05 — iOS native specification and Mac-free CI

## Product surface

iOS 17.0+ (SwiftData baseline), Swift 6 language mode, SwiftUI App lifecycle, Foundation, SwiftData, UserNotifications, AVFoundation, UIKit only where needed, no package dependencies. Universal device family `1,2` (iPhone/iPad); preserve safe-area and large-text navigation. SwiftUI `TabView` (Explore, My recipes, Settings), independent `NavigationStack` path per tab, full-screen cover for Brew on compact, roomy sheet/inline navigation on expanded with equivalent buttons. `Route` enum `.recipe(id)`, `.newRecipe(sourceID: String?)`, `.editRecipe(id)`, `.brew`; ID validation before repository. Keep tab selection on return; dismissing brew does not stop a session. Expose Return to brew in tab navigation wherever running/paused. Initial launch checks snapshot but does not open an overlay unsolicited.

```text
ios/Cuppa/
  App/{CuppaApp,RootView,Route,AppDelegate}.swift
  Core/{WireModels,Validation,Scaling,TimerReducer,Backup}.swift
  Data/{CatalogLoader,LibraryModels,LibraryRepository,SessionStore,SettingsStore}.swift
  Features/{Explorer,Recipe,Brew,Library,Editor,Settings}/
  Design/{Tokens,Typography,Parchment,Controls,Icons}.swift
  Resources/{Info.plist,PrivacyInfo.xcprivacy,Fonts,Assets.xcassets,Cues}/
ios/CuppaTests/{CatalogTests,ScalingTests,TimerTests,LibraryTests}.swift
```

- `Bundle.main.url(forResource:"recipes",withExtension:"json")`; validate once off-main, expose seed unavailable state (doc 00). `@MainActor @Observable` app/session UI state, injected `ModelContainer`/repositories and clocks, compose pure reducers from `Core`. Use structured concurrency; import parser and byte I/O off-main with `Sendable` DTOs. No `contains` checks on display labels for routing or category.
- **My recipes tab reachability.** The library tab is the second `NavigationStack` (`LibraryView`) and lists three sections in order: `My recipes` (custom, editable/deletable), `Saved from stock` (favorited stock IDs, shown only when non-empty) and a collapsible `Stock recipes` section listing every bundled recipe. Every row is a `NavigationLink` to the same `RecipeDetail`, so a stock recipe's `Duplicate` action is reachable from this tab without going through Explore. Deleted or unknown favorite IDs are ignored, and the section order is asserted by `LibraryView.sections(custom:stock:favorites:)` in `CopyTests`.
- Explorer filters/featured/order, layout widths, calculator, detail content and edit validations match docs 01–03. Use `LazyVGrid` 1/2/3 fixed columns for available width, 7:5 detail layout on expanded, source section `DisclosureGroup` with checked links, data labels and numeric claims unchanged. Use `.accessibilityElement(children: .combine)` for descriptive groups, separate favorite control; `accessibilityAddTraits(.isHeader)`; dedicated announcements only for cue/state changes. Use `.monospacedDigit()` with the Plex face, separate typed spans for measurements, `@ScaledMetric`/`.custom(relativeTo:)` as doc 01. Use `@Environment(\.accessibilityReduceMotion)` and high-contrast environment; eye/ear/Touch feedback not prerequisites for a valid brew. Override `.preferredColorScheme(.dark)` unconditionally: the app has one navy glass appearance and does not follow the system light/dark setting. There is no theme control and no user selection. Real files in `Fonts/` use filenames listed in Info.plist below, with Google OFL notices alongside. Source URLs via `openURL` on explicit tap only. Duplicate uses new ID after save; no write while editing stock.
- **Recipe chrome is localized, recipe data is not.** Viewer-facing copy on recipe detail, the library list and the editor (headings, quantity and time labels, dose stepper, `Duplicate`, `Start guided brew`, delete confirmation, empty/action notes) goes through `RecipeCopy` in `Core/RecipeCopy.swift`. Each entry is an explicit-key `NSLocalizedString` lookup (`Bundle.main.localizedString(forKey:value:table:)` with `table: "RecipeCopy"`, because the default `Localizable` table would never find this catalog and would silently fall back to the key) backed by `Resources/RecipeCopy.xcstrings` (`sourceLanguage: en`, 40 keys, `manual` extraction), which the generated resources phase compiles into the app bundle (Xcode rejects a catalog placed inside an `.lproj`). Stock titles, summaries, instructions and stage labels come from `shared/recipes.json` and are never passed through the catalog. Static copy carries no `%` verb; the dose, delete-confirmation and brew-time helpers are the only format keys (`Coffee dose: %@ g`, `Delete %@ and its favorite? This cannot be undone.`, `Time %@`) and are filled with `String(format:arguments:)` after lookup. `CopyTests` asserts each key exists, carries exactly one `%@` where expected, and resolves to the same text through the app bundle; it reads the compiled `RecipeCopy.strings` from the bundle's `.lproj` (or the copied `.xcstrings` source when a build does not compile it), so a missing catalog fails CI. Add an `xx.lproj`/extra catalog language only when a translation is actually supplied.
- **Dynamic Type.** Headings, time, target and ingredient values use `.custom(_:relativeTo:)` or semantic fonts plus `fixedSize(horizontal: false, vertical: true)` and `multilineTextAlignment`, so a long title, quantity or `m:ss` stage heading wraps instead of truncating at accessibility sizes; calculator/directions are the same column on compact width and only split 7:5 at ≥960 pt. Section headings cap at `.accessibility3` so navigation stays reachable. The heavy title keeps its display face below the default size and the surrounding `Text` views carry the accessibility traits/announcements. Runtime rendering at largest sizes was not exercised on a physical device in this pass.
- **Editor focus and errors are per field.** `RecipeEditor` uses one `@FocusState` keyed by `RecipeEditor.Field` (title, summary, dose, hot water, preparation/assembly index, method key, per-stage UUID) and a `[Field: String]` error map. Validation runs field-by-field, then maps `ValidationError.path` values to their field via `RecipeEditor.field(for:)`; saving focuses the first failing field and shows the message beside it. The dose and hot-water fields run through `DoseField.clamp`, a conservative filter that removes only characters that can never be legal (further separators, further fraction digits, a leading separator). Legal text and text still being typed (`18`, `18.5`, `18,5`, `123`, `18.`) is never altered; range limits stay in validation so nothing legal is silently truncated. Surrounding whitespace is not part of a dose, so a legal dose comes back trimmed (`" 18"` and `"18 "` both clamp to `18`), which is what `parse` already did before it read the number. `Duplicate` uses a new ID after save; no write while editing stock.

## SwiftData, files and privacy

- Versioned `CuppaSchemaV1` (`Schema.Version(1,0,0)`) and `CuppaMigrationPlan` with empty stage list until a migration exists. `ModelConfiguration("CuppaLibrary", schema: schema, cloudKitDatabase: .none)` on Application Support. Models: `CustomRecipeEntity { @Attribute(.unique) var id: String; var createdAt: String; var updatedAt: String; var recipeJSON: Data }`, `FavoriteEntity { @Attribute(.unique) var recipeId: String }`, `LibraryMetaEntity { @Attribute(.unique) var key: String; var revision: Int64 }` with singleton key `"library"`, initial revision zero. JSON is validated custom wire DTO; duplicate query metadata must equal decoded JSON. Manual favorite relationship because bundled IDs have no model row. Sort by canonical timestamp desc / ASCII ID asc in repository (not localized comparison). Initialize/fetch in one main-actor repository; all commits in dedicated `ModelContext` with `autosaveEnabled = false`, revision/freshness checks before any mutations, one `save()` or `rollback()` on error; publish fresh coherent snapshot only after successful save. Use no SwiftData implicit upsert for conflict policy: fetch by ID then explicitly mutate/insert. No automatic store destruction on open failure; present recovery state, manual reset confirm. Start in-memory store when explicitly chosen or for tests; do not mislabel it persistent.
- `UserDefaults` keys `cuppa.sound.v1`, `cuppa.haptics.v1`, `cuppa.backgroundCues.v1` defaults true/true/false. The app has one appearance and no theme key; a stored `cuppa.theme.v1` from an older build is ignored and never read. Save validated session blob atomically to Application Support `cuppa-session-v1.json` (private file); settings and session excluded from manual backup. No iCloud/CloudKit and no remote analytics; the only networking is the opt-in account lane below, and an unconfigured or signed-out build makes no request it does not need. Include Apple-required privacy manifests with UserDefaults reason `CA92.1` (app-owned data) and declarations consistent with actual code; release review also checks font licenses, App Privacy answers, and privacy/support URLs entered in App Store Connect. The app does not use iCloud/CloudKit for sync; the account lane is separate, opt-in and manual-first; do not promise OS/device backups are disabled.
- Export via `.fileExporter` and `FileDocument` using `UTType.json`; pre-encode canonical bytes and default filename (without redundant extension). Import via `.fileImporter` restricted to `.json`; use `startAccessingSecurityScopedResource`, balance on success and run coordinated read for provider URL, bound read at 2 MiB + 1; close before showing preview. Confirm merges as doc 02; no photo/file permissions, no persistent bookmark, no access beyond selected file. Inability to save provider file never modifies library.

## Accounts and sync

Optional Supabase accounts (email + password) sync **custom recipes and their favourites only**; stock recipes, settings and brew sessions never leave the device. The lane mirrors Android `LibrarySync.kt`/`Merge.kt` and the web `mergeForArrival` so all three platforms resolve the same library the same way. Signed-out by default; nothing is sent until the user signs in. A silent merge on arrival with **no summary screen and no Accept step**: later `updatedAt` wins, an exact tie keeps the device copy, additions only, the favourite union is limited to resolvable ids, and a deletion is honoured only for ids in `lastSyncedIds`.

- `ios/Cuppa/Sync/` holds `SyncContracts` (request/reply/transport/status, `LibraryRecord`, `LibrarySnapshot`, `SyncWire`), `SupabaseAuth`, `ArrivalMerge`, `LibrarySync`, `AccountFile` and `AccountStore`. `CuppaTests/SyncTests.swift` runs 18 tests against a fake transport, so no test reaches Supabase. `LibraryStore` gained `snapshot` and `applyArrival`.
- Sync cycle: pull -> merge -> write -> push, guarded by `?revision=eq.N` with `Prefer: return=representation`; an empty reply array means refused, with one retry after a fresh pull. A 401 refreshes the access token once; a 429 on refresh is `.offline` with the session kept; any other refresh failure signs out. A failed sync never touches the device library.
- Wiring: `RootView` owns `AccountStore`, sets `curatedIds` from the loaded catalog, refreshes on launch and on `scenePhase == .active`; `LibraryView` (delete), the editor (save) and favourites push after the local write. Settings has sign in, create account, sync now and sign out, one non-blocking status sentence, and one sentence per refusal.
- Config seam: `ios/Config/Supabase.xcconfig` is committed with empty defaults and `#include? "Supabase.local.xcconfig"`; `scripts/build-ipa.sh generate` writes that ignored companion from the repo-root `.env.local` (`//` becomes `/$()/` because xcconfig treats `//` as a comment), and `Info.plist` exposes `CuppaSupabaseURL`/`CuppaSupabaseAnonKey`. A hosted checkout has no `.env.local`, so CI builds unconfigured, the app reports accounts unavailable and makes no request. No secret is tracked in any file.
- The account session and synced ids live in Application Support `cuppa.account.v1` via `AccountFile`, apart from settings, the library and the brew session, and are excluded from the manual backup.

## Guided brew and suspension

- Keep the screen awake while a brew is running or paused, matching the web and Android wake lock. `BrewStore` writes the idle timer through an injectable `setIdleTimerDisabled` seam (default `{ UIApplication.shared.isIdleTimerDisabled = $0 }`); it is disabled while `active` (running or paused) and re-enabled on finish, reset and when no session is active, including a restored running brew. `TimerTests` covers the lifecycle and the restored-running case by injecting a recorder, so no test touches the real `UIApplication`.
- Use `ContinuousClock` elapsed for live in-process sleep-aware timing (`Instant` not serialized). On relaunch use doc 00 wall fallback; no guessed comparison across launches. While view visible use cancellable task with injected clock; reducer determines elapsed; state changes save snapshot, ScenePhase inactive/background saves anchor (no per-tick disk). Use SwiftUI `UIApplicationDelegateAdaptor` to install `UNUserNotificationCenterDelegate` before opening; callbacks route through shared controller. No background modes, fake audio loops, background tasks for exact cues, or Live Activity requirement. System can suspend app immediately; use local notifications when opted in, not a background Swift timer.
- On opt-in request notification `.alert` and `.sound` with visible system prompt; denied/revoked → foreground only with explanation including Settings link. Prepare future requests while app is active on Start/Resume (not only on suspension); one ID `cuppa.<sessionId>.<boundaryIndex>` per remaining boundary, interval `max(1, remainingMs / 1000)` from scheduled time, at most 20 future requests for one pour-over. Prefer `UNTimeIntervalNotificationTrigger`; no exact-delivery guarantee (Focus/summary/system scheduling). Await adds in serialized context and recheck generation to remove stale requests if a pause/reset occurs during scheduling. Cancel matching IDs on Pause/Reset/Finish and on session replacement; clear owned stale delivered items on active reconciliation or reset, never third-party notification identifiers. Use current stage label, no sensitive freeform instruction body; finish text appropriate to method. A notification tap reopens the session **only** while this device still owns the same live session: `BrewStore.ownsNotification(_:snapshot:)` accepts the identifier prefix `cuppa.<sessionId>.` only when `snapshot.state` is `running` or `paused`. Reset, finish, a replaced session, a foreign identifier or a nil snapshot are rejected and nothing is presented — in particular a nil snapshot never opens an empty brew. A missing/ended session routes to nothing rather than starting or presenting a session; no new session is ever created from a tap. `prepare` always builds a clean snapshot (fresh session ID, `idle`, zero elapsed), so an ended or reset session never carries its state into the next one and Start is never blocked by a `finished` snapshot left behind. `TimerTests` covers reset, finish, stale-session and no-session taps. Re-enable/disable while running reconciles and only schedules future events.
- If active in foreground, delegate returns `[]` so system notification is not presented and controller owns one eligible cue; no catch-up after suspension. Foreground tones from bundled short WAVs (matches doc 03), `AVAudioSession` `.ambient` (respects Silent Mode, no background audio entitlement), `UIImpactFeedbackGenerator(style: .soft)` for stage and `UINotificationFeedbackGenerator(.success)` on finish; no cues when disabled. Notification sound `.default` when sound enabled; background haptics are controlled by iOS, not the app. Explain “Notifications may be delayed or silenced. Watch your scale.” Paused time never advances; restore and background transitions do not play retrospective cues; cancel/suppress boundary work if snapshot is stale.

## XcodeGen: exact `ios/project.yml`

Only this file is authoritative; `.xcodeproj` is generated and ignored. Put all files at the specified paths before the first build. Each test JSON from `../shared/fixtures` needs a distinct basename; XcodeGen's resource build phase copies them as individual bundle resources. Unit tests are hosted in the app target and may load the seed through the app bundle. Put `AppIcon` and a universal primary icon in `Assets.xcassets`; release must contain the store icon with no alpha. Product bundle ID in example must exactly match operator's owned App ID; replace consistently before signing (`project.yml`, both CI values, App Store Connect, profile; test suffix follows new ID).

```yaml
name: Cuppa
options:
  minimumXcodeGenVersion: 2.44.1
  deploymentTarget:
    iOS: '17.0'
  createIntermediateGroups: true
  defaultConfig: Release
configs:
  Debug: debug
  Release: release
settings:
  base:
    SWIFT_VERSION: '6.0'
    MARKETING_VERSION: '1.0.0'
    CURRENT_PROJECT_VERSION: '1'
    TARGETED_DEVICE_FAMILY: '1,2'
    SUPPORTS_MACCATALYST: 'NO'
    SWIFT_EMIT_LOC_STRINGS: 'YES'
    KNOWN_REGIONS: en
targets:
  Cuppa:
    type: application
    platform: iOS
    sources:
      - path: Cuppa
        excludes: [Resources]
      - path: Cuppa/Resources
        excludes: [Info.plist]
        buildPhase: resources
      - path: ../shared/recipes.json
        buildPhase: resources
    settings:
      base:
        PRODUCT_BUNDLE_IDENTIFIER: com.cuppa.coffee
        GENERATE_INFOPLIST_FILE: 'NO'
        INFOPLIST_FILE: Cuppa/Resources/Info.plist
        ASSETCATALOG_COMPILER_APPICON_NAME: AppIcon
  CuppaTests:
    type: bundle.unit-test
    platform: iOS
    sources:
      - path: CuppaTests
      - path: ../shared/fixtures
        buildPhase: resources
    dependencies:
      - target: Cuppa
    settings:
      base:
        PRODUCT_BUNDLE_IDENTIFIER: com.cuppa.coffee.tests
        GENERATE_INFOPLIST_FILE: 'YES'
        TEST_HOST: $(BUILT_PRODUCTS_DIR)/Cuppa.app/$(BUNDLE_EXECUTABLE_FOLDER_PATH)/Cuppa
        BUNDLE_LOADER: $(TEST_HOST)
schemes:
  Cuppa:
    build:
      targets:
        Cuppa: all
        CuppaTests: [test]
    run:
      config: Debug
    test:
      config: Debug
      gatherCoverageData: true
      targets: [CuppaTests]
    archive:
      config: Release
```

`ios/Cuppa/Resources/Info.plist` keys (use plist types represented below; `UIAppFonts` entries are paths at **bundle root** with the resource mode above; assert in a test):

```yaml
CFBundleDevelopmentRegion: $(DEVELOPMENT_LANGUAGE)
CFBundleName: $(PRODUCT_NAME)
CFBundleDisplayName: Cuppa
CFBundleExecutable: $(EXECUTABLE_NAME)
CFBundleIdentifier: $(PRODUCT_BUNDLE_IDENTIFIER)
CFBundleInfoDictionaryVersion: '6.0'
CFBundlePackageType: APPL
CFBundleShortVersionString: $(MARKETING_VERSION)
CFBundleVersion: $(CURRENT_PROJECT_VERSION)
LSRequiresIPhoneOS: true
UILaunchScreen: {}
UISupportedInterfaceOrientations:
  - UIInterfaceOrientationPortrait
  - UIInterfaceOrientationLandscapeLeft
  - UIInterfaceOrientationLandscapeRight
UISupportedInterfaceOrientations~ipad:
  - UIInterfaceOrientationPortrait
  - UIInterfaceOrientationPortraitUpsideDown
  - UIInterfaceOrientationLandscapeLeft
  - UIInterfaceOrientationLandscapeRight
UIAppFonts:
  - PlayfairDisplay-Medium.ttf
  - PlayfairDisplay-SemiBold.ttf
  - Manrope-Regular.ttf
  - Manrope-Medium.ttf
  - Manrope-SemiBold.ttf
  - IBMPlexMono-Medium.ttf
```

## Cloud builds: shared script, hosted test job and opt-in signing

An **unsigned device IPA is only a package**. Stock iOS won't install it as-is. Free local sideloading tools may re-sign with a user's Apple ID/Personal Team and install on their own device (tool/device support, app limits, Developer Mode and usually short-lived signatures apply). This does not provide TestFlight or App Store distribution for free. Signed mode below exports an **App Store distribution** IPA: paid Apple Developer Program, registered Bundle ID, an Apple Distribution cert/private key and App Store Connect profile; not a direct device-install profile. Create an App Store Connect app record and upload the signed IPA separately (provider builds do not publish). Use unique ascending build numbers for each uploaded version across providers, not unrelated auto-run numbers. Check [Apple submission requirements](https://developer.apple.com/news/upcoming-requirements/) and [runner images](https://github.com/actions/runner-images) before release; update both provider pins together as needed. Below pins Xcode 26.5, system iOS device SDK, XcodeGen 2.44.1 with the release asset SHA checked. No simulator `*.app` masquerading as device IPA.

### `ios/scripts/build-ipa.sh` (copy block verbatim)

Use `bash ios/scripts/build-ipa.sh` from repository; optional Git executable bit not required. Archive and intermediates under ignored `ios/build/`; artifact only `ios/build/artifacts/*.ipa`. The script can be used on a real Mac too. Before preparing files, put `ios/build/`, `ios/Cuppa.xcodeproj/`, `*.p12`, `*.mobileprovision`, `*.p8` in `.gitignore`. GitHub and Codemagic call `generate` separately so they can prepare signing between generation and archive. No app behavior depends on a signing credential.

```bash
#!/usr/bin/env bash
set -euo pipefail
cd "$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mode="${1:?generate, unsigned or signed required}"
out="$PWD/build"
project="$PWD/Cuppa.xcodeproj"
if [[ "$mode" == generate ]]; then
  xcodebuild -version
  xcodegen_ver=2.44.1
  tool_dir="$(mktemp -d)"
  trap 'rm -rf "$tool_dir"' EXIT
  curl -fsSL --retry 3 -o "$tool_dir/xcodegen.zip" \
    "https://github.com/yonaskolb/XcodeGen/releases/download/$xcodegen_ver/xcodegen.zip"
  printf '%s  %s\n' a2e905fb68446e9bb4008cdfe2e13e3f176d0cbcca828b71770f8e53fca91b73 \
    "$tool_dir/xcodegen.zip" | shasum -a 256 -c -
  ditto -x -k "$tool_dir/xcodegen.zip" "$tool_dir"
  "$tool_dir/xcodegen/bin/xcodegen" generate --spec project.yml
  exit 0
fi
[[ -d "$project" ]] || { printf 'Run generate first\n' >&2; exit 1; }
mkdir -p "$out/artifacts"
common=(-project "$project" -scheme Cuppa -configuration Release -destination 'generic/platform=iOS' -derivedDataPath "$out/DerivedData")
case "$mode" in
  unsigned)
    stage="$(mktemp -d)"
    trap 'rm -rf "$stage"' EXIT
    xcodebuild "${common[@]}" CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO \
      CODE_SIGN_IDENTITY= CONFIGURATION_BUILD_DIR="$out/unsigned" build
    app="$out/unsigned/Cuppa.app"
    [[ -f "$app/Cuppa" && -f "$app/recipes.json" && ! -e "$app/embedded.mobileprovision" ]]
    xcrun lipo "$app/Cuppa" -verify_arch arm64
    xcrun vtool -show-build "$app/Cuppa" | grep -Eq 'platform IOS[[:space:]]*$'
    if codesign --display "$app" >/dev/null 2>&1; then
      # Some linker/toolchain combinations attach an ad hoc signature even
      # with project signing disabled. Strip only that kind of signature.
      codesign --display --verbose=4 "$app" 2>&1 | grep -Fx 'Signature=adhoc'
      codesign --remove-signature "$app/Cuppa"
    fi
    if codesign --display "$app" >/dev/null 2>&1; then
      printf 'Expected an unsigned device app\n' >&2
      exit 1
    fi
    mkdir -p "$stage/Payload"
    ditto "$app" "$stage/Payload/Cuppa.app"
    rm -f "$out/artifacts/Cuppa-unsigned.ipa"
    (cd "$stage" && /usr/bin/zip -qry "$out/artifacts/Cuppa-unsigned.ipa" Payload)
    ;;
  signed)
    : "${EXPORT_OPTIONS_PLIST:?Set EXPORT_OPTIONS_PLIST to an absolute plist path}"
    : "${CUPPA_BUILD_NUMBER:?Set a unique and increasing build number}"
    [[ "$CUPPA_BUILD_NUMBER" =~ ^[1-9][0-9]{0,17}$ ]]
    if [[ -n "${CUPPA_PROFILE_UUID:-}" ]]; then
      : "${CUPPA_TEAM_ID:?Missing Apple team ID}"
      common+=(CODE_SIGN_STYLE=Manual DEVELOPMENT_TEAM="$CUPPA_TEAM_ID"
        CODE_SIGN_IDENTITY='Apple Distribution' PROVISIONING_PROFILE_SPECIFIER="$CUPPA_PROFILE_UUID")
    fi
    xcodebuild "${common[@]}" CURRENT_PROJECT_VERSION="$CUPPA_BUILD_NUMBER" \
      -archivePath "$out/Cuppa.xcarchive" archive
    archived_app="$out/Cuppa.xcarchive/Products/Applications/Cuppa.app"
    [[ -f "$archived_app/embedded.mobileprovision" ]]
    stage="$(mktemp -d)"
    trap 'rm -rf "$stage"' EXIT
    xcodebuild -exportArchive -archivePath "$out/Cuppa.xcarchive" \
      -exportOptionsPlist "$EXPORT_OPTIONS_PLIST" -exportPath "$stage/export"
    shopt -s nullglob
    ipas=("$stage/export/"*.ipa)
    [[ ${#ipas[@]} -eq 1 ]]
    ditto -x -k "${ipas[0]}" "$stage/unpacked"
    app="$stage/unpacked/Payload/Cuppa.app"
    [[ -f "$app/recipes.json" ]]
    /usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Info.plist" | grep -Fx "${CUPPA_BUNDLE_ID:?Missing bundle ID}"
    /usr/libexec/PlistBuddy -c 'Print :CFBundleVersion' "$app/Info.plist" | grep -Fx "$CUPPA_BUILD_NUMBER"
    codesign --verify --strict --deep "$app"
    cp "${ipas[0]}" "$out/artifacts/Cuppa-AppStore.ipa"
    ;;
  *) printf 'Unknown mode %s\n' "$mode" >&2; exit 2 ;;
esac
```

### Root `codemagic.yaml`

In Codemagic connect the repository, select configuration via YAML. Register Apple Distribution cert and App Store provisioning profile in **Code signing identities** (upload cert with private key / profile, or let Codemagic fetch/generate with a team API integration). Use **App Store** profile for the bundle ID, not development/ad hoc. `xcode-project use-profiles` assigns profiles to the generated project and writes `$HOME/export_options.plist` by default. Grant access to signed builds only to trusted maintainers, protect the build branch, and set `CUPPA_BUILD_NUMBER` in an app-level secure variable group named `cuppa_release`; bump it before each signed build including retries after an upload. No `publishing` stanza; download artifacts. Unsigned workflow needs no secrets. See [Codemagic iOS signing](https://docs.codemagic.io/yaml-code-signing/signing-ios/) and [Xcode 26.5 image](https://docs.codemagic.io/specs-macos/xcode-26-5/).

```yaml
workflows:
  ios-unsigned:
    name: Cuppa unsigned device IPA
    instance_type: mac_mini_m2
    max_build_duration: 30
    environment:
      xcode: '26.5'
    scripts:
      - name: Generate project and build unsigned device IPA
        script: |
          set -euo pipefail
          bash ios/scripts/build-ipa.sh generate
          bash ios/scripts/build-ipa.sh unsigned
    artifacts:
      - ios/build/artifacts/Cuppa-unsigned.ipa
  ios-app-store:
    name: Cuppa signed App Store IPA
    instance_type: mac_mini_m2
    max_build_duration: 30
    environment:
      xcode: '26.5'
      groups:
        - cuppa_release
      ios_signing:
        distribution_type: app_store
        bundle_identifier: com.cuppa.coffee
      vars:
        CUPPA_BUNDLE_ID: com.cuppa.coffee
    scripts:
      - name: Generate project and apply matching profiles
        script: |
          set -euo pipefail
          bash ios/scripts/build-ipa.sh generate
          xcode-project use-profiles --project ios/Cuppa.xcodeproj --archive-method app-store \
            --custom-export-options='{"manageAppVersionAndBuildNumber":false}'
      - name: Archive and export Apple-signed IPA
        script: |
          set -euo pipefail
          export EXPORT_OPTIONS_PLIST="$HOME/export_options.plist"
          test -f "$EXPORT_OPTIONS_PLIST"
          bash ios/scripts/build-ipa.sh signed
    artifacts:
      - ios/build/artifacts/Cuppa-AppStore.ipa
```

### `.github/workflows/ios-build.yml`

The committed workflow is **test-only plus an unsigned artifact**. It has no signing step, no secrets and no signed-IPA job: a push to `ios` (or a PR touching `ios/**`, `shared/**` or the workflow) runs XcodeGen, unit tests on the newest installed iPhone simulator, an `xcresulttool` assertion, and `bash ios/scripts/build-ipa.sh unsigned`. **Signed App Store export remains opt-in and unverified**: the `signed` mode in `build-ipa.sh` and the template block below are documented targets, not something CI has executed, and no device or signing verification is claimed anywhere in this repo. If signed export is ever enabled, add it as a separate `workflow_dispatch` job under a protected GitHub Environment named `ios-distribution` with required reviewers and restricted deployment branches, and secrets `IOS_P12_BASE64`, `IOS_P12_PASSWORD`, `IOS_PROFILE_BASE64`, `IOS_TEAM_ID` (base64 with no line wraps: macOS `base64 -i file | tr -d '\n'`). Never on PRs, no third-party signing actions, no private key in checkout or artifacts. On macOS the profile must live under `~/Library/Developer/Xcode/UserData/Provisioning Profiles`.

Test proof is explicit: the test step writes `-resultBundlePath ios/build/CuppaTests.xcresult`, and a follow-up step reads
`xcrun xcresulttool get test-results summary --path ios/build/CuppaTests.xcresult` and fails unless `result == "Passed"`, `failedTests == 0`, and `totalTestCount == passedTests == EXPECTED_TESTS`. The bundle is uploaded with `if: always()` so a red run still carries its log. **`EXPECTED_TESTS` must be bumped in the same commit as any added or removed test method**; a silently skipped suite is then a build failure, not a green tick. Current value: 42.

```yaml
name: iOS simulator and unsigned IPA
on:
  workflow_dispatch:
  push:
    branches: [ios, main]
    paths: ['ios/**', 'shared/**', '.github/workflows/ios-build.yml']
  pull_request:
    paths: ['ios/**', 'shared/**', '.github/workflows/ios-build.yml']
permissions:
  contents: read
env:
  DEVELOPER_DIR: /Applications/Xcode_26.5.app/Contents/Developer
  EXPECTED_TESTS: '42'
jobs:
  verify:
    runs-on: macos-26
    timeout-minutes: 35
    steps:
      - uses: actions/checkout@v4
      - run: bash ios/scripts/build-ipa.sh generate
      - name: Test on an installed iPhone simulator
        run: |
          set -euo pipefail
          xcodebuild -project ios/Cuppa.xcodeproj -scheme Cuppa -showdestinations
          udid=$(xcrun simctl list devices available -j | python3 -c 'import json,sys; print(next(d["udid"] for runtime,devices in sorted(json.load(sys.stdin)["devices"].items(),reverse=True) if ".iOS-" in runtime for d in devices if d["name"].startswith("iPhone")))')
          rm -rf ios/build/CuppaTests.xcresult
          xcodebuild -project ios/Cuppa.xcodeproj -scheme Cuppa -destination "platform=iOS Simulator,id=$udid" \
            -parallel-testing-enabled NO CODE_SIGNING_ALLOWED=NO -resultBundlePath ios/build/CuppaTests.xcresult test
      - name: Assert the tests actually ran
        run: |
          set -euo pipefail
          bundle=ios/build/CuppaTests.xcresult
          xcrun xcresulttool get test-results summary --path "$bundle" > ios/build/test-summary.json
          cat ios/build/test-summary.json
          python3 - "$bundle" "$EXPECTED_TESTS" <<'PY'
          import json, subprocess, sys
          bundle, expected = sys.argv[1], int(sys.argv[2])
          summary = json.loads(subprocess.check_output(
              ["xcrun", "xcresulttool", "get", "test-results", "summary", "--path", bundle]))
          total, passed, failed = (summary.get("totalTestCount", 0),
                                   summary.get("passedTests", 0), summary.get("failedTests", 0))
          print(f"tests: total={total} passed={passed} failed={failed} result={summary.get('result')!r}")
          if summary.get("result") != "Passed" or failed:
              sys.exit(f"Test result was {summary.get('result')!r} with {failed} failure(s)")
          if total != expected or passed != expected:
              sys.exit(f"Expected exactly {expected} passing XCTest cases, xcresult reports "
                       f"{total} total and {passed} passed; update EXPECTED_TESTS in "
                       ".github/workflows/ios-build.yml with the real count")
          PY
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: Cuppa-xcresult
          path: ios/build/CuppaTests.xcresult
          if-no-files-found: warn
          retention-days: 7
      - run: bash ios/scripts/build-ipa.sh unsigned
      - uses: actions/upload-artifact@v4
        with:
          name: Cuppa-unsigned
          path: ios/build/artifacts/Cuppa-unsigned.ipa
          if-no-files-found: error
          retention-days: 14
```

The `signed` job below is an **unverified template**: it has never run in this repository, requires paid membership and real credentials, and must stay a separate opt-in `workflow_dispatch` job if adopted.

```yaml
  signed:
    if: github.event_name == 'workflow_dispatch' && inputs.build_signed
    runs-on: macos-26
    environment: ios-distribution
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@v4
      - name: Generate project
        run: bash ios/scripts/build-ipa.sh generate
      - name: Sign, archive and export App Store IPA
        env:
          P12_BASE64: ${{ secrets.IOS_P12_BASE64 }}
          P12_PASSWORD: ${{ secrets.IOS_P12_PASSWORD }}
          PROFILE_BASE64: ${{ secrets.IOS_PROFILE_BASE64 }}
          CUPPA_TEAM_ID: ${{ secrets.IOS_TEAM_ID }}
          CUPPA_BUILD_NUMBER: ${{ inputs.build_number }}
        run: |
          set -euo pipefail
          umask 077
          : "${P12_BASE64:?Missing certificate}"
          : "${P12_PASSWORD:?Missing certificate password}"
          : "${PROFILE_BASE64:?Missing profile}"
          [[ "$CUPPA_TEAM_ID" =~ ^[A-Z0-9]{10}$ ]]
          [[ "$CUPPA_BUILD_NUMBER" =~ ^[1-9][0-9]{0,17}$ ]]
          d="$(mktemp -d)"
          keychain="$d/build.keychain-db"
          installed=''
          cleanup() {
            security list-keychains -d user -s "$HOME/Library/Keychains/login.keychain-db" >/dev/null 2>&1 || true
            security delete-keychain "$keychain" >/dev/null 2>&1 || true
            if [[ -n "$installed" ]]; then rm -f "$installed"; fi
            rm -rf "$d"
          }
          trap cleanup EXIT
          keypw="$(openssl rand -hex 32)"
          printf '::add-mask::%s\n' "$keypw"
          printf '%s' "$P12_BASE64" | base64 -D > "$d/dist.p12"
          printf '%s' "$PROFILE_BASE64" | base64 -D > "$d/dist.mobileprovision"
          security create-keychain -p "$keypw" "$keychain"
          security set-keychain-settings -lut 21600 "$keychain"
          security unlock-keychain -p "$keypw" "$keychain"
          security import "$d/dist.p12" -k "$keychain" -P "$P12_PASSWORD" -T /usr/bin/codesign -T /usr/bin/security
          security set-key-partition-list -S apple-tool:,apple:,codesign: -s -k "$keypw" "$keychain" >/dev/null
          security list-keychains -d user -s "$keychain" "$HOME/Library/Keychains/login.keychain-db"
          security find-identity -v -p codesigning "$keychain" | grep -F 'Apple Distribution:'
          security cms -D -i "$d/dist.mobileprovision" > "$d/profile.plist"
          plist=/usr/libexec/PlistBuddy
          uuid="$($plist -c 'Print :UUID' "$d/profile.plist")"
          profile_name="$($plist -c 'Print :Name' "$d/profile.plist")"
          [[ "$uuid" =~ ^[0-9A-Fa-f-]{36}$ ]]
          [[ "$($plist -c 'Print :TeamIdentifier:0' "$d/profile.plist")" == "$CUPPA_TEAM_ID" ]]
          [[ "$($plist -c 'Print :Entitlements:application-identifier' "$d/profile.plist")" == "$CUPPA_TEAM_ID.$CUPPA_BUNDLE_ID" ]]
          [[ "$($plist -c 'Print :Entitlements:get-task-allow' "$d/profile.plist")" == false ]]
          if "$plist" -c 'Print :ProvisionedDevices' "$d/profile.plist" >/dev/null 2>&1; then
            printf 'App Store provisioning profile required, not device-bound\n' >&2; exit 1
          fi
          if [[ "$($plist -c 'Print :ProvisionsAllDevices' "$d/profile.plist" 2>/dev/null || true)" == true ]]; then
            printf 'App Store provisioning profile required, not Enterprise\n' >&2; exit 1
          fi
          profdir="$HOME/Library/Developer/Xcode/UserData/Provisioning Profiles"
          mkdir -p "$profdir"
          dest="$profdir/$uuid.mobileprovision"
          test ! -e "$dest"
          installed="$dest"
          cp "$d/dist.mobileprovision" "$installed"
          export CUPPA_PROFILE_UUID="$uuid" EXPORT_OPTIONS_PLIST="$d/export.plist"
          PROFILE_NAME="$profile_name" python3 - <<'PY'
          import os, plistlib
          e = os.environ
          with open(e['EXPORT_OPTIONS_PLIST'], 'wb') as f:
              plistlib.dump(dict(method='app-store-connect', destination='export',
                                 signingStyle='manual', teamID=e['CUPPA_TEAM_ID'],
                                 signingCertificate='Apple Distribution',
                                 manageAppVersionAndBuildNumber=False,
                                 provisioningProfiles={e['CUPPA_BUNDLE_ID']: e['PROFILE_NAME']}), f)
          PY
          bash ios/scripts/build-ipa.sh signed
      - uses: actions/upload-artifact@v4
        with:
          name: Cuppa-AppStore
          path: ios/build/artifacts/Cuppa-AppStore.ipa
          if-no-files-found: error
          retention-days: 14
```

## Build and release gate

1. From cloud macOS run generate then `xcodebuild -project ios/Cuppa.xcodeproj -scheme Cuppa -showdestinations`. Choose installed iOS simulator UDID, run `xcodebuild -project ios/Cuppa.xcodeproj -scheme Cuppa -destination 'platform=iOS Simulator,id=<UDID>' -parallel-testing-enabled NO CODE_SIGNING_ALLOWED=NO -resultBundlePath ios/build/CuppaTests.xcresult test`, then `xcrun xcresulttool get test-results summary --path ios/build/CuppaTests.xcresult` and confirm the summary reports an exact total of 22 passing XCTest cases (CI enforces this via `EXPECTED_TESTS`). Include SwiftData in-memory integration, fonts and resources test, timer fake clock, notification-tap regressions and all shared fixture cases. The hosted macOS workflow `.github/workflows/ios-build.yml` is test-plus-unsigned-artifact only; its `Cuppa-xcresult` and `Cuppa-unsigned` artifacts are the proof of a green run. Archive workflow is a separate device-arm64 gate; simulator success is not proof of IPA signing, and no device or signed run has been performed here.
2. Inside unsigned zip confirm `Payload/Cuppa.app/Info.plist`, `recipes.json`, fonts, icons, privacy manifest and app executable, no embedded profile; compare bundle reads on a re-signed dev/test device. **Signed export is opt-in and unverified**: `bash ios/scripts/build-ipa.sh signed` and the template job above have not run in this repository, so signature, profile, App Store Connect processing and TestFlight installs are all outstanding. If attempted later: paid Apple Developer Program, registered Bundle ID, Apple Distribution cert/private key and an App Store Connect profile (not a device-install profile), unique ascending build numbers, then upload with [Apple supported tools](https://developer.apple.com/help/app-store-connect/manage-builds/upload-builds/) or a later explicitly authorized CI publishing setup. No store upload in this handoff. These are templates to run after sources exist, not execution receipts.
