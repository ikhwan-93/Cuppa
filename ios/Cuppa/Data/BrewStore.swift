import Foundation
import Observation

struct BrewSnapshot: Codable, Sendable {
    var version = 1
    let recipe: Recipe
    let doseTenths: Int
    var elapsed: Double = 0
    var state = "idle"
    var savedAt = Date()
}

@MainActor @Observable final class BrewStore {
    var snapshot: BrewSnapshot?
    var presented = false
    var errorMessage: String?
    private(set) var displayedSecond = 0
    private var anchor: ContinuousClock.Instant?
    private let clock = ContinuousClock()
    private let file: URL?

    init(fileURL: URL? = nil) {
        file = fileURL ?? (try? FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                           appropriateFor: nil, create: true).appendingPathComponent("cuppa-session-v1.json")
        )
        if let file, let data = try? Data(contentsOf: file), var saved = try? JSONDecoder().decode(BrewSnapshot.self, from: data),
           saved.version == 1, ["running", "paused", "finished"].contains(saved.state),
           saved.elapsed.isFinite, saved.elapsed >= 0, saved.doseTenths >= 50, saved.doseTenths <= 1000 {
            if saved.state == "running" {
                saved.elapsed += max(0, Date().timeIntervalSince(saved.savedAt))
                anchor = clock.now
            }
            snapshot = saved
            reconcile()
        }
    }
    var duration: Double { Double(snapshot?.recipe.method.durationSeconds ?? snapshot?.recipe.method.shotTargetSeconds ?? 0) }
    var elapsed: Double {
        guard let snapshot else { return 0 }
        guard snapshot.state == "running", let anchor else { return snapshot.elapsed }
        let parts = anchor.duration(to: clock.now).components
        return min(duration, snapshot.elapsed + Double(parts.seconds) + Double(parts.attoseconds) / 1e18)
    }
    var active: Bool { snapshot?.state == "running" || snapshot?.state == "paused" }
    func prepare(_ recipe: Recipe, dose: Int) {
        guard !active else { presented = true; return }
        snapshot = BrewSnapshot(recipe: recipe, doseTenths: dose)
        anchor = nil
        presented = true
    }
    func reconcile() {
        displayedSecond = Int(elapsed)
        if snapshot?.state == "running", elapsed >= duration {
            snapshot?.elapsed = duration
            snapshot?.state = "finished"
            anchor = nil
            persist()
        }
    }
    func startOrPause() {
        reconcile()
        guard let state = snapshot?.state, state != "finished" else { return }
        if state == "running" {
            snapshot?.elapsed = elapsed
            snapshot?.state = "paused"
            anchor = nil
        } else {
            snapshot?.state = "running"
            anchor = clock.now
        }
        persist()
    }
    func finish() {
        snapshot?.elapsed = elapsed
        snapshot?.state = "finished"
        anchor = nil
        persist()
    }
    func reset() {
        snapshot?.elapsed = 0
        snapshot?.state = "idle"
        anchor = nil
        persist()
    }
    func persist() {
        guard let file else { errorMessage = "Session storage unavailable."; return }
        do {
            guard var saved = snapshot, saved.state != "idle" else {
                if FileManager.default.fileExists(atPath: file.path) { try FileManager.default.removeItem(at: file) }
                return
            }
            saved.elapsed = elapsed
            saved.savedAt = Date()
            try JSONEncoder().encode(saved).write(to: file, options: .atomic)
        } catch { errorMessage = "Couldn't save brew. Recovery may be unavailable." }
    }
}
