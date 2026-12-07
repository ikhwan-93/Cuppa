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
}
