import XCTest
@testable import Cuppa

final class CueBox { var values: [String] = [] }

/// A silent stand-in for `BrewFeedback`. The real one drives `AVAudioSession`
/// and the haptic generators: `stop()` alone deactivates the audio session,
/// and every `startOrPause()` calls `stop()`. A test suite that toggled the
/// session on every pause and resume blocked inside the simulator's audio
/// daemon instead of finishing. Cue logic is asserted through `onCue`, and
/// nothing in these tests is about how a cue sounds, so nothing is lost.
@MainActor final class SilentFeedback: BrewCueFeedback {
    func stop() {}
    func play(finished: Bool) {}
    func playPreCue() {}
}

final class TimerTests: XCTestCase {
    @MainActor func testPauseRecoveryAndReset() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let brew = BrewStore(fileURL: file, feedback: SilentFeedback())
        brew.prepare(recipe, dose: 300)
        XCTAssertFalse(FileManager.default.fileExists(atPath: file.path))
        brew.startOrPause()
        XCTAssertEqual(brew.snapshot?.state, "running")
        brew.startOrPause()
        XCTAssertEqual(brew.snapshot?.state, "paused")
        let restored = BrewStore(fileURL: file, feedback: SilentFeedback())
        XCTAssertEqual(restored.snapshot?.state, "paused")
        XCTAssertEqual(restored.snapshot?.recipe.id, recipe.id)
        restored.reset()
        XCTAssertFalse(FileManager.default.fileExists(atPath: file.path))
    }
    @MainActor func testExpiredRunningRecoveryFinishes() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        var snapshot = BrewSnapshot(recipe: recipe, doseTenths: 300)
        snapshot.state = "running"
        snapshot.savedAt = Date().addingTimeInterval(-3600)
        try JSONEncoder().encode(snapshot).write(to: file)
        let restored = BrewStore(fileURL: file, feedback: SilentFeedback())
        XCTAssertEqual(restored.snapshot?.state, "finished")
        XCTAssertEqual(restored.elapsed, Double(recipe.method.durationSeconds!))
    }
    @MainActor func testNotificationTapAfterResetDoesNotPresent() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let brew = BrewStore(fileURL: file, feedback: SilentFeedback())
        brew.prepare(recipe, dose: 300)
        brew.startOrPause()
        let sessionId = try XCTUnwrap(brew.snapshot?.sessionId)
        brew.reset()
        XCTAssertEqual(brew.snapshot?.state, "idle")
        XCTAssertFalse(brew.active)
        brew.presented = false
        XCTAssertFalse(brew.openFromNotification(identifier: "cuppa.\(sessionId).0"))
        XCTAssertFalse(brew.presented, "A tap after reset must not present a waiting brew")
        XCTAssertEqual(brew.snapshot?.state, "idle")
    }
    @MainActor func testNotificationTapAfterFinishDoesNotPresent() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let brew = BrewStore(fileURL: file, feedback: SilentFeedback())
        brew.prepare(recipe, dose: 300)
        brew.startOrPause()
        let sessionId = try XCTUnwrap(brew.snapshot?.sessionId)
        brew.presented = false
        brew.finish()
        XCTAssertEqual(brew.snapshot?.state, "finished")
        XCTAssertFalse(brew.openFromNotification(identifier: "cuppa.\(sessionId).0"))
        XCTAssertFalse(brew.presented, "A tap after finish must not reopen the ended session")
    }
    @MainActor func testNotificationTapForStaleSessionDoesNotPresent() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let brew = BrewStore(fileURL: file, feedback: SilentFeedback())
        brew.prepare(recipe, dose: 300)
        brew.startOrPause()
        let staleId = try XCTUnwrap(brew.snapshot?.sessionId)
        brew.finish()
        // Starting again after the old session ended must issue a new ID.
        brew.prepare(recipe, dose: 250)
        XCTAssertEqual(brew.snapshot?.state, "idle", "An ended session must not carry its state into the new one")
        brew.startOrPause()
        let currentId = try XCTUnwrap(brew.snapshot?.sessionId)
        XCTAssertNotEqual(staleId, currentId)
        // `prepare` presents the brew screen, so the baseline has to be cleared
        // after it: these assertions are about what a tap does, nothing else.
        brew.presented = false
        XCTAssertFalse(brew.openFromNotification(identifier: "cuppa.\(staleId).2"))
        XCTAssertFalse(brew.presented, "A tap for a replaced session must not present the new one")
        XCTAssertFalse(brew.openFromNotification(identifier: "not-a-cuppa-notification"))
        XCTAssertFalse(brew.presented)
        XCTAssertTrue(brew.openFromNotification(identifier: "cuppa.\(currentId).2"))
        XCTAssertTrue(brew.presented, "The owning live session still opens")
    }
    @MainActor func testOpenFromNotificationAfterResetThenPrepareUsesNewId() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let brew = BrewStore(fileURL: file, feedback: SilentFeedback())
        brew.prepare(recipe, dose: 300)
        let waitingId = try XCTUnwrap(brew.snapshot?.sessionId)
        brew.startOrPause()
        brew.finish()
        XCTAssertEqual(brew.snapshot?.sessionId, waitingId, "Finish keeps the session that ended")
        brew.prepare(recipe, dose: 300)
        XCTAssertEqual(brew.snapshot?.state, "idle")
        XCTAssertFalse(brew.openFromNotification(identifier: "cuppa.\(waitingId).0"),
                       "A queued cue from the ended session must not open the new one")
        XCTAssertNotEqual(brew.snapshot?.sessionId, waitingId)
    }
    @MainActor func testNotificationTapWithoutActiveSessionDoesNotPresent() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let brew = BrewStore(fileURL: file, feedback: SilentFeedback())
        XCTAssertNil(brew.snapshot)
        XCTAssertFalse(BrewStore.ownsNotification("cuppa.\(UUID().uuidString).0", snapshot: nil))
        XCTAssertFalse(brew.openFromNotification(identifier: "cuppa.\(UUID().uuidString).0"))
        XCTAssertFalse(brew.presented, "No snapshot means no session to show")
    }

    /// Records every idle-timer write the store makes, so tests can assert the
    /// screen-awake behaviour without touching the real UIApplication.
    private final class IdleTimerLog {
        var values: [Bool] = []
    }

    @MainActor func testABrewHoldsTheScreenAwakeWhileRunningOrPaused() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let log = IdleTimerLog()
        let brew = BrewStore(fileURL: file, setIdleTimerDisabled: { log.values.append($0) }, feedback: SilentFeedback())
        brew.prepare(recipe, dose: 300)
        XCTAssertEqual(log.values.last, false, "A prepared but idle brew does not hold the screen on")
        brew.startOrPause()
        XCTAssertEqual(log.values.last, true, "A running brew keeps the screen awake")
        brew.startOrPause()
        XCTAssertEqual(log.values.last, true, "A paused brew still keeps the screen awake")
        brew.startOrPause()
        brew.reset()
        XCTAssertEqual(log.values.last, false, "Resetting a running brew releases the screen")
        brew.startOrPause()
        brew.finish()
        XCTAssertEqual(log.values.last, false, "A finished brew releases the screen")
    }

    @MainActor func testRestoringARunningBrewHoldsTheScreenAwake() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        var snapshot = BrewSnapshot(recipe: recipe, doseTenths: 300)
        snapshot.state = "running"
        snapshot.savedAt = Date()
        try JSONEncoder().encode(snapshot).write(to: file)
        let log = IdleTimerLog()
        _ = BrewStore(fileURL: file, setIdleTimerDisabled: { log.values.append($0) }, feedback: SilentFeedback())
        XCTAssertEqual(log.values.last, true, "A restored running brew holds the screen on")
    }

    // MARK: - Stage timing

    /// Hoffmann's Ultimate V60: pours at 0, 45 and 75 s, an action at 105 s,
    /// 210 s in total, 500 g of water on a 30 g dose. Its real stage data pins
    /// the timing arithmetic.
    private func hoffmann() throws -> Recipe {
        try XCTUnwrap(Catalog.bundled().first { $0.id == "hoffmann-ultimate-v60" })
    }
    private func hoffmannStages() throws -> [Stage] { try XCTUnwrap(try hoffmann().method.stages) }
    private func timing(_ second: Int, precise: Double? = nil) throws -> BrewStageTiming {
        let recipe = try hoffmann()
        return try XCTUnwrap(BrewStageTiming(stages: hoffmannStages(), second: second, precise: precise ?? Double(second),
                                             totalSeconds: try XCTUnwrap(recipe.method.durationSeconds),
                                             doseTenths: Int64((recipe.doseGrams * 10).rounded()),
                                             baseDoseTenths: Int64((recipe.doseGrams * 10).rounded())))
    }

    func testStageTimingAtStartOfFirstPour() throws {
        let timing = try timing(0)
        XCTAssertEqual(timing.startedAt, 0)
        XCTAssertEqual(timing.elapsed, 0, "The first pour starts with no time elapsed")
        XCTAssertEqual(timing.nextIn, 45, "At 0:00 the next pour is 45 s away")
        XCTAssertEqual(timing.duration, 45)
        XCTAssertEqual(timing.progress, 0, accuracy: 0.001)
        XCTAssertTrue(timing.isPour)
        XCTAssertEqual(timing.nextLabel, "Main pour", "The countdown names the stage it points at")
    }

    func testStageTimingMidPourCountsDownToTheNextCue() throws {
        let timing = try timing(30)
        XCTAssertEqual(timing.startedAt, 0)
        XCTAssertEqual(timing.elapsed, 30)
        XCTAssertEqual(timing.nextIn, 15, "At 0:30 the main pour is 15 s away")
        XCTAssertEqual(timing.progress, 30.0 / 45.0, accuracy: 0.001)
    }

    func testStageTimingCountdownUsesThePreciseClockAndRoundsUp() throws {
        // 14.2 s remain: the whole-second clock would say 14, but rounding up
        // keeps the display at 0:15 until the cue has truly arrived.
        XCTAssertEqual(try timing(30, precise: 30.8).nextIn, 15)
        // 0.4 s remain: it still reads 0:01 rather than a premature 0:00.
        XCTAssertEqual(try timing(44, precise: 44.6).nextIn, 1)
        XCTAssertEqual(try timing(44, precise: 45.0).nextIn, 0, "On the cue itself nothing remains")
    }

    func testStageTimingSwitchesToTheNextStageOnItsCue() throws {
        let timing = try timing(45)
        XCTAssertEqual(timing.startedAt, 45, "At the cue the new stage is already live")
        XCTAssertEqual(timing.elapsed, 0)
        XCTAssertEqual(timing.nextIn, 30, "The finish pour is 30 s after the main pour")
        XCTAssertEqual(timing.progress, 0, accuracy: 0.001)
    }

    func testStageTimingNamesTheNextPoursScaleTarget() throws {
        // The main pour lands on the recipe's own cumulative water, scaled 1:1
        // because the dose matches the recipe.
        let tenths = try XCTUnwrap(try timing(0).nextTargetTenths)
        let recipe = try hoffmann()
        let expected = recipe.method.stages?.dropFirst().first?.cumulativeWaterGrams ?? 0
        XCTAssertEqual(Double(tenths) / 10, expected, accuracy: 0.1, "The next target is the next stage's cumulative water")
        XCTAssertNil(try timing(120).nextTargetTenths, "The last stage is an action with nothing to pour")
    }

    func testStageTimingScalesTheNextTargetWithTheDose() throws {
        let recipe = try hoffmann()
        let stages = try hoffmannStages()
        let doubled = try XCTUnwrap(BrewStageTiming(stages: stages, second: 0, precise: 0,
                                                    totalSeconds: 210, doseTenths: 600, baseDoseTenths: 300))
        XCTAssertEqual(Double(try XCTUnwrap(doubled.nextTargetTenths)) / 10,
                       (try XCTUnwrap(stages[1].cumulativeWaterGrams)) * 2, accuracy: 0.1,
                       "Twice the dose asks for twice the water")
    }

    func testStageTimingOnTheLastStageCountsDownToTheFinish() throws {
        let timing = try timing(120)
        XCTAssertEqual(timing.startedAt, 105, "The settle action is the last stage")
        XCTAssertFalse(timing.isPour, "An action stage has no pour to time")
        XCTAssertNil(timing.nextLabel, "No stage follows the last one")
        XCTAssertEqual(timing.nextIn, 90, "With nothing left to pour, the countdown runs to the end of the brew")
        XCTAssertEqual(timing.duration, 105, "The last stage runs from its cue to the end of the brew")
        XCTAssertEqual(timing.progress, 15.0 / 105.0, accuracy: 0.001)
    }

    func testStageTimingBeforeTheFirstStageIsNil() throws {
        XCTAssertNil(try BrewStageTiming(stages: hoffmannStages(), second: -1, precise: -1, totalSeconds: 210,
                                         doseTenths: 300, baseDoseTenths: 300))
    }

    func testBrewClockFormatsMinutesAndSeconds() {
        XCTAssertEqual(brewClock(0), "0:00")
        XCTAssertEqual(brewClock(45), "0:45")
        XCTAssertEqual(brewClock(75), "1:15")
        XCTAssertEqual(brewClock(210), "3:30")
    }

    func testGramsDropsTheDecimalOnlyWhenWhole() {
        XCTAssertEqual(CuppaFormat.grams(500), "50 g")
        XCTAssertEqual(CuppaFormat.grams(505), "50.5 g")
        XCTAssertEqual(CuppaFormat.grams(55), "5.5 g")
        XCTAssertEqual(CuppaFormat.grams(0), "0 g")
    }

    // MARK: - Pre-cue

    func testPreCueSoundsOnceInTheThreeSecondsBeforeAPour() throws {
        let stages = try hoffmannStages()
        // 42, 43, 44 s are within the lead of the 45 s cue; each is "due" the
        // first time its boundary is seen and not again.
        XCTAssertTrue(brewPreCueDue(stages: stages, second: 42, totalSeconds: 210, lead: 3, playedBoundary: nil),
                      "Nothing has played for the bloom yet, so the tick is due")
        XCTAssertFalse(brewPreCueDue(stages: stages, second: 43, totalSeconds: 210, lead: 3, playedBoundary: 0),
                       "The tick does not repeat every second of the lead")
        // Earlier in the stage there is nothing to announce.
        XCTAssertFalse(brewPreCueDue(stages: stages, second: 41, totalSeconds: 210, lead: 3, playedBoundary: nil))
        // Not on the cue itself; the full cue takes over there.
        XCTAssertFalse(brewPreCueDue(stages: stages, second: 45, totalSeconds: 210, lead: 3, playedBoundary: nil))
        // The second stage gets its own tick: a different index from the bloom's.
        XCTAssertTrue(brewPreCueDue(stages: stages, second: 72, totalSeconds: 210, lead: 3, playedBoundary: 0))
    }

    func testPreCueAlsoWarnsBeforeTheEndOfTheBrew() throws {
        let stages = try hoffmannStages()
        XCTAssertTrue(brewPreCueDue(stages: stages, second: 207, totalSeconds: 210, lead: 3, playedBoundary: nil))
        XCTAssertFalse(brewPreCueDue(stages: stages, second: 207, totalSeconds: 210, lead: 3, playedBoundary: 3),
                       "Once played for the last stage it stays quiet")
        XCTAssertFalse(brewPreCueDue(stages: stages, second: 203, totalSeconds: 210, lead: 3, playedBoundary: nil))
    }

    // MARK: - Cue behaviour in the store

    /// A brew restored from a snapshot paused at `second`, with a log of every
    /// cue it emits. Time is advanced by pausing, writing `elapsed`, and
    /// resuming, which is exactly what a real pause does: while running the
    /// store derives the time from its clock anchor, not from the snapshot.
    @MainActor private func pausedBrew(second: Int) throws -> (brew: BrewStore, cues: CueBox) {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try hoffmann()
        var snapshot = BrewSnapshot(recipe: recipe, doseTenths: 300)
        snapshot.elapsed = Double(second)
        snapshot.state = "paused"
        try JSONEncoder().encode(snapshot).write(to: file)
        let cues = CueBox()
        let brew = BrewStore(fileURL: file, setIdleTimerDisabled: { _ in },
                             onCue: { cues.values.append($0) },
                             feedback: SilentFeedback())
        return (brew, cues)
    }

    /// Moves a running brew to `second` the way real time does.
    @MainActor private func advance(_ brew: BrewStore, to second: Int) {
        brew.startOrPause()                      // pause
        brew.snapshot?.elapsed = Double(second)
        brew.startOrPause()                      // resume
    }

    @MainActor func testResumingDoesNotReplayACueThatPassedWhilePaused() throws {
        let (brew, cues) = try pausedBrew(second: 44)
        XCTAssertEqual(brew.snapshot?.state, "paused")
        // Resume and let one tick pass: the 45 s cue is still ahead.
        brew.startOrPause()
        brew.reconcile(cues: true)
        XCTAssertEqual(brew.displayedSecond, 44, "Time starts again from where it paused")
        XCTAssertFalse(cues.values.contains("cue"), "Resuming must not replay a pour cue: \(cues.values)")
    }

    @MainActor func testARestoredBrewDoesNotReplayCuesItAlreadyPassed() throws {
        // Restored at 2:30, past three cues: only cues from here on may sound.
        let (brew, cues) = try pausedBrew(second: 150)
        brew.startOrPause()
        brew.reconcile(cues: true)
        XCTAssertEqual(brew.displayedSecond, 150)
        XCTAssertFalse(cues.values.contains("cue"), "Cues passed before the reopen are not replayed: \(cues.values)")
    }

    @MainActor func testTheNextCueAfterAResumeStillSounds() throws {
        // Paused at 74, one second before the finish-pour cue, then resumed:
        // when the clock reaches 75 s the cue must fire.
        let (brew, cues) = try pausedBrew(second: 74)
        brew.startOrPause()
        advance(brew, to: 75)
        brew.reconcile(cues: true)
        XCTAssertTrue(cues.values.contains("cue"), "A cue reached while running sounds after a resume: \(cues.values)")
    }

    @MainActor func testAPreCueSoundsOncePerStage() throws {
        let (brew, cues) = try pausedBrew(second: 42)
        brew.startOrPause()
        for second in [42, 43, 44] {
            advance(brew, to: second)
            brew.reconcile(cues: true)
        }
        XCTAssertEqual(cues.values.filter { $0 == "pre" }.count, 1, "Three ticks inside the lead produce one pre-cue: \(cues.values)")
    }

    @MainActor func testAFinishCueSoundsAtTheEnd() throws {
        let (brew, cues) = try pausedBrew(second: 209)
        brew.startOrPause()
        advance(brew, to: 210)
        brew.reconcile(cues: true)
        XCTAssertEqual(brew.snapshot?.state, "finished")
        XCTAssertEqual(cues.values.filter { $0 == "finish" }.count, 1, "One finish cue: \(cues.values)")
    }

    @MainActor func testPreCueOnTheEspressoPathNeverFires() throws {
        // Espresso recipes have no stages; nothing is scheduled to pre-cue.
        XCTAssertFalse(brewPreCueDue(stages: [], second: 10, totalSeconds: 33, lead: 3, playedBoundary: nil))
    }

    // MARK: - Spoken cues

    // `BrewStore` is `@MainActor`, so even its `static let` is main-actor
    // isolated: a non-isolated helper reading `preCueLeadSeconds` does not
    // compile under Swift 6. The helper and the tests that use it are isolated
    // for that reason, exactly like the store tests above.
    @MainActor private func announcement(_ second: Int, state: String = "running", totalSeconds: Int = 210) throws -> (key: String, text: String)? {
        brewCueAnnouncement(recipe: try hoffmann(), state: state, second: second,
                            totalSeconds: totalSeconds, lead: BrewStore.preCueLeadSeconds)
    }

    @MainActor func testSpokenCueAnnouncesAPourWhenItArrives() throws {
        let cue = try XCTUnwrap(announcement(45))
        XCTAssertEqual(cue.text, "Main pour")
        XCTAssertEqual(cue.key, "stage-1")
    }

    @MainActor func testSpokenCueStaysSilentAtTheStartOfTheBrew() throws {
        // The first stage is the brew starting, which the Start button already
        // announced; saying the label again is noise.
        XCTAssertNil(try announcement(0))
    }

    @MainActor func testSpokenCueWarnsBeforeAPourAndKeepsOneKeyForTheWholeLead() throws {
        // Every second of the lead returns the same key, so the view announces
        // once rather than once per second.
        let first = try XCTUnwrap(announcement(42))
        XCTAssertTrue(first.text.contains("Main pour"), first.text)
        XCTAssertEqual(first.key, "pre-0")
        XCTAssertEqual(try announcement(43)?.key, first.key)
        XCTAssertEqual(try announcement(44)?.key, first.key)
        XCTAssertNil(try announcement(41), "Nothing is due outside the lead")
    }

    @MainActor func testSpokenCueWarnsBeforeTheEndOfTheBrew() throws {
        let cue = try XCTUnwrap(announcement(207))
        XCTAssertEqual(cue.text, "Brew finishing soon")
        XCTAssertNil(try announcement(203))
    }

    @MainActor func testSpokenCueAnnouncesTheFinish() throws {
        let cue = try XCTUnwrap(announcement(210))
        XCTAssertEqual(cue.key, "finish")
        XCTAssertEqual(cue.text, "Brew finished. Check the drawdown.")
    }

    @MainActor func testSpokenCueNeverFiresWhilePausedOrIdle() throws {
        XCTAssertNil(try announcement(45, state: "paused"))
        XCTAssertNil(try announcement(45, state: "idle"))
        XCTAssertNil(try announcement(45, state: "finished"))
    }

    @MainActor func testSpokenCueOnAnEspressoShotAnnouncesTheTarget() throws {
        let shot = try XCTUnwrap(Catalog.bundled().first { $0.id == "double-espresso" })
        let seconds = try XCTUnwrap(shot.method.shotTargetSeconds)
        let cue = try XCTUnwrap(brewCueAnnouncement(recipe: shot, state: "running", second: seconds,
                                                    totalSeconds: seconds, lead: 3))
        XCTAssertEqual(cue.text, "Shot target reached. Stop the shot.")
        // A shot has no pour steps, so nothing is announced before the target.
        XCTAssertNil(brewCueAnnouncement(recipe: shot, state: "running", second: 5,
                                         totalSeconds: seconds, lead: 3))
    }
}
