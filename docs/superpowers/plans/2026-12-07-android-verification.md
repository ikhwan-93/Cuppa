# Plan G — Android verification

**Goal:** Establish whether a specific integrated E/F revision meets [doc 04](../../04-ANDROID-SPEC.md#verification). Record failures, skipped cases and device limitations alongside passes. Use [doc 06](../../06-UNSLOP-QA-CHECKLIST.md) for visual and operational acceptance.

## Automated run

- [ ] Freeze the candidate. Record `git rev-parse HEAD`, date, JDK, and clean `git status --short`. Run `.github/workflows/android.yml` on this revision; it builds a debug APK under JDK 17 with compile SDK 36, and runs instrumentation in independent API 24 and API 36 jobs. No release credentials required.
- [ ] Local equivalent: from `android/`, run `bash gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug` (Windows: `./gradlew.bat` in place of `bash gradlew`). Require successful exit, lint report reviewed, unit XML with nonzero tests and no failures, and `app/build/outputs/apk/debug/app-debug.apk`. Inspect shared scaling, validation, backup and timer fixture results, not just task names.
- [ ] On dedicated disposable AVDs, boot one API at a time. Run `adb devices -l`; require only the intended test emulator online. Verify `adb shell getprop ro.build.version.sdk` is respectively 24 or 36. From `android/`, run `bash gradlew :app:connectedDebugAndroidTest --rerun-tasks`. Save `app/build/outputs/androidTest-results` and `app/build/reports/androidTests` under separate API-labeled directories before switching. Require nonzero executed tests without failures on both. Check Room blank create, import atomicity, conflict/out-of-space and revision observer in XML; identify missing cases rather than assuming suite success covers them.

## Interactive checks — use test data and record actual observations

| Input / steps | Required observation |
|---|---|
| Open Explorer → recipe → brew; use system Back. Edit a user recipe, Back while dirty, cancel and return. Rotate running/paused brew and editor with keyboard open. | Correct back stack, no lost draft, reset, duplicate scheduler or clipped actions. |
| Use largest system font, portrait and landscape; navigate Library, recipe, editor, brew and settings in light/dark with TalkBack. | Labels, focus order, headings, reachable controls, stage announced once without per-second chatter. Record screenshots and spoken output. |
| Cues off: Start, Home, wait across a stage; for process recovery use `adb shell am kill com.cuppa.coffee` on the background disposable app, confirm old PID gone via `adb shell pidof com.cuppa.coffee`, then reopen. | Elapsed/stage reconcile silently; no duplicate cues or phantom service. A surviving PID is inconclusive. Repeat for paused session: elapsed stays fixed. |
| Enable background cues on API 33+: deny, start from visible screen, return. Repeat with grant, then revoke in Android settings during brew. On API 24 confirm no runtime notification prompt. | No prompt before opt-in; denied/revoked paths explain foreground fallback. Granted path provides ongoing notification controls; confirm pause/resume affect same session, no catch-up sounds. |
| Finish early, then reset; repeat at natural completion and start another brew. Tap previous notification/action if still accessible. | Completion guidance remains until reset; service/notification removed, old action cannot alter next session; no old tone or vibration. |
| Import valid backup twice, preview conflict; cancel an import; attempt malformed/oversize input or failing destination. Reopen library after each. | No unintended writes on failure/cancel, no duplication, export reports success only after close. Use injected storage-failure tests rather than filling a phone. |

**Physical gate:** On an authorized handset (API 33+ for runtime permission), repeat permission rows and actual rotation using sensors; lock the screen over a stage and finish boundary with cues enabled, then disabled. Listen and feel for a single short stage cue and distinct finish pattern, no retrospective cues after pause/return; repeat with sound/haptics muted and confirm preferences respected. Record model, OS, notification/channel state, speaker route, haptic settings and observed delivery. AVD notifications, simulated rotation and waveform inspection cannot certify real hardware, screen-off OEM behavior, or audible/tactile feedback.

- [ ] File one report per candidate recording revision, workflow URL, artifact/checksum, API/device, check, expected/actual, status (pass/fail/blocked/not run), screenshot or report path, reproduction and retest. Keep unresolved or unexecuted gates explicit. Change to E/F invalidates earlier candidate sign-off.
