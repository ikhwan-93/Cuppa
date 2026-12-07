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
- The **shared catalog** is `shared/recipes.json`, 18 recipes, single source of truth.
- Specs: `docs/00-ARCHITECTURE.md` through `docs/06-UNSLOP-QA-CHECKLIST.md`.
- **Never** change a recipe's weights, times or source labels. Flag problems with
  evidence instead (two findings still open, see section 5).
- Android: pinned exact dependency versions, no DI framework, TDD (failing test first),
  no new Gradle dependencies without the user's approval.
- **Never** stage or commit: `.env.local` (Supabase key), `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`
  (user's report, untracked by design), `android/.kotlin/`, `.github/workflows/ios-build.yml`
  (a stray copy in this checkout; the real one belongs to the `ios` branch).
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
reads are refused (401), which is correct. `cuppa_ping` is absent (404), harmless.
**`user_id` now has `default auth.uid()`; the user must re-run `schema.sql`** or every
client insert fails for want of a primary key.

### Android sync - committed and green (`3bbe679`, `fa68249`, `42aab67`)

Verified on `fa68249`: `:app:lintDebug :app:testDebugUnitTest :app:assembleDebug`
-> **233 unit tests, 0 failures**, lint **0 errors / 17 warnings**.
`:app:connectedDebugAndroidTest` -> **104/104 on API 24** and **104/104 on API 36.1**.

Hosted CI for `fa68249` was running at handoff
(run 47828185269: https://github.com/ikhwan-93/Cuppa/actions/runs/47828185269).
Last known green hosted run is `686089d`, which predates sync. If the new run is red,
read the failing job's step before touching code.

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
- `build.gradle.kts` reads repo-root `.env.local` into `BuildConfig.SUPABASE_URL` and
  `SUPABASE_ANON_KEY`; a build without that file compiles and Settings says accounts are
  not configured.

Open for Android sync:

1. No instrumented test of the Account UI; unit tests cover auth, merge and sync only.
2. No live end-to-end run; needs a confirmed account.
3. The user must re-run `supabase/schema.sql` (owner default).
4. The arrival summary is intentionally absent.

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

### Web (`phase-1-release-gates`, pushed, PR open, unmerged)
- Phase 1 gates: lint 0, typecheck 0, `npm test` 16 files / 336 tests, `npm run build`
  27 static pages, Playwright 386 passed / 1 skipped.
- `mobile-and-wake-lock`: 4 commits (`75a46c7` ... `ada47a5`), **never pushed**. Wake lock
  only while a brew runs or is paused, and only for the owner.
- Not done: PR merge, Vercel deploy, user's visual review, real Safari/Firefox,
  screen-reader pass, text size/forced colours, logo decision.

### Android (`android-phase-2`, pushed)
- Plans A-D complete; Plan E (editor/settings/backup) and Plan F (guided brew) implemented;
  Plan G is a checklist plus CI.
- Local gate on `584666c`: 104/104 on both APIs. Full suite now 104/104 again on `fa68249`.
- Hosted CI green at `686089d` (run 47746005082). Hosted run for `fa68249` pending.
- Open: fresh hosted run, real-device checks, two medium findings from the branch review
  recorded in `docs/verification/android-branch-review.md` (deleted-original brew flow and
  dirty-editor notification routing, both fixed in `8c351ec` and now covered by the
  teardown fix in `584666c`), and hard-coded English left in `SettingsRoute`/`BrewScreen`.

### iOS (`ios`, worktree above)
- Simulator-verified browsing at `f9ad1c4`, hosted macOS green, unsigned IPA built.
- Later commits added duplicate-from-My-recipes, stale notification fixes, per-field editor
  errors, localized copy, a CI test-count assertion and brew identity fixes.
- **CI currently red** at `84d4b2d` and later: the simulator test step fails, so the
  test-count assertion and the unsigned IPA are skipped. Branch head `33ed5f9`, clean.
- No sync code on iOS. Signed builds and TestFlight need the user's Apple team and certs.

## 5. Open user decisions

1. Two brew-affecting recipe findings, still uncommitted in the catalog: **F1** milk
   temperature 60 C vs the sources' 150-160 F; **F2** iced Americano 100 mL dilution vs the
   source's optional 30 mL and stated preference for none. Report:
   `docs/superpowers/reports/2026-12-07-recipe-fidelity.md` (never commit).
2. Logo decision; copy and visual judgement passes (doc 06).
3. Git author identity.
4. Merge the Phase 1 PR, push `mobile-and-wake-lock`, deploy to Vercel.
5. Apple developer account for signed iOS builds.

## 6. Next actions

1. **Confirm the hosted Android run for `fa68249`.** If red, fix the failing step, re-run,
   and only then call Android sync verified.
2. **Live end-to-end check.** User re-runs `supabase/schema.sql` (owner default), then
   confirm one account's email. Sign in on the emulator, save a recipe, see the row in
   `cuppa_library`, then sign in on the second emulator and confirm the recipe arrives with
   no summary screen. Record the evidence in MEMORY.
3. **Add one instrumented test for the Account section** (sign-in refusal copy and the sync
   line). The UI is currently covered only by unit tests.
4. **Then iOS**: fix the red simulator step, then implement iOS sync to the same spec.
5. **Then web sync** on a new branch off the phase-1 work, updating docs 00/03/06.
6. **Then** real-device checks with the Redmi, plus the deferred visual/accessibility passes.

One lane at a time. The user found three parallel sync jobs hard to follow.
