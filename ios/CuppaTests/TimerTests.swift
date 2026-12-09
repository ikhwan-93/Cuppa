import XCTest
@testable import Cuppa

final class TimerTests: XCTestCase {
    @MainActor func testPauseRecoveryAndReset() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let brew = BrewStore(fileURL: file)
        brew.prepare(recipe, dose: 300)
        XCTAssertFalse(FileManager.default.fileExists(atPath: file.path))
        brew.startOrPause()
        XCTAssertEqual(brew.snapshot?.state, "running")
        brew.startOrPause()
        XCTAssertEqual(brew.snapshot?.state, "paused")
        let restored = BrewStore(fileURL: file)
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
        let restored = BrewStore(fileURL: file)
        XCTAssertEqual(restored.snapshot?.state, "finished")
        XCTAssertEqual(restored.elapsed, Double(recipe.method.durationSeconds!))
    }
    @MainActor func testNotificationTapAfterResetDoesNotPresent() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let recipe = try XCTUnwrap(Catalog.bundled().first)
        let brew = BrewStore(fileURL: file)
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
        let brew = BrewStore(fileURL: file)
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
        let brew = BrewStore(fileURL: file)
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
        let brew = BrewStore(fileURL: file)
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
        let brew = BrewStore(fileURL: file)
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
        let brew = BrewStore(fileURL: file, setIdleTimerDisabled: { log.values.append($0) })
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
        _ = BrewStore(fileURL: file, setIdleTimerDisabled: { log.values.append($0) })
        XCTAssertEqual(log.values.last, true, "A restored running brew holds the screen on")
    }
}
