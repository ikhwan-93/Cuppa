# MEMORY - read this before anything else

You are an OpenCode agent continuing the **Cuppa** project (a coffee brewing app) on the
user's Windows PC. This file is the handoff. Read it fully, then act on
[Next actions](#next-actions) in order. Do not re-plan from scratch; the plan is settled
and the user has approved it. Do not ask questions already answered here.

The user speaks English. They want short, direct answers, no filler, and no approval
requests for work they already approved. They want a phone notification (`notify_phone`)
when something finishes or a decision is genuinely needed.

Write this file in ASCII only. Earlier attempts used arrows and em dashes and turned into
mojibake under PowerShell; use `->` and `-`.

---

## 1. Product and hard rules

- **Cuppa** brews coffee: web app (`web/`, Next.js), Android (`android/`), iOS (`ios/`
  branch in a worktree at `C:\Users\Ikhwan\.local\share\opencode\worktree\6b85ee\ios`).
- The **shared catalog** is `shared/recipes.json`, 24 recipes, single source of truth.
- Specs: `docs/00-ARCHITECTURE.md` through `docs/06-UNSLOP-QA-CHECKLIST.md`.
- **Never** change a recipe's weights, times or source labels. Flag problems with
  evidence instead (decided and implemented 2026-12-08, see section 5; one video watch open).
- Android: pinned exact dependency versions, no DI framework, TDD (failing test first),
  no new Gradle dependencies without the user's approval.
- **Never** stage or commit: `.env.local` (Supabase key), `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`
  (user's report, untracked by design), `android/.kotlin/`. `.github/workflows/ios-build.yml`
  is tracked on `main` now; never commit a stray empty copy over it.
- Leave `docs/superpowers/plans/2026-12-07-android-storage.md` alone; its changes are the user's.
- Git author is repo-local `ikhwan-93`, derived from the URL, never confirmed. Open item.
- **One writer per tree.** Two agents editing Android concurrently destroyed an hour of
  work; the file mtimes changed under me. If a file changes unexpectedly, stop and find
  out who is writing.

## 2. Accounts and sync

Supabase project `https://lxjpmaymlugefhiakbwj.supabase.co`. The publishable key is in
repo-root `.env.local` as `CUPPA_SUPABASE_ANON_KEY` (git-ignored, `sb_publishable_...`,
verified not `service_role`). Never print, copy or commit it.

User's decisions, all final:

| Question | Decision |
| --- | --- |
| Sign-in | Email + password |
| What syncs | Custom recipes and their favourites only |
| Two devices edit one recipe | Later `updatedAt` wins; exact tie keeps the device copy |
| First sign-in on a new device | Quiet merge. **No arrival summary screen, no Accept step** (user rejected it) |
| Email confirmation | Required; leave it that way |
| Web too? | Yes. This deliberately reverses doc 03's "no runtime network, no env vars" and doc 00's "no accounts or sync"; docs 00/03/06 must record it |

Design: `docs/superpowers/specs/2026-12-07-accounts-and-sync.md` (committed, `e7fe37a`).
Plan: `docs/superpowers/plans/2026-12-07-accounts-and-sync.md`. Schema:
`supabase/schema.sql`.

Server state: the user created `public.cuppa_library` and ran the first paste. Signed-out
reads are refused (401), which is correct. `cuppa_ping` exists (200). **The live table has no
`default auth.uid()` on `user_id`** - see "The insert default is missing" below. The user
re-ran `supabase/schema.sql` on 2026-12-08, which could not have fixed that. Verify with:

```sql
select column_default from information_schema.columns
where table_name = 'cuppa_library' and column_name = 'user_id';
```

Expect `auth.uid()`. Without it every client insert is refused by RLS, not by a missing key.

### Email confirmation - how to get one confirmed account

Supabase's built-in email sender only delivers to addresses that are members of the
project's organization team, and only 2 messages per hour. Any other address fails with
`email_address_not_authorized`. Three ways to get a confirmed account:

1. **Dashboard, no email needed (simplest for the test):** Authentication > Users > Add user
   > Create new user, tick **Auto Confirm User**, set the password.
2. **Confirm an existing unconfirmed user in the SQL editor:**
   `update auth.users set email_confirmed_at = now(), confirmed_at = now() where email = 'x';`
3. **Real confirmation link:** sign up with an address that is on the Supabase team, then
   click the link in the inbox (mind the 2-per-hour limit).

Confirm email stays ON - the user decided that. Turning it off would also break
forgot-password for non-team addresses.

### Android sync - committed and green (`3bbe679`, `fa68249`, `42aab67`)

Verified on `fa68249`: `:app:lintDebug :app:testDebugUnitTest :app:assembleDebug`
-> **233 unit tests, 0 failures**, lint **0 errors / 17 warnings**.
`:app:connectedDebugAndroidTest` -> **104/104 on API 24** and **104/104 on API 36.1**.

Hosted CI for `fa68249` is **green** (run 47828185269, completed success, 2026-12-07).
Branch head is now `ae78788`, two doc-only commits later, so the head itself has no
hosted run. Last green run before sync was `686089d`.

What exists, still unverified against the real server:

- `core/sync/Merge.kt` + `MergeTest` - silent merge; later `updatedAt` wins, tie keeps
  the device copy, additions only, favourite union limited to resolvable ids, deletions
  honoured only for ids in `lastSyncedIds`.
- `data/sync/SupabaseAuth.kt` + `SupabaseAuthTest` - sign-up, sign-in, refresh, sign-out,
  one distinct outcome per refusal. A confirmation-only sign-up returns a bare user and is
  reported as `UnconfirmedEmail`.
- `data/sync/LibrarySync.kt` + `LibrarySyncTest` - pull, merge, write, push with a
  revision guard and one re-pull retry; 401 refreshes once then signs out; a failure never
  touches the device library; an unconfigured build returns `UNAVAILABLE` with no request.
- `data/sync/AccountStore.kt` - tokens, synced ids and remote revision in their own
  DataStore `cuppa_account`, shared per process via `CuppaApplication.account`. Necessary:
  DataStore refuses two live instances on one file and tests build several containers.
- `data/repository/SyncingLibraryRepository.kt` - local write first, fire-and-forget push.
- `AppContainer` - builds transport, auth, sync; exposes `account`, `auth`, `sync` and a
  `library` wrapped by the syncing decorator; syncs once on construction.
- Settings **Account** section: email + password, sign in, create account, sync now, sign
  out, and one non-blocking sync line. Copy in `strings.xml` (`account_*`, `sync_*`).
  `AccountSection` takes state and callbacks, not the ViewModel, so a test can render every
  state without a network or a session.
- `build.gradle.kts` reads repo-root `.env.local` into `BuildConfig.SUPABASE_URL` and
  `SUPABASE_ANON_KEY`; a build without that file compiles and Settings says accounts are
  not configured.

Open for Android sync: nothing blocking. The Account UI has an instrumented test, the live
end-to-end run is done on two emulators, and the owner default is fixed and proven by the
app's own insert. The arrival summary is intentionally absent.

### The insert default was missing - fixed 2026-12-08

The live `public.cuppa_library` had **no `default auth.uid()` on `user_id`**, so the app's
first push on a fresh account was refused. Evidence, all with the signed-in user's token:

- `POST /rest/v1/rpc/cuppa_ping` -> `200` (so the schema paste did run).
- `POST /rest/v1/cuppa_library` **without** `user_id` -> `403`
  `42501 new row violates row-level security policy for table "cuppa_library"`.
- `POST` **with** `user_id` -> `201`.

`create table if not exists` cannot add a default to a table that already exists, so
re-running `supabase/schema.sql` never fixed it. The user ran
`alter table public.cuppa_library alter column user_id set default auth.uid();` and it now
works: with the account row deleted, "Sync now" on `emulator-5554` recreated the row by
`POST` with **no `user_id` in the body**, RLS passed, and `user_id` came back as
`600d1fa0-d7c0-48a8-b2d4-7147da14525f`.

Two follow-ups, both done 2026-12-08:

1. `supabase/schema.sql` now carries the same `alter` after the `create table`, so a
   re-run repairs a table that already exists.
2. The Android client sends `user_id` from the session on `POST`, so a missing server
   default cannot refuse the first push. `PATCH` is unchanged. RLS still decides ownership.
   Test first: `LibrarySyncTest.theInsertNamesItsOwnerSoAMissingServerDefaultCannotRefuseIt`
   failed on the body, then passed. Gate: **240 unit tests / 0 failures**, lint 0 errors /
   17 warnings, `assembleDebug` green. Seen live: with the account row deleted, the new APK
   recreated it on start at `revision=2` with the right `user_id`.

### Deletion propagation - seen live 2026-12-08

Deleting the account row while both devices were signed in removed the recipe on both:
`emulator-5554` dropped it locally and pushed an empty library at `revision=2`, and
`emulator-5590` showed "No custom recipes yet" after its next sync. No summary screen on
either device. This is the designed rule: a deletion is honoured for ids in `lastSyncedIds`.

### Account section instrumented test - done 2026-12-08

`AccountSection` in `SettingsRoute.kt` now takes state and callbacks (`account`, `sync`,
`onSignIn`, `onCreate`, `onSyncNow`, `onSignOut`, `configured`) instead of the ViewModel;
`SettingsRoute` collects the two flows and passes `vm::signIn` and the rest. Behaviour is
unchanged.

`AccountSectionTest` (androidTest, 9 cases) renders it from state alone - no network, no real
session: the signed-out form with both actions enabled, the typed credentials reaching the
caller for both actions, both actions disabled while a request is in flight, the signed-in
state with sync and sign out, all eight refusals with a distinct sentence each, the rate-limit
sentence reading as a wait, the confirmation sentence naming the address, every sync line, and
the unconfigured build.

Red first: the test failed to compile against the private, ViewModel-shaped composable. After
the seam, 4 cases failed for a real reason - the test rendered the section in a `Box`, so the
controls overlapped and a click landed on the wrong node; a `Column`, as Settings stacks it,
fixed it. Gate: **113 instrumented tests / 0 failures** on `Cuppa_API_24`,
`AccountSectionTest` **9/9** on `Medium_Phone_API_36.1`, **240 unit tests / 0 failures**,
lint 0 errors / 17 warnings, `assembleDebug` green.

### Rate limits and doc drift - done 2026-12-08

- **A 429 is its own outcome.** `AuthOutcome.RateLimited` in sign-up, sign-in and refresh;
  `AccountError.RATE_LIMITED` and `account_err_rate_limited` ("Too many attempts. Wait a few
  seconds and try again."). It used to fall through to "The account service refused the
  request", which reads as though the credentials are wrong.
- **A rate-limited refresh no longer signs the device out.** `LibrarySync` keeps the session
  and reports offline; the library is untouched. Covered by a test.
- **Docs corrected.** `docs/04-ANDROID-SPEC.md` now lists `INTERNET` in the manifest
  permissions, and the sync plan records both the permission and the rate-limit rule.
- **Seen on a device:** two "Create account" taps on `emulator-5554` show "Too many
  attempts. Wait a few seconds and try again." where the old build said the service
  refused the request.

### Live attempt 2026-12-08 - the app could not reach the network (fixed)

Sign-up on `emulator-5554` **crashed the app**. Root cause, two defects stacked:

1. `android/app/src/main/AndroidManifest.xml` never declared
   `android.permission.INTERNET`, so DNS resolution threw
   `SecurityException: Permission denied (missing INTERNET permission?)`.
2. `SupabaseTransport` caught only `IOException`. `SecurityException` is a
   `RuntimeException`, so it escaped `withContext(Dispatchers.IO)` and killed the process -
   breaking the class's own promise that a network it cannot use is `HttpOutcome.Offline`
   and never an exception.

Fix, test first: `SupabaseTransportTest` (2 tests) failed to compile against the missing
seam, then `SupabaseTransport` gained an `open: (String) -> URLConnection` seam and a
`catch (_: SecurityException)`; the manifest gained `INTERNET`. Gate after the fix:
`:app:lintDebug :app:testDebugUnitTest :app:assembleDebug` green, **239 unit tests /
0 failures** (was 233), lint 0 errors / 17 warnings. APK reinstalled on both emulators.

Proof the network path now works: sign-up no longer crashes and reaches Supabase; a direct
replay of the same request returned **200**, and a password sign-in returned **400
`email_not_confirmed`** - so the account the user nominated
(`mohamadikhwannul@yahoo.com`) **exists but is unconfirmed**. Its password is deliberately
not written here, because this file is committed; reset it in the dashboard if it is lost.
The user must confirm the account:

```sql
update auth.users set email_confirmed_at = now(), confirmed_at = now()
where email = 'mohamadikhwannul@yahoo.com';
```

Then: sign in on `emulator-5554`, save a recipe, check the `cuppa_library` row, sign in on
`emulator-5590`, confirm the recipe arrives with no summary screen.

## 3. Verification cheat sheet

From `C:\Users\Ikhwan\Downloads\Projects\Coffee\android` (PowerShell):

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:Path = "$env:ANDROID_HOME\platform-tools;$env:Path"
.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --console=plain
```

- Emulators: `Cuppa_API_24` (`emulator-5554`, usually running) and
  `Medium_Phone_API_36.1` (start with `emulator.exe -avd Medium_Phone_API_36.1 -port 5590
  -read-only -no-window -no-audio -no-snapshot -gpu swiftshader_indirect`). Set
  `ANDROID_SERIAL` per run.
- **ADB trap:** `C:\adb\adb.exe` (1.0.32) shadows the SDK's 1.0.41 and resets the server
  mid-run. Put `$env:LOCALAPPDATA\Android\Sdk\platform-tools` first on `PATH`.
- User's phone: **Redmi Note 9S, Android 15 (API 35), LineageOS**, serial `2fab58ef`, USB.
  Real-device checks only; the suite runs on emulators.
- Instrumented results live in
  `app/build/reports/androidTests/connected/debug/<fqcn>.html`; strip tags to read them.
- PowerShell: `git`/`npm` stderr arrives as `NativeCommandError`; filter with
  `Select-String`. `Invoke-WebRequest` prompts in NonInteractive mode; use
  `Invoke-RestMethod`. `Modifier.height` is coerced to the parent, `requiredHeight` is not.
- **Encoding trap:** never rewrite a Markdown file with `Set-Content` after reading it as
  `-Raw`; non-ASCII turned into mojibake and had to be rewritten. Prefer the `write` tool
  with ASCII text.

## 4. What is done, with evidence

### Liquid Glass on web (merged to `main` as `f187622`, PR #7, 2026-12-09)
- Base: `main` @ `5a36754`. The doc 06 web accessibility pass landed first as `4b56fc1`
  (one serious axe defect fixed: a `<dt>` nested two levels under `<dl>` in `AtAGlance`).
- Material system in `web/src/app/globals.css`: **cool Apple palette** (owner's choice;
  the first warm cut was replaced). `--glass-fill` `.30` light / `.28` dark,
  `--glass-fill-strong` `.46` / `.44`, overlay `.66` / `.60`, blur `24px`, saturate `180%`, bright specular
  rim, two blue/cyan ambient pools at <= .26, no paper texture (opacity 0).
  Classes `.glass-card`, `.glass-raised`, `.glass-overlay`, `.glass-featured`,
  `.glass-bar`, `.glass-pill`, `.glass-edge-b/t`.
- Palette: canvas `#F0F3F8` / `#080B11`, accentFill `#0066CC` / `#0A84FF`,
  accentInk `#0B57C2` / `#7CBBFF`, ink `#0B1220` / `#F2F6FC`, cards radius 16,
  featured 24, overlays 28. Serif display face and brewer art kept.
- The ambient layer paints on `body::before` at `z-index: 0` with `.app-shell` at
  `1`; the earlier `z-index: -1` hid it behind the body background, so the glass
  had nothing to refract. Do not move it back.
- Wired through the shell header, `PrimaryNav`, `BrewFooter`, cards, dialogs, the
  featured spread, Settings panels and the brew empty state. All `paper-*` and
  `featured-plate` classes are gone (18 files).
- Fallbacks: `@supports not (backdrop-filter)`, `prefers-reduced-transparency: reduce`,
  forced colors and `prefers-contrast: more` all become opaque surface/raised.
  No `isolation` on a glass element (it would create a backdrop root and kill the blur).
- Doc 01 amended: the blanket "no material blur" and "opaque faces" rules now allow
  the glass tier for web only, with the .30 fill floor, the web override palette table
  and the fallback list. Android and iOS stay on the warm paper elevation system.
- Verification: build ok, typecheck clean, lint clean, `npm test` 24 files / 429 tests.
  axe 0 violations over 6 routes x 5 viewports x 2 themes; no overflow at 320-1440;
  8/8 focus rings; forced colors opaque; every composited text-on-glass pair >= AA
  (worst 4.81:1 light, 6.13:1 dark).
- Hallmark `sloplint --scope app`: 0 FAIL, 6 WARN (4 are JSX-attribute false positives,
  2 answered on the record). Removed the "Featured recipe" eyebrow, fixed the
  dead band above the featured title, removed the duplicate Add recipe on the empty
  My recipes state, and gave Settings glass panels.
- Report: `docs/superpowers/reports/2026-12-09-liquid-glass.md`; glass addendum in
  `docs/superpowers/reports/a11y-2026-12-09/REPORT.md`.
- Merged: PR #7 -> `f187622` (2026-12-09), squash-free merge commit, by the owner's
  go-ahead after reviewing the cool build. The owner asked twice for more transparency:
  the final fills are `.30`/`.46` card and strong light, `.28`/`.44` dark, overlay
  `.66`/`.60`, muted ink `#4E5A73`. Do not thin the glass further without a new
  substrate behind it; .30 is the AA floor for the palest text.
- Production `https://cuppa-nine.vercel.app` auto-deployed `f187622` and serves it:
  the built CSS carries `--glass-fill:#ffffff4d` (.30) and `#141c2847` (.28).
- Still open from this lane: one real Safari check of `prefers-reduced-transparency`
  (Chromium drops the feature, so only WebKit can prove the fallback).

### Social/OpenGraph card (web, 2026-12-09, `8b93dde`)
- `web/src/app/opengraph-image.png` is a generated 1200x630 PNG (180 KB) served by Next's
  file convention, so `og:image` and `twitter:image` point at it automatically.
- `npm run og:card` -> `web/scripts/make-og-card.mjs` screenshots real HTML in Chromium with
  the app's three bundled fonts and `icon.png` inlined as a data URL. Re-run it after a logo,
  wordmark or tagline change; it is not a hand-made asset.
- `web/src/app/site-metadata.ts` holds `metadataBase` (`https://cuppa-nine.vercel.app`) plus
  OpenGraph and Twitter tags; `layout.tsx` re-exports it so the tags stay testable without
  loading fonts.
- Docs 03 (brand assets and previews) and 06 (link-preview gate) record it.
- Evidence: `tests/unit/social-card.test.ts` (5 cases: 1200x630 PNG header, size budget,
  absolute base, OG/Twitter values, one shared description). Full gate: 25 unit files /
  434 tests, typecheck and lint clean, `npm run build` emits `/opengraph-image.png`, and the
  built HTML carries og:image/twitter:image at absolute 1200x630 URLs.
- Remaining for this lane: the owner's visual judgement of the card, and a real link-preview
  unfurl (Slack/X/Facebook) after the deploy.

### Android adaptive icon (2026-12-09, `dcf8c96`)
- Background `#2A201B` (doc 01 dark `surface`), chosen because it is within a few points of
  the logo's measured backdrop (`#22150F`-`#3C2E28`), so the layers read as one piece and no
  new palette value was invented. The web cool palette is deliberately not carried over.
- `mipmap-anydpi-v26/ic_launcher.xml` is the adaptive icon: background colour, foreground
  cropped to the mark's bounding box and scaled to 56% of the 108 dp canvas (inside the
  66 dp safe zone), and a `<monochrome>` layer for Android 13 themed icons. Lint requires
  the monochrome tag on the base adaptive file, so there is no -v33 copy.
- Foreground/monochrome PNGs at all five densities are keyed out of the JPEG by luminance and
  colour-unmixed against the measured background; edges land clean and the dark gaps read as
  the background. API 24-25 keep a rounded `ic_launcher.png` plus a circular
  `ic_launcher_round.png` (the manifest now names the round one).
- `android/scripts/make-adaptive-icon.ps1` regenerates every layer from
  `web/src/app/icon.png`; re-run it after a logo change. Docs 04 records the contract.
- Evidence: `:app:lintDebug` **0 errors / 16 warnings** (was 17; the two new icon checks -
  round shape and monochrome - were fixed rather than suppressed), `:app:assembleDebug`
  green, `:app:testDebugUnitTest --rerun-tasks` **240 tests / 0 failures**, and
  `aapt2 dump badging` reports `res/mipmap-anydpi-v26/ic_launcher.xml` for every density.
- First device look (2026-12-09): the launcher masked the icon correctly but the glyph read
  visibly smaller than its neighbours because the master has a wide empty margin. Fixed by
  cropping to the mark's bounding box before scaling (56% now refers to the glyph, not the
  canvas); the script and docs were updated and the launcher now matches neighbouring icons.

### Android header overlap and card taps (2026-12-09, `4849786`)
- Root cause of the header hiding content: `MainActivity` had no `android:theme`, so it ran
  under the platform default with a window ActionBar. A second "Cuppa" title bar stacked
  above the Compose wordmark and threw off the Scaffold's insets, so content drew under the
  header. Fixed with `res/values/themes.xml` (`Theme.Cuppa`, parent
  `android:Theme.Material.Light.NoActionBar`) named in the manifest, plus
  `windowInsetsPadding(WindowInsets.statusBars)` on the wordmark row, because the Scaffold
  applies safe insets to its content slot but not to a custom top bar.
- Featured plate and grid cards now open the recipe from anywhere on them; the favourite
  toggle stays a separate hit area and a tap on it does not navigate. Web keeps its
  title-only link (not changed here).
- Guided brew + Back: by design the timer keeps running in the foreground service, the app
  returns to the previous screen and a "Return to brew" button appears above the content.
  That button was the element hidden under the header; it is fully visible after the fix.
- Evidence (Redmi Note 9S, API 35): 118/118 instrumented tests, lint 0 errors / 55 warnings,
  and the real flow run by hand: card body tap -> detail -> Start guided brew -> Start ->
  Back -> "Return to brew" visible, no crash. The new instrumented tests cover the real
  activity's ActionBar, the wordmark's status-bar clearance, both card tap targets, and the
  Return-to-brew clearance. Two unit tests fail (`HardcodedCopyTest`) from the separate
  hardcoded-strings lane that is still in the working tree; they are not from this change.

### Redmi Note 9S real-device check (2026-12-09)
- Device: `2fab58ef`, Redmi Note 9S `curtana`, LineageOS 22.2 nightly, **Android 15 (API 35)**,
  debug APK `com.cuppa.coffee` 1.0.0 (versionCode 1, targetSdk 36).
- Launcher icon: installed and seen in the app drawer, masked to the launcher's circle,
  background and brass mark legible; sized with its neighbours after the crop fix. The themed
  (monochrome) layer was **not** seen because themed icons are off on this launcher.
- Storage: added a recipe through the UI by duplicating Hoffmann Ultimate V60 and renaming it
  "Redmi Device Brew" (30 g, 98 C, 500 g, 3:30, 4 stages). Pulled the live DB with `run-as`:
  `custom_recipes` holds 1 row, `journal_mode=wal`, `PRAGMA integrity_check=ok`,
  `library_meta.revision=1`, and the JSON has 4 stages. After `am force-stop` and a cold
  relaunch the recipe still appears in My recipes; no crash/ANR in logcat.
- Timer/wake behaviour: with notifications denied (default) the app runs foreground-only, so
  no service or notification exists and no wakelock is held (no `WAKE_LOCK` permission by
  design). Screen off/lock at 0:29, then unlock at 3:30: the timer had crossed all stage
  boundaries and finished at its 3:30 cap, with no catch-up cues - elapsed reconciles from
  `SystemClock.elapsedRealtime`/boot count as specified.
- Background cues (granted path): enabled the opt-in in Settings, granted
  `POST_NOTIFICATIONS` at the system prompt. Starting a brew created
  `BrewTimerService` as `isForeground=true`, `foregroundId=101`, type
  `0x40000000` (special use), with the silent ongoing notification
  "Redmi Device Brew · Bloom" and a live chronometer under the Silent section. **Pause** from
  the notification changed it to "Paused · Finish pouring" with a Resume action and kept the
  service up; **Finish** stopped the service, removed the notification, and the app showed the
  finished state at 1:18. No crash/ANR.
- Not verified: audible cue tones and haptic pulses (needs a human ear/hand), themed icons
  (off on this launcher), and the API 24-25 legacy rounded plate (device is API 35).

### Merged to `main` 2026-12-09
- PRs #5 (`mobile-and-wake-lock`, `b0fa18d`) and #6 (`brand-icons`, `2d0611f`) also merged:
  wake lock during a brew plus touch-target fixes, and the owner's logo wired into Android
  (it had no `android:icon` at all) and the web (`icon.png`, `apple-icon.png`).
- iOS keeps its existing 1024 derivative; the master lives at `shared/brand/icon.jpg`.

### Four-PR batch, merged 2026-12-09
- `main` was `538c577` after this batch. Merge order and merge commits:
  1. PR #1 `phase-1-release-gates` -> `511fe38` (plus the web CI workflow, `1d49d09`).
  2. PR #2 `android-phase-2` -> `74031b5` (includes `afa4abd`, the setup-android v4 fix).
  3. PR #3 `ios` -> `1d36f35` (includes the clean `android-phase-2` merge, `8a78f64`,
     which brought the two Explorer-test fixes onto `ios`).
  4. PR #4 `web-sync` -> `538c577`.
- Proven before merging: a scratch worktree merged all four in that order with zero
  conflicts, then ran web gates on the merged tree (23 files / 420 tests, typecheck, lint,
  build, Playwright 113 passed / 1 skipped).
- CI on `main`: **Android verification success** and **Web verification success** at
  `74031b5`, and **Web verification success** at `538c577`.
- Two upstream CI breaks found and fixed on the way (not our code):
  - `android-actions/setup-android@v3` calls `sdkmanager tools`, which Google stopped
    serving, so every Android job died in ~20 s. Fixed by moving to `@v4` (`afa4abd`) on
    both `android-phase-2` and `ios`.
  - One macOS job was cancelled with "The job was not acquired by Runner of type hosted";
    GitHub macOS capacity, not the code. The same commit had already passed.
- `.github/workflows/web-ci.yml` added (`cf83b70` on `web-sync`, `1d49d09` on
  `phase-1-release-gates`): npm ci, lint, typecheck, unit tests, recipe audit when present,
  and a build with no account values.

### Web Phase 1 (merged to `main` as `511fe38`)
- Phase 1 gates: lint 0, typecheck 0, `npm test` 16 files / 336 tests, `npm run build`
  27 static pages, Playwright 386 passed / 1 skipped.
- `mobile-and-wake-lock`: merged as `b0fa18d` (PR #5). Wake lock only while a brew runs or
  is paused; safe-area insets; pull-to-refresh contained mid-brew.
- Not done: user's visual review, screen-reader pass, text size/forced colours.

### Web deploy (Vercel, live 2026-12-09)
- Project `ikhwan5/cuppa` (`prj_ShhjwYSjUdTwXqMqtB31Xd4f1A13`), framework Next.js,
  **root directory `web`**, production branch `main`, Node 26.x.
- Live: **https://cuppa-nine.vercel.app** (also `cuppa-ikhwan5.vercel.app`,
  `cuppa-git-main-ikhwan5.vercel.app`). No custom domain; `cuppa.vercel.app` is taken.
- The Vercel GitHub app is installed and posts a commit status, so a push to `main` deploys
  automatically. Verified `Vercel -> success` at `a8ec95c`.
- **Accounts are now on** for the deployed site (2026-12-09). `NEXT_PUBLIC_SUPABASE_URL` and
  `NEXT_PUBLIC_SUPABASE_ANON_KEY` are set in the project's Environment Variables for
  production, preview and development, and the site was rebuilt. The anon key is public by
  design (the Android and iOS builds ship it too); the service key is not used anywhere.
- Live sign-in verified in a real browser on https://cuppa-nine.vercel.app: the email field
  and Sign in button are present, signing in with the test account reaches "in step with the
  account", signing out says the recipes stay on the device, and there are zero console
  errors. The no-values gate was also checked earlier on an unconfigured build.
- Gotcha: `vercel deploy` run from `web/` uploads local files and conflicts with a
  `rootDirectory` of `web` ("The specified Root Directory does not exist"). Use the Git
  integration (a push) or the v13 deployments API with `gitSource` instead.
- Note: the Android instrumented test `AccountSectionTest` uses `brew@example.com` with the
  same password string as the real test account. It is a device test that never reaches
  Supabase, but the password and email should be changed together if the repo is ever made
  public.

### Web sync (merged to `main` as `538c577`, PR #4)
- Branch cut from `phase-1-release-gates` (`a27d640`) in `.worktrees/web-sync`; the catalog
  fidelity commit was cherry-picked on (`4e1b620`).
- Commits: `4f619a7` merge, `d5074ae` auth, `f96ecb1` library sync, `6c291da` account file,
  `3f82b9d` account store, `f665036` Settings UI + config seam + docs 00/03/06.
- Files: `web/src/core/sync/merge.ts` (`mergeForArrival`, mirrors Android `Merge.kt` and the
  iOS `ArrivalMerge`); `web/src/platform/sync/` holds `contracts` (request/reply/transport,
  `SyncState`, `AccountSession`), `auth` (`SupabaseAuth`, one sentence per refusal),
  `library-sync` (pull -> merge -> write -> push, `?revision=eq.N` guard,
  `Prefer: return=representation`, empty array means refused, one retry after a fresh pull,
  401 refreshes once, 429 is `offline` with the session kept, other refresh failures sign
  out and never touch the device library), `account-file` (`cuppa.account.v1`, session and
  synced ids apart from settings and the library), `account-store` (the state Settings
  reads), `fetch-transport`.
- The merge is a no-op write when the result equals the device copy, so a pull that changes
  nothing does not churn the local revision and the next push keeps the same guard.
- Wiring: `AppProviders` creates the account store after the library, and the library
  reports a successful save/delete/favorite through a new `onLocalWrite` hook that calls
  `pushAfterLocalWrite`; a pull runs on app start and whenever Settings opens. `account`,
  `getState` returns a cached snapshot because `useSyncExternalStore` compares by reference
  (a fresh object per call crashed every route with "This page couldn't load" until fixed).
- Settings: `AccountSection` with sign in, create account, sync now, sign out, and one
  non-blocking status sentence; sign-out keeps the recipes. When the build has no config
  the section says "Accounts are not configured in this build." and offers no form.
- Config seam: two optional `NEXT_PUBLIC_SUPABASE_URL` / `NEXT_PUBLIC_SUPABASE_ANON_KEY`
  values read from `process.env`; `web/.env.example` is the empty template and is the only
  env file tracked (`.gitignore` now has `!.env.example`). Values are never committed.
- Docs: 00 now says accounts/sync are optional and follow the spec; 03 records the
  `NEXT_PUBLIC_*` exception to "no runtime network, no env vars" and that a build without
  them must still compile; 06 says the web build needs a network at run time and adds the
  unconfigured-preview check.
- Evidence (no `NEXT_PUBLIC_*` set): `npm test` 23 files / 420 tests; `npm run typecheck` and
  `npm run lint` clean; `npm run build` 27 static pages; Playwright 113 passed per browser,
  so 339 across chromium/firefox/webkit. New e2e test proves an unconfigured build says so
  and makes no request to `/auth/v1/` or `/rest/v1/`.
- Hosted CI now exists: `web-ci.yml` runs npm ci, lint, typecheck, tests, the recipe audit
  when present, and a build with no values. It was green on `web-sync`, on
  `phase-1-release-gates`, and on `main` at `538c577`.
- **Live signed-in check done 2026-12-08** (`4cb1094`, the opt-in
  `web/tests/e2e/sync-live.spec.ts`): built with both real values in the environment only,
  signed in as the test account in a real Chromium, saw the silent merge resolve to "in step
  with the account", then signed out and the recipes stayed. The spec is skipped unless
  `CUPPA_TEST_EMAIL`/`CUPPA_TEST_PASSWORD` and the two values are present, so CI never
  reaches the network; the build was then re-run with no values and is clean.
- Not done: a live signed-in check on the merged `main` (the check above ran on the branch,
  before merging).

### Android (`android-phase-2`, pushed)
- Plans A-D complete; Plan E (editor/settings/backup) and Plan F (guided brew) implemented;
  Plan G is a checklist plus CI.
- Local gate on `584666c`: 104/104 on both APIs. Full suite 104/104 again on `fa68249`.
- Hosted CI green at `fa68249` (run 47828185269). No hosted run for the head `ae78788`,
  which is doc-only commits since.
- Open: real-device checks, two medium findings from the branch review
  recorded in `docs/verification/android-branch-review.md` (deleted-original brew flow and
  dirty-editor notification routing, both fixed in `8c351ec` and now covered by the
  teardown fix in `584666c`), and hard-coded English left in `SettingsRoute`/`BrewScreen`.

### iOS (`ios`, worktree above)
- Simulator-verified browsing at `f9ad1c4`, hosted macOS green, unsigned IPA built.
- Later commits added duplicate-from-My-recipes, stale notification fixes, per-field editor
  errors, localized copy, a CI test-count assertion and brew identity fixes.
- **CI was red from run #15 to #22** (every commit from `552b6ae` to `55773bc`); the last
  green run before that was #14 at `5a8ce2b`.
- **Green again 2026-12-08: run #23 at `d3faef0`** - 22 tests executed, 0 failures,
  `TEST SUCCEEDED`, test-count gate passed, unsigned IPA built.
- **Red cause, first half (`d6b5dbf`).** `CopyTests` unwrapped
  `Bundle.main.url(forResource: "RecipeCopy", withExtension: "xcstrings")`, but the resources
  phase compiles a string catalog into `<lang>.lproj/RecipeCopy.strings`, so the unwrap
  failed. The test now reads the compiled table from the bundle's `.lproj` and falls back to
  a copied source catalog. The lookup also passed `table: nil`, which means `Localizable` and
  never reaches this catalog; it now passes `table: "RecipeCopy"`.
- **Red cause, second half (`d3faef0`).** With the catalog fixed, the hosted log (downloaded
  with the stored git credential; the API logs endpoint needs auth) showed three real
  failures. `BrewStore.prepare()` reused the previous snapshot and only replaced the session
  id, recipe and dose, so an ended session kept `finished` and its elapsed time: a new brew
  opened finished, Start did nothing, and a tap for the live session was refused. It now
  always builds a clean snapshot. `DoseField.clamp()` returned raw text when `isValid`
  passed, and `isValid` ignores surrounding whitespace, so a pasted `" 18"` kept its spaces;
  it now trims first, matching `parse`. `testNotificationTapForStaleSessionDoesNotPresent`
  cleared `presented` before `prepare()` (which presents), so its baseline was already true;
  the baseline moved after prepare and Start.
- **Catalog carried onto `ios` (`55773bc`).** `shared/recipes.json` here was byte-identical
  to the pre-change catalog, so it still steamed flat white and latte to 60 C. It now takes
  the corrected file and the matching `ScaleTest` expectation from `24543ac`.
- The worktree is clean. The four uncommitted files it carried were judged: `DoseField.swift`
  and `CopyTests.swift` were a real dose-whitespace change, not noise, and were re-applied
  properly in `d3faef0`; `TimerTests.swift` held the same `presented`-ordering diagnosis and
  was folded in; `RecipeCopy.swift` went one step further than `d6b5dbf` (a
  `Bundle(for:)` indirection) and was not needed. Original diffs are patches in the approved
  temp folder: `ios-dose-wip-2026-12-08.patch` and `ios-kept-wip-2026-12-08.patch`.
- **iOS sync landed 2026-12-08 (`37cc946` config seam, `734a259` sync lane, `c8e2874` test
  fixes); hosted run #25 at `c8e2874` is green** - 40 tests, 0 failures, `TEST SUCCEEDED`,
  test-count gate passed, unsigned IPA built. Run #24 at `734a259` failed only in
  `SyncTests.swift`: three mechanical errors (`SyncState(hasAccountCopy:remoteRevision:)`
  argument order, its cascade into `.synced`, and `requests[3].url?.contains` on a
  non-optional `String`). The app target compiled cleanly on that run, which is the
  evidence that the Swift 6 strict-concurrency work holds.
- What the lane is: `Cuppa/Sync/` holds `SyncContracts` (request/reply/transport/status,
  `LibraryRecord`, `LibrarySnapshot`, `SyncWire`), `SupabaseAuth`, `ArrivalMerge`,
  `LibrarySync`, `AccountFile`, `AccountStore`; `CuppaTests/SyncTests.swift` has 18 tests
  against a fake transport, so no test reaches Supabase. `LibraryStore` gained `snapshot`
  and `applyArrival`. Shapes deliberately mirror Android `LibrarySync.kt` and `Merge.kt`:
  pull -> merge -> write -> push, the `?revision=eq.N` guard with
  `Prefer: return=representation`, an empty array means refused, one retry after a fresh
  pull, 401 refreshes once, a 429 on refresh is `.offline` with the session kept, any other
  refresh failure signs out and never touches the device library.
- Wiring: `RootView` owns `AccountStore`, sets `curatedIds` from the loaded catalog, refreshes
  on launch and on `scenePhase == .active`; `LibraryView` (delete), `RecipeEditor` (save) and
  `Explorer` (favorite) push after the local write. Settings has sign in, create account,
  sync now and sign out with a confirmation, one status sentence, and one sentence per
  refusal.
- Config seam: `ios/Config/Supabase.xcconfig` is committed with empty defaults and
  `#include? "Supabase.local.xcconfig"`; `scripts/build-ipa.sh generate` writes that ignored
  companion from repo-root `.env.local` (`//` becomes `/$()/` because xcconfig treats `//`
  as a comment), and `Info.plist` exposes `CuppaSupabaseURL`/`CuppaSupabaseAnonKey`. The
  worktree has no `.env.local`, so a hosted run builds unconfigured and the app reports
  accounts as unavailable - verified: no secret is in any tracked file.
- Still open on iOS: no simulator or device run of the signed-in path (this PC has no Xcode),
  so the first real sign-in has to be checked on a Mac or in TestFlight. Signed builds and
  TestFlight need the user's Apple team and certs.

## 5. Open user decisions

1. **Recipe findings - decided and implemented 2026-12-08.** Report:
   `docs/superpowers/reports/2026-12-07-recipe-fidelity.md` (never commit).
   - **F1 milk temperature: adopt the sources.** `flat-white` -> 66 C ("about 150 F"),
     `latte` -> 68 C (midpoint of 150-160 F). `cortado` and `cappuccino` stay at 60 C -
     their sources give no temperature.
   - **F2 iced Americano: keep 100 mL**, and correct the note to state the source's
     30 mL optional and its stated preference for none.
   - **F3, F4, F5, F7: fix the notes only** - numbers stay, the notes stop implying the
     source is silent or identical where it is not.
   - **Audit script: commit it** as `web/scripts/audit-recipes.mjs` next to
     `check-source-links.mjs`, so ratio and prose-versus-data checks run on catalog change.
   - Still open: someone must watch the Hedrick 1-2-1 video before its note counts as
     verified.
2. ~~Logo decision~~ **Done 2026-12-09:** the supplied `shared/brand/icon.jpg` is now the
   app icon on Android and web (iOS already had it), and Android carries an adaptive icon
   with a monochrome layer (`dcf8c96`). Remaining visual work: the owner's visual judgement
   of the social card and the launcher, plus the doc 06 copy and visual judgement passes.
3. Git author identity.
4. ~~Merge the Phase 1 PR, push `mobile-and-wake-lock`, deploy to Vercel.~~ **All done:** Phase
   1 PR merged (`511fe38`), `mobile-and-wake-lock` merged (`b0fa18d`), and the site is live at
   https://cuppa-nine.vercel.app (see "Web deploy" above). Remaining user choice: a custom
   domain. Accounts are switched on for the deployed build already.
5. Apple developer account for signed iOS builds.

## 6. Next actions

### iOS wake lock and doc 05 (2026-12-09, `eb19d90`)

- **Gap closed: iOS had no wake lock.** Web and Android keep the screen awake during a
  brew; iOS had no `isIdleTimerDisabled` write anywhere in its 30 Swift files.
- `BrewStore` gained an injectable seam: `init(fileURL:setIdleTimerDisabled:)`, defaulting to
  `{ UIApplication.shared.isIdleTimerDisabled = $0 }`. `updateIdleTimer()` writes `active`
  and runs in `init` (before and after a restore), and at the top of `persist()`, which every
  transition already calls. So running and paused hold the screen; prepare, finish, reset,
  an idle snapshot and a restored finished session release it.
- Red first: two `TimerTests` cases (`testABrewHoldsTheScreenAwakeWhileRunningOrPaused`,
  `testRestoringARunningBrewHoldsTheScreenAwake`) were committed as `7fec37e` and pushed.
  Hosted run **#30 at `7fec37e` failed in the simulator step** for the missing seam - the
  real red, seen on CI because this PC has no Xcode.
- Green: `9120bc4`; hosted run **#31 at `9120bc4` is success**, job `verify` success, and the
  test-count gate passed at `EXPECTED_TESTS: '42'` (was 40). Merged to `main` as `eb19d90`
  with no conflicts. `main` at `7e0ba9e` then ran iOS run **#32: success**, so merged `main`
  is iOS-checked with the wake lock in it.
- Tests inject a recorder closure, so no test touches the real `UIApplication`. Still unseen
  on a device: the actual screen staying on during a brew (no simulator or Mac here).
- **Doc 05 corrected** (same commits): its "No iCloud/CloudKit, remote analytics or
  networking" line now names the opt-in account lane; a new "Accounts and sync" section
  records `ios/Cuppa/Sync/`, the pull/merge/write/push cycle with the `?revision=eq.N` guard,
  the 401/429 rules, the wiring and the `Supabase.xcconfig` seam; the "Guided brew" section
  records the screen-awake rule; and the embedded workflow copy was stale (`branches: [ios]`,
  `EXPECTED_TESTS: '22'`) and now matches the real file (`[ios, main]`, `42`).

### Current queue (2026-12-09, after the iOS wake lock)

1. ~~Merge the Liquid Glass PR.~~ **Done: PR #7 -> `f187622`; production deployed and
   verified serving the final build.** Nothing to do here.
2. **Real Safari check** of `prefers-reduced-transparency` on
   `https://cuppa-nine.vercel.app` (Mac or iOS Safari). Chromium cannot test it; the
   opaque fallback is authored but unproven until WebKit sees it.
3. ~~**Redmi real-device check**: install, add a recipe, run a brew, confirm storage and the
   wake lock on the physical phone. Emulators only so far.~~ **Done 2026-12-09** on
   `2fab58ef` (Android 15): recipe persisted through a cold restart, timer reconciled across
   screen-off, background-cue service/notification and its Pause/Finish controls exercised.
   See section 4, "Redmi Note 9S real-device check". The owner has since confirmed the tone
   and haptic pulse work on the phone. Open only: themed icons (off on this launcher) and
   the API 24-25 legacy icons.
   Follow-up found and fixed the same day (`4849786`): the header hid content on the home
   and recipe screens (missing NoActionBar theme + un-padded wordmark) and only the recipe
   title opened it; the whole card is now the tap target. See "Android header overlap and
   card taps".
4. **iOS sign-in and screen-awake on hardware**: one manual sign-in on a Mac or TestFlight
   build, and one brew watched with the screen on. No simulator or Mac here, so both are
   compiled and unit-tested only.
5. ~~**Adaptive Android icon**~~ **Done 2026-12-09 (`dcf8c96`)**: background `#2A201B`,
   safe-zone foreground, monochrome layer. See section 4, "Android adaptive icon". First
   launcher look on the Redmi found the glyph undersized; the mark is now cropped to its
   bounding box and scaled to 56%, and the launcher matches its neighbours. Themed icons
   remain unseen (off on this launcher).
6. ~~**Social/OpenGraph card** for link previews on the live site.~~ **Done 2026-12-09
   (`8b93dde`)** - see section 4, "Social/OpenGraph card". Open only: the owner's visual
   judgement, and a real unfurl check after deploy.
7. **Custom domain** (optional; only if the owner still wants it).
8. **Housekeeping**: ~~delete merged remote branches~~ **Done 2026-12-09** - GitHub now lists
   only `ios` and `main`; a local prune left `memory/post-glass`, `web-sync` and
   `a27d640-phase1-tmp` as local-only refs. The `ios` branch is now fully merged into `main`
   (`eb19d90`) and only exists to give the iOS workflow a push target; it can be deleted if
   the workflow's `branches` list is left on `main`. Still open: set the git author identity,
   and decide on the Apple developer account.
9. **Android release build** still does not exist: `app/build.gradle.kts` has no
   `buildTypes`/`signingConfig`, and `versionCode = 1` / `versionName = "1.0.0"`. Debug-only
   today. Hard-coded English also remains in `BrewScreen`, `EditorRoute`, `SettingsRoute`,
   `RecipeDetailScreen` and `CuppaNavHost`. **In progress in the working tree (not committed,
   not mine to commit in the header lane):** `HardcodedCopyTest.kt` (untracked, currently red
   with 2 failures) plus partial `stringResource` moves in `BrewScreen`, `StorageNotice`,
   `LibraryScreen`, `RecipeDetailScreen` and `strings.xml`; the remaining literals are in
   `EditorRoute`, `CuppaNavHost` and `SettingsRoute`.

One lane at a time. The user found three parallel sync jobs hard to follow.

### History, newest last

Checked against GitHub and the working trees on 2026-12-08.

1. ~~Confirm the hosted Android run for `fa68249`.~~ **Done: green** (run 47828185269).
   Android sync is verified on hosted CI. Nothing to do here.
2. ~~**Live end-to-end check.**~~ **Done 2026-12-08, with one server defect still open.**
   Evidence: signed in on `emulator-5554` (API 24) as `mohamadikhwannul@yahoo.com`, created
   "Sync check v60" (15 g, 250 g, 94 C, two stages, 03:00), and the account row held it at
   `revision=3` with `user_id=600d1fa0-d7c0-48a8-b2d4-7147da14525f`. Signed in on
   `emulator-5590` (API 36.1): "Signed in as ...", sync line "Your recipes are on the
   account.", and the recipe was in My recipes with **no arrival summary screen and no
   Accept step**. No crash in either logcat crash buffer.
   **Open:** nothing blocking. The first-insert default was missing and is now fixed - see
   "The insert default was missing" below.
3. ~~Add one instrumented test for the Account section.~~ **Done 2026-12-08** - see
   "Account section instrumented test" above.
4. ~~Push `android-phase-2`.~~ **Done 2026-12-08: hosted run #10 for `bf55ac9` green in
   7m 4s**, covering `375cfb1`, `894a14d`, `d093fba`, `7c63bc7`, `695b12d`, `274e26d` and
   `bf55ac9`.
5. ~~**iOS**: fix the red simulator step and carry the catalog onto `ios`.~~ **Done
   2026-12-08: run #23 at `d3faef0` is green; the sync lane followed in `734a259` and is
   green at run #25 (`c8e2874`), 40 tests.** Remaining iOS work: one manual sign-in check on
   a Mac or TestFlight, because no simulator runs here.
6. **Web sync** on a new branch off the phase-1 work, updating docs 00/03/06. This is the
   next lane. The spec's Platforms paragraph is the contract; it reverses doc 03's
   "no runtime network, no env vars" and doc 00's "no accounts or sync", and both plus the
   QA checklist must say so. **Done 2026-12-08 on `web-sync` (pushed); merged to `main` as
   `538c577` 2026-12-09 (PR #4).** See section 4, "Web sync", for commits and evidence.
7. **Then** real-device checks with the Redmi, plus the deferred visual/accessibility passes.
8. **Open the four PRs and merge in order.** **Done 2026-12-09:** PR #1 -> `511fe38`,
   PR #2 -> `74031b5`, PR #3 -> `1d36f35`, PR #4 -> `538c577`; all on `main`. CI on `main`
   green (Android verification success, Web verification success). The iOS-workflow macOS job
   also runs on `main` now (`push: branches: [ios, main]`), so merged `main` is iOS-checked.
9. ~~Recipe fidelity work.~~ **Done 2026-12-08 on `android-phase-2`.** F1 temperatures and
   the F2/F3/F4/F5/F7 notes are in `shared/recipes.json`; `web/scripts/audit-recipes.mjs`
   (with `audit-recipes.d.mts`, `web/tests/unit/audit-recipes.test.ts` and
   `npm run audit:recipes`) checks every figure a note claims about its own recipe.
   Evidence: audit 0 errors / 1 warning (stumptown-kalita 9.33 g/s, prescribed by its
   source); `npx vitest run` 16 files / 355 tests; typecheck and lint clean; Android
   `:app:testDebugUnitTest` 233 tests / 0 failures, `lintDebug` + `assembleDebug` green.
   Follow-ups: `phase-1-release-gates` carries its own catalog copy and still has 60 C
   milk, so it needs this commit; `ios` already has it (`55773bc`).
   `check-source-links.mjs` exists only on `phase-1-release-gates`.

One lane at a time. The user found three parallel sync jobs hard to follow.

## 7. Later, not now

- **Liquid Glass UI.** The interface moves to a Liquid Glass look (translucent layered
  material). **Web is done, merged (`f187622`) and live**, cool-blue by the owner's
  choice. Android and iOS are still on the warm paper system; do not start them until the
  user asks, and do not carry the web blue palette onto them without a new decision.

## 8. Navy glass parity (Task 12)

Web `audit.spec.ts` is the parity gate: 47/47 green on chromium, 426/426 unit tests,
typecheck + lint clean, the rest of the e2e suite 71 passed / 1 skipped (no regressions).

Final measured values (navy, one theme, 390 CSS px):
- `accentInk` on the composited `raised` face -> 5.03:1 (was the stale 7.53:1 from the
  light/dark pair era; that measured the bare translucent token, not the composited face).
- `onAccent` on `accentFill` -> 8.75:1 (was 8.42).
- `mutedInk` on the composited `surface` face -> 5.40:1; on `recessed` over canvas top
  -> 5.70:1. `accentInk` on a `surface` face is 4.49:1, so links/labels carry `ink` glyphs
  with `accentInk` only as an underline decoration; `accentInk` is not small functional
  text on a glass face.
- Disabled controls are exempt from AA (WCAG 1.4.3) and the audit skips them; the disabled
  face still carries `mutedInk` plus explanatory copy.

Two changes fall out of this and are the contract for Android/iOS port work:
- The audit measures a translucent face as its own composite over what sits beneath it and
  takes the worst stop of the canvas gradient; a translucent token is not a surface.
- Doc 01 carries two type families (Playfair Display for the five display roles, Manrope
  for everything else). The old "Manrope only" type/fonts gates in the audit were Task 2b
  relics and are now corrected to the two-family rule; the `--font-serif` Tailwind default
  that nothing references is not counted as a stray.

Web Task 12 changes are uncommitted on `navy-glass` (see `git status`). Android Task 8
(floating pill, dark cold-start window, hardened shell tests) is also uncommitted; the
one remaining failure is `ShellTest > theWordmarkClearsTheStatusBar` - a Room
`observeRecipes` flow still querying when the in-memory DB closes (cross-test
contamination), to be fixed by cancelling/awaiting the app's Room collection before
`database.close()`.
