# Plan F: Android guided brew

Contracts: docs 00 (elapsed time, frozen recipe and recovery), 03 (cue envelopes and accessible status), and 04 (Android ownership, notification and verification).

1. Drive one application controller from `reduceTimer`, `reconcileTimer`, and `SessionStore`. Serialize restore, controls, scheduler transitions and persistence. Use elapsed realtime while live and validate boot count before using a persisted monotonic anchor.
2. Attach one scheduler for a visible activity or a live opted-in service. Reconcile silently across inactive intervals. Keep clock display subscriptions separate from cue delivery; pause, finish and reset must cancel pending cues.
3. Implement one sonification SoundPool and haptic player. Stage: 660 Hz/90 ms and 35 ms pulse. Finish: 660/880 Hz with 60 ms gap and 35/60/50 ms haptic pattern. Respect preferences, system settings and missing hardware.
4. Start the special-use foreground service only from visible Start/Resume. Verify permission, app notifications and channel. Post silent ongoing notification 101 immediately, reject stale session controls, keep paused controls available, and remove promptly on termination. Surface fallback to in-app operation.
5. Integrate explicit brew entry from detail and valid scaling, return-to-brew from the shell and notification. Freeze recipe at Start. Announce stage/status changes without reading each clock tick.
6. Exercise stale controls, owner handoff, permission loss, restore, finish/reset and navigation. Coordinate Gradle access with Plan E; run lintDebug, testDebugUnitTest, assembleDebug, API 24/36 connected tests and real-device notification/audio/rotation checks. Record unavailable checks separately from passing results.
