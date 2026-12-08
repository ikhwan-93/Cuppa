# iOS library and brewing implementation plan

**Goal:** Complete native local library, editor, backup, Settings and guided brewing.
**Architecture:** Validated Codable records feed transactional SwiftData storage. SwiftUI owns drafts; committed state and frozen sessions survive relaunch. Pure integer scaling and timer transitions remain independently testable.
**Tech stack:** Swift 6, iOS 17+, SwiftUI, SwiftData, Foundation, UserNotifications, AVFoundation. No dependencies or signing.
**Spec:** docs/00-ARCHITECTURE.md, docs/01-DESIGN-SYSTEM.md, docs/02-DATA-SCHEMA.md, docs/03-WEB-SPEC.md, docs/05-IOS-SPEC-AND-CLOUD-BUILD.md.

## Constraints and review focus
- Work only on ios branch/worktree; immutable shared seed, no Android changes.
- Reject malformed, duplicate-key, oversize, unknown-field imports before changes.
- Preserve store on errors; stale drafts/previews cannot overwrite newer data.
- Freeze sessions independently of later recipe deletion/editing; paused time never advances.
- OS notification delay and physical-device checks remain explicit limitations.

## Milestones
- [ ] Core: Codable decimal quantities, strict JSON framing and field validation, shared validation/scaling fixtures.
- [ ] Library: versioned SwiftData entities, transactions/revision checks, custom CRUD and favorites; reopen-container persistence tests.
- [ ] UI: native editor with stable stage IDs, dirty dismissal, field errors and duplicate flow; persistent Explorer and custom list.
- [ ] Backup/Settings: bounded coordinated file reads, merge preview and revision-confirmed import, canonical export, preference persistence; idempotence and stale-preview tests.
- [ ] Brew: pure timer, frozen snapshot, atomic session persistence and wall recovery; visible controls, notifications and foreground cues; fake-clock/recovery tests.
- [ ] Verify: push narrow milestones; macOS simulator tests and unsigned device IPA; fix actual CI failures, report remaining physical-device checks.

For each milestone: add regression tests, implement normal entry points, inspect diff, commit and run hosted CI. No new execution approval needed: user explicitly requested implementation now.
