# Android preflight — 2026-12-07

**Status: preliminary.** Plans E/F were changing. Run the [Plan G checklist](../superpowers/plans/2026-12-07-android-verification.md) again on the integrated revision.

| Resource / gate | Observation |
|---|---|
| API 24 | `emulator -list-avds` lists `Cuppa_API_24`; `adb devices -l` showed `emulator-5554` online and `getprop ro.build.version.sdk` returned `24`. Left shared emulator untouched for concurrent E/F changes. |
| API 36 | `Medium_Phone_API_36.1` listed; `system-images/android-36.1` installed. No online API 36 device at inventory time. CI requests API 36. |
| Physical | No physical handset in adb inventory. Screen-off real-device permission/cue behavior, audible tone, haptics, sensor rotation and TalkBack usability remain unverified. |
| Candidate automation | No integrated E/F run, hosted workflow URL or final connected reports yet. Do not attribute existing working-directory reports to this candidate. |

**Isolated baseline:** Archived `android/` and `shared/` at `84828f52e876b6d3c35bff7c8860053f70548e14`. With Temurin 17.0.21, `gradlew.bat --offline --max-workers=2 :app:lintDebug :app:testDebugUnitTest :app:assembleDebug` exited 0 in 1m28s. Unit XML: 193 tests, zero failures/errors/skips. Lint: zero errors, four warnings. Debug APK SHA-256: `6af0dda1c30dea1d1478e52723493fcf9da207998ca34f4b00d940ba78c56f3c`. Local evidence: `%TEMP%/opencode/plan-g-81b20877-f6a0-487f-abbd-469573c1b023/gradle.log` and sibling `android/app/build/`. Workflow YAML parsed locally; hosted runner execution remains pending.
