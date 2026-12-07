# MEMORY â€” read this before anything else

You are an OpenCode agent continuing the **Cuppa** project (a coffee brewing app) on the
user's Windows PC. This file is the handoff. Read it fully, then act on
[Next actions](#next-actions) in order. Do not re-plan from scratch; the plan is settled
and the user has approved it. Do not ask the user questions they have already answered
here.

The user speaks English. They want short, direct answers, no filler, and they do not want
to be asked for approval for work they have already approved. They *do* want a phone
notification when something finishes or when a decision is genuinely needed
(`notify_phone`).

---

## 1. Product and hard product rules

- **Cuppa** brews coffee. Web app (Next.js, `web/`), Android app (`android/`), iOS app
  (`ios/` on the `ios` branch, in a git worktree).
- The **shared catalog** is `shared/recipes.json` â€” 18 recipes, single source of truth.
  It is on the Android unit-test classpath and instrumented classpath.
- Specs: `docs/00-ARCHITECTURE.md`, `docs/01-DESIGN-SYSTEM.md`, `docs/02-DATA-SCHEMA.md`,
  `docs/03-WEB-SPEC.md`, `docs/04-ANDROID-SPEC.md`,
  `docs/05-IOS-SPEC-AND-CLOUD-BUILD.md`, `docs/06-UNSLOP-QA-CHECKLIST.md`.
- **Never** change a recipe's weights, times or source labels. If a recipe looks wrong,
  flag it with evidence (two findings are still open â€” see Open user decisions).
- Android hard rules: pinned exact dependency versions (no `latest`), no DI framework,
  TDD (failing test first), no new Gradle dependencies without the user's say-so, no
  runtime network except the approved sync feature.
- **Never** stage or commit these: `.env.local` (holds the Supabase publishable key),
  `docs/superpowers/reports/2026-12-07-recipe-fidelity.md` (user's report, untracked by
  design), `android/.kotlin/`, `.github/workflows/ios-build.yml` (belongs on the `ios`
  branch â€” a stray untracked copy exists in the main checkout; leave it alone).
- Do not delete the user's files. In particular `docs/superpowers/plans/2026-12-07-android-storage.md`
  is modified and uncommitted â€” leave it.
- Git author is repo-local `ikhwan-93` / `ikhwan-93@users.noreply.github.com`, derived
  from the URL, never confirmed by the user. Open decision.

## 2. Accounts and sync (the current project)

Supabase project: `https://lxjpmaymlugefhiakbwj.supabase.co`. The publishable key is in
repo-root `.env.local` under `CUPPA_SUPABASE_ANON_KEY` (git-ignored; verified it is the
`sb_publishable_â€¦` format, not `service_role`). Never print it, never copy it into
fixtures, never commit it.

User's decisions (all final):

| Question | Decision |
| --- | --- |
| Sign-in method | Email + password |
| What syncs | Custom recipes and their favourites only (not settings, not brew sessions) |
| Same recipe edited on two devices | Later `updatedAt` wins; exact tie keeps the device copy |
| First sign-in on a new device | **Quiet merge. NO arrival summary screen, NO Accept/Cancel step.** The user explicitly rejected "4 recipes and 6 favourites arrived" |
| Email confirmation | Required, and leave it that way (user said "leave it") |
| Web too? | Yes â€” this deliberately reverses doc 03's "no runtime network, no env vars" contract for the web app, and doc 00's "no accounts or sync". Docs 00/03/06 must be updated to say so. |

Design: `docs/superpowers/specs/2026-12-07-accounts-and-sync.md`.
Plan: `docs/superpowers/plans/2026-12-07-accounts-and-sync.md`.
Both are committed (`e7fe37a`).

Server state: the user created `public.cuppa_library` and ran the file's grant section.
Signed-out reads are correctly refused (401). The optional `cuppa_ping` helper is **not
present** (404), which is harmless â€” nothing depends on it. `schema.sql` is committed.

### Android sync â€” state at `fa68249`

**Committed and green on both emulators.** `:app:lintDebug :app:testDebugUnitTest
:app:assembleDebug` â†’ **233 unit tests, 0 failures**, lint **0 errors / 17 warnings**.
`:app:connectedDebugAndroidTest` â†’ **104/104 on API 24** and **104/104 on API 36.1**.

Commits: `3bbe679` (feature) and `fa68249` (memory + schema default), both pushed to
`android-phase-2`. Hosted CI for `fa68249` was running at handoff
([run 47828185269](https://github.com/ikhwan-93/Cuppa/actions/runs/47828185269)); the last
known green hosted run is `686089d`, which predates sync. If the new run is red, read the
job's failing step before touching code.

What exists, all still unverified against the real server:

- `core/sync/Merge.kt` + `MergeTest` â€” silent merge; later `updatedAt` wins, a tie keeps
  the device copy, additions only, favourite union limited to resolvable ids, and an
  account-side deletion honoured only for an id in `lastSyncedIds`.
- `data/sync/SupabaseAuth.kt` + `SupabaseAuthTest` â€” sign-up, sign-in, refresh, sign-out
  with a distinct outcome per refusal. Supabase answers a confirmation-only sign-up with a
  bare user, which is reported as `UnconfirmedEmail`.
- `data/sync/LibrarySync.kt` + `LibrarySyncTest` â€” pull, merge, write, push with a
  revision guard and one re-pull retry; 401 refreshes once then signs out; failures never
  touch the device library; an unconfigured build returns `UNAVAILABLE` without a request.
- `data/sync/AccountStore.kt` â€” tokens, synced ids and remote revision in their own
  DataStore `cuppa_account`, shared per process through `CuppaApplication.account`
  (necessary: DataStore refuses two live instances on one file, and tests build several
  containers).
- `data/repository/SyncingLibraryRepository.kt` â€” local write first, fire-and-forget push
  in the application scope.
- `AppContainer` â€” builds transport, auth and sync, exposes `account`, `auth`, `sync`, and
  a `library` wrapped by the syncing decorator; syncs once on construction.
- Settings gains **Account**: email + password, sign in, create account, sync now, sign
  out, and one non-blocking sync line. Copy is in `strings.xml` (`account_*`, `sync_*`).
- `build.gradle.kts` reads repo-root `.env.local` into `BuildConfig.SUPABASE_URL` /
  `SUPABASE_ANON_KEY`; a build without the file compiles and Settings says accounts are
  not configured.

**Not done for Android sync:**

1. No instrumented test of the Account UI. Only unit tests cover auth, merge and sync.
2. No end-to-end run against the live project. Requires a confirmed account.
3. The user must **re-run `supabase/schema.sql`**: `user_id` now carries
   `default auth.uid()`. Without it a client insert has no primary key and every push
   fails. This was pasted once before the default existed, so assume it is stale.
4. The arrival-summary screen is intentionally absent (user rejected it).

### Lessons from this stretch (do not repeat)

- **Two agents writing the same Android files destroyed each other's work** for an hour:
  one re-added deletion logic another had removed, and tests oscillated between red and
  green. Keep exactly one writer per tree, and check `Get-Item *.LastWriteTime` when a file
  changes under you.
- The Android sync agent reported "finished" while `LibrarySync` did not exist. Verify
  claims with a build, never with a message.
- `Modifier.height` is coerced to the parent, `requiredHeight` is not. Test viewports need
  the latter; hosted phones are narrower than 400 dp, so use 320 dp for interactions.

## 3. Verification cheat sheet

From `C:\Users\Ikhwan\Downloads\Projects\Coffee\android` (PowerShell):

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:Path = "$env:ANDROID_HOME\platform-tools;$env:Path"
.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --console=plain
```

- Emulators: `Cuppa_API_24` (running as `emulator-5554`) and `Medium_Phone_API_36.1`
  (start with `emulator.exe -avd Medium_Phone_API_36.1 -port 5590 -read-only -no-window
  -no-audio -no-snapshot -gpu swiftshader_indirect`). Set `ANDROID_SERIAL` per run.
- **ADB trap:** an old `C:\adb\adb.exe` (version 1.0.32) exists and shadows the SDK one.
  Always put `$env:LOCALAPPDATA\Android\Sdk\platform-tools` first on `PATH`.
- User's physical phone: **Redmi Note 9S, Android 15 (API 35), LineageOS**, serial
  `2fab58ef`, connected by USB. For real-device checks only; the automated suite runs on
  the emulators.
- Instrumented results only appear in the HTML report
  `app/build/reports/androidTests/connected/debug/<fqcn>.html`; strip tags to read them.
- PowerShell quirks: `git`/`npm` stderr appears as `NativeCommandError`; filter with
  `Select-String`. Single-quoted strings containing `{0}` or `'` break the parser â€”
  prefer `node -e` for JSON. `Invoke-RestMethod` is fine; `Invoke-WebRequest` prompts
  in NonInteractive mode.

GitHub: repo `ikhwan-93/Cuppa`, no `gh` CLI. Use the REST API with a token obtained via
`git credential fill`. Hosted Android workflow `.github/workflows/android.yml` runs
build + API 24 + API 36; iOS workflow `.github/workflows/ios-build.yml` (on `ios`
branch) runs simulator tests then an unsigned device IPA. iOS CI is **red** on
`84d4b2d` and later commits: the simulator test step fails and the "assert tests ran"
and unsigned-IPA steps are skipped. The iOS agent believed the test-count assertion
(`EXPECTED_TESTS: '22'`) was in place â€” verify before trusting.

## 4. What has been done (verified evidence)

### Web (branch `phase-1-release-gates`, pushed; PR open, unmerged)
- Phase 1 release gates complete. Final gate: lint exit 0, typecheck exit 0,
  `npm test` 16 files / 336 tests, `npm run build` 27 static pages,
  Playwright 386 passed / 1 skipped.
- `mobile-and-wake-lock` branch: 4 commits (`75a46c7` â€¦ `ada47a5`), committed but
  **never pushed**. Wake lock is active only while a brew is running or paused and the
  user is not an observer.
- Not done: merging the PR, Vercel deployment, the user's own visual review, real
  Safari/Firefox, screen-reader pass, OS text size/forced colours, logo decision.

### Android (branch `android-phase-2`, pushed)
- Plans Aâ€“D all complete (scaffold/core, validation/backup, storage, design/browse).
  Plan E (editor/settings/backup) and Plan F (guided brew) are implemented. Plan G
  (verification) exists as checklist + CI.
- **Local full gate on `584666c`:** lint, unit tests, debug assembly, and
  **104/104 instrumented tests on both API 24 and API 36** â€” all green.
- **Hosted CI green at `686089d`** (run 47746005082), which predates the later brew
  fixes. Hosted CI on `584666c` failed on two Explorer tests; those were fixed as
  `dc21dc7`/`686089d` (test viewport assumptions), and the green run is the evidence.
- Committed fixes after that green run: `a92838e` (brew recovery: failed session write
  no longer freezes the timer; restored running brews skip missed cues and fire the next
  one; corrupt snapshots discarded, temporary read failures preserved) and `584666c`
  (navigation test now delivers notification taps on the main thread). Both are pushed;
  neither has a fresh hosted run.
- Known-open Android items: fresh hosted run for the current head; real-device checks
  (locked-screen tones, vibration, notification controls, rotation, TalkBack on the
  Redmi); two medium findings from the branch review: deleting the original recipe
  while finished (fixed in `8c351ec`, targeted tests crash during teardown on compact
  width, unverified) and dirty-editor notification routing (same commit).
- Android review report: `docs/verification/android-branch-review.md`;
  emulator results: `docs/verification/android-preflight.md`.

### iOS (branch `ios`, worktree `C:\Users\Ikhwan\.local\share\opencode\worktree\6b85ee\ios`)
- Simulator-verified browsing milestone at `f9ad1c4`, hosted macOS run green, unsigned
  device IPA built and uploaded.
- Later commits (see git log on `ios`) added: duplicate from My recipes, stale
  notification-tap fixes, per-field editor errors, localized copy, CI test-count
  assertion, brew identity fixes, docs. **CI is currently red** on the simulator test
  step; the branch is at `33ed5f9` and pushed; worktree is clean.
- No sync code on iOS yet (the agent was stopped before writing any).
- Signed builds and TestFlight are out of scope until the user supplies an Apple team,
  certificates and App Store Connect access.

### Accounts/sync design and schema
- `e7fe37a` â€” design, plan, `supabase/schema.sql`, pushed to `android-phase-2`.
- The user created the table and ran the first paste. Signed-out reads are refused.
  Re-run the grant lines if signed-in writes are still refused.

## 5. Open user decisions (do not decide these yourself)

1. Two brew-affecting recipe findings, both still uncommitted in the catalog:
   - **F1** milk temperature 60 Â°C vs the sources' 150â€“160 Â°F.
   - **F2** iced Americano 100 mL dilution vs the source's optional 30 mL and its stated
     preference for none.
   Audit report: `docs/superpowers/reports/2026-12-07-recipe-fidelity.md` (never commit).
2. Logo decision, copy and visual judgement passes (doc 06).
3. Git author identity.
4. Whether to merge the Phase 1 PR, push `mobile-and-wake-lock`, deploy to Vercel.
5. Apple developer account for signed iOS builds and TestFlight.

## 6. Next actions

1. **Android sync is committed at `3bbe679`; finish verifying it.** API 24 is 104/104
   green. Confirm API 36, then confirm hosted CI on the new head. Then either add an
   Account-UI instrumented test or widen an existing Settings test to cover sign-in
   refusal copy, the quiet merge and sign-out.
2. **Live end-to-end check.** Requires one confirmed account. Re-run
   `supabase/schema.sql` first: `user_id` now carries `default auth.uid()`, without which
   a client insert has no primary key. Then sign in on the emulator, create a recipe,
   confirm the row appears in the table, sign in on a second emulator and confirm the
   recipe arrives with no summary screen.
3. Then resume iOS: fix the red simulator step, then implement iOS sync to the same spec.
4. Then web sync on a new branch off the phase-1 work, updating docs 00/03/06.
5. Then real-device checks with the Redmi, and the deferred visual/accessibility passes.

Work one lane at a time; the user found the three parallel sync jobs hard to follow.

