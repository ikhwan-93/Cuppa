# Accounts and sync — implementation plan

**Spec:** `docs/superpowers/specs/2026-12-07-accounts-and-sync.md`

**Order:** Android first (locally verifiable), then iOS, then a decision on web.

## Global constraints

- No new Gradle dependencies on Android. Use `HttpURLConnection` behind a small
  `HttpTransport` interface so every rule is unit-testable with a fake.
- The URL and publishable key are read from the repository's `.env.local` at build time
  into `BuildConfig`. `.env.local` is git-ignored and never committed. A build with no
  key must still compile and must show sign-in as unavailable, so hosted CI stays green.
- Never log or display the key, the password or the session token.
- All network work off the main thread. Failures never touch the local library.
- The manifest declares `android.permission.INTERNET`. Without it Android refuses the socket
  before any connection attempt: DNS resolution throws `SecurityException`, which is not an
  `IOException`, so the transport must map it to offline instead of letting it escape and
  kill the process. This was missed on the first implementation and crashed sign-up.
- A `429` is a wait, not a refusal: it gets its own outcome and its own sentence, and a
  rate-limited token refresh must never sign the device out.
- The insert names its owner: the client sends `user_id` from the session on `POST`, so a
  table without the `auth.uid()` default cannot refuse the first push. The RLS policy still
  decides ownership.

## Android tasks

- [ ] **Schema and config.** `supabase/schema.sql` with the table, RLS policies and a
      policy that only the owner may read or write. Gradle reads `.env.local`.
- [ ] **Client.** `data/sync/SupabaseAuth` (sign up, sign in, refresh, sign out),
      `data/sync/LibrarySync` (pull, push with revision check). Unit tests for every
      refusal: wrong password, unconfirmed email, stale revision, network failure.
- [ ] **Merge.** Pure function `mergeForArrival(local, remote, lastSyncedIds)` returning
      the merged library plus an arrival summary of what was added, changed, favorited and
      deleted. Unit tests for new, changed, deleted and identical records, favorite union
      and tie handling. No summary screen exists: the merge result is written silently.
- [ ] **Session storage.** Token and refresh token in a separate DataStore file, never in
      `cuppa_settings` or the session snapshot.
- [ ] **UI.** Settings gains sign-in, a one-line non-blocking sync status and sign-out.
      Copy is in string resources.
- [ ] **Tests.** Instrumented: sign-in error copy, silent merge on sign-in, push after
      save. Fake transport only, no network.
      `AccountSectionTest` (androidTest) covers the error copy, the confirmation sentence,
      every sync line and both actions, rendered from state alone: no network, no real
      session. `AccountSection` takes state and callbacks for exactly this reason.

## iOS tasks

Same shape with `URLSession` and a fake client. SwiftData stays the local store.

## Verification

- Android: `lintDebug`, `testDebugUnitTest`, `assembleDebug`, `connectedDebugAndroidTest`
  on API 24 and 36.
- iOS: hosted macOS simulator tests plus the unsigned device build.
- End to end (needs the SQL applied and two accounts) is a separate manual step.
