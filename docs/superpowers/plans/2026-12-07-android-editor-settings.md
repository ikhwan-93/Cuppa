# Android editor, Settings and backup implementation plan

> **For agentic workers:** Use subagent-driven development or executing-plans. Work through the checks below before declaring the feature complete.

**Goal:** Create a custom recipe from My recipes, save and reopen it, edit or delete it, and move a library between devices using a backup file.

**Architecture:** Keep editable strings in a destination-scoped ViewModel; validate a complete custom wire record before passing it to the revision-checked Room repository. Use the existing Settings store and Storage Access Framework transfer implementation. Pass IDs across navigation boundaries.

**Tech stack:** Kotlin, Jetpack Compose, Room, DataStore and the existing Gradle dependencies.

**Spec:** `docs/04-ANDROID-SPEC.md`, `docs/03-WEB-SPEC.md`, `docs/02-DATA-SCHEMA.md`.

## Global constraints

- Preserve dirty drafts across rotation; confirm before leaving. Use the same form in a compact route and expanded dialog.
- Keep curated recipes immutable. Copies get a new custom identity; custom wire records cannot contain curated provenance.
- Only mutate the library on an explicit save, confirmed deletion, confirmed reset, or confirmed import. Keep file I/O off the main thread.

## Review focus

1. A changed or removed recipe must not be overwritten by a stale editor.
2. Changing category or stage kind must not persist fields illegal for the new variant.
3. Back, tab changes and dialog dismissal must protect a dirty draft.
4. A stale import preview must not write to a newer library revision.
5. Cancellation, unreadable storage and malformed backup files must preserve existing records.

## Tasks

- [ ] **Editor:** implement `ui/editor/EditorRoute(container, editId, fromId, onSaved, onBack)`, draft validation and repository persistence. Test empty/invalid inputs, round-trip both methods, duplicate identity, edit timestamps and stale writes.
- [ ] **Navigation and library:** extend `Routes.kt`, `CuppaNavHost.kt`, `Shell.kt`, Library and Detail actions. Test My recipes → Add → Save → reopen through the real graph, cancel/confirm deletion, and leaving a dirty editor.
- [ ] **Settings:** implement `ui/settings/SettingsRoute(container)`. Bind preferences, file pickers, preview, confirmation and unreadable-library recovery. Test cancel, failed reads/writes and stale previews as well as successful transfers.
- [ ] **Verification:** from `android/`, run `gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleDebug :app:connectedDebugAndroidTest`. Record device coverage and any failures.
