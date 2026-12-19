import Foundation
import Observation
import UIKit

struct BrewSnapshot: Codable, Sendable {
    var version = 1
    var sessionId = UUID().uuidString
    var recipe: Recipe
    var doseTenths: Int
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
    private let notifications = BrewNotifications()
    private var notificationTask: Task<Void, Never>?
    private let feedback: BrewCueFeedback
    /// Observes every cue the store emits. Tests inject a log to assert which
    /// cues fire and when; production leaves the default and nothing is kept.
    private let onCue: @MainActor (String) -> Void
    private var lastBoundary = 0
    /// The stage index the last pre-cue played for, so the light tick before a
    /// pour sounds once per stage rather than every second. Nil when none has.
    private var lastPreCueBoundary: Int?
    private let file: URL?
    private let setIdleTimerDisabled: @MainActor (Bool) -> Void

    init(fileURL: URL? = nil,
         setIdleTimerDisabled: @escaping @MainActor (Bool) -> Void = { UIApplication.shared.isIdleTimerDisabled = $0 },
         onCue: @escaping @MainActor (String) -> Void = { _ in },
         feedback: BrewCueFeedback? = nil) {
        self.setIdleTimerDisabled = setIdleTimerDisabled
        self.onCue = onCue
        self.feedback = feedback ?? BrewFeedback()
        file = fileURL ?? (try? FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                           appropriateFor: nil, create: true).appendingPathComponent("cuppa-session-v1.json")
        )
        updateIdleTimer()
        if let file, let data = try? Data(contentsOf: file), var saved = try? JSONDecoder().decode(BrewSnapshot.self, from: data),
           saved.version == 1, ["running", "paused", "finished"].contains(saved.state),
           saved.elapsed.isFinite, saved.elapsed >= 0, saved.doseTenths >= 50, saved.doseTenths <= 1000 {
            let maximumDose = saved.recipe.category == .espresso ? 300 : 1000
            guard saved.doseTenths <= maximumDose else { return }
            var validationCopy = saved.recipe
            validationCopy.id = "custom-00000000-0000-4000-8000-000000000000"
            guard (try? Validation.customFields(validationCopy)) != nil else { return }
            let total = Double(saved.recipe.method.durationSeconds ?? saved.recipe.method.shotTargetSeconds ?? 0)
            guard saved.elapsed <= total, UUID(uuidString: saved.sessionId) != nil else { return }
            if saved.state == "running" {
                saved.elapsed += max(0, Date().timeIntervalSince(saved.savedAt))
                anchor = clock.now
            }
            snapshot = saved
            // The brew may be well past several cues after a reopen; treat the
            // stage it is in as already announced so only cues from here on sound.
            lastBoundary = saved.recipe.method.stages?.lastIndex(where: { $0.atSeconds <= Int(elapsed) }) ?? 0
            reconcile()
        }
        updateIdleTimer()
    }
    /// How long before a pour cue the light pre-cue tick sounds.
    static let preCueLeadSeconds = 3
    var duration: Double { Double(snapshot?.recipe.method.durationSeconds ?? snapshot?.recipe.method.shotTargetSeconds ?? 0) }
    var elapsed: Double {
        guard let snapshot else { return 0 }
        guard snapshot.state == "running", let anchor else { return snapshot.elapsed }
        let parts = anchor.duration(to: clock.now).components
        return min(duration, snapshot.elapsed + Double(parts.seconds) + Double(parts.attoseconds) / 1e18)
    }
    var active: Bool { snapshot?.state == "running" || snapshot?.state == "paused" }
    /// The screen stays awake only while a brew is running or paused; a prepared,
    /// finished, reset or absent session releases it. The write goes through the
    /// injectable seam so tests can observe it without touching UIApplication.
    private func updateIdleTimer() { setIdleTimerDisabled(active) }
    /// A tap reopens a session only while this device still owns the same live
    /// session. After finish, reset or a stale/foreign notification nothing is
    /// presented — in particular a nil snapshot never opens an empty brew.
    static func ownsNotification(_ identifier: String, snapshot: BrewSnapshot?) -> Bool {
        guard let snapshot, snapshot.state == "running" || snapshot.state == "paused" else { return false }
        return identifier.hasPrefix("cuppa.\(snapshot.sessionId).")
    }
    /// Returns whether the tapped notification opened the brew screen.
    @discardableResult
    func openFromNotification(identifier: String) -> Bool {
        guard Self.ownsNotification(identifier, snapshot: snapshot) else { return false }
        presented = true
        return true
    }
    func prepare(_ recipe: Recipe, dose: Int) {
        guard !active else { presented = true; return }
        // A new session always starts from a clean snapshot. The fresh session
        // ID invalidates any tap that was queued for the previous session, and
        // an ended or reset session must never carry its elapsed time or its
        // state into the new one - reusing it left the snapshot `finished`, so
        // Start did nothing and the brew screen showed the ended session.
        snapshot = BrewSnapshot(recipe: recipe, doseTenths: dose)
        anchor = nil
        displayedSecond = 0
        lastBoundary = 0
        lastPreCueBoundary = nil
        persist()
        presented = true
    }
    func reconcile(cues: Bool = false) {
        displayedSecond = Int(elapsed)
        let boundary = snapshot?.recipe.method.stages?.lastIndex(where: { $0.atSeconds <= displayedSecond }) ?? 0
        let finished = snapshot?.state == "running" && elapsed >= duration
        let running = snapshot?.state == "running"
        if running, cues, finished || boundary > lastBoundary {
            feedback.play(finished: finished)
            onCue(finished ? "finish" : "cue")
        }
        // The boundary is tracked only while running. A pause freezes the clock,
        // so nothing is crossed while paused and a resume cannot replay a cue.
        if running { lastBoundary = boundary }
        // Pre-cue: a light tick `lead` seconds before each pour cue and before
        // the end of the brew, so the kettle is in hand in time.
        // Espresso recipes have no stages, so they never pre-cue.
        if running, cues, !finished,
           let stages = snapshot?.recipe.method.stages, !stages.isEmpty,
           brewPreCueDue(stages: stages, second: displayedSecond, totalSeconds: Int(duration), lead: Self.preCueLeadSeconds, playedBoundary: lastPreCueBoundary) {
            lastPreCueBoundary = boundary
            feedback.playPreCue()
            onCue("pre")
        }
        if snapshot?.state == "running", elapsed >= duration {
            let total = duration
            snapshot?.elapsed = total
            snapshot?.state = "finished"
            anchor = nil
            persist()
        }
    }
    func startOrPause() {
        feedback.stop()
        reconcile()
        guard let state = snapshot?.state, state != "finished" else { return }
        if state == "running" {
            let currentElapsed = elapsed
            snapshot?.elapsed = currentElapsed
            snapshot?.state = "paused"
            anchor = nil
        } else {
            snapshot?.state = "running"
            anchor = clock.now
        }
        persist()
    }
    func finish() {
        feedback.stop()
        let currentElapsed = elapsed
        snapshot?.elapsed = currentElapsed
        snapshot?.state = "finished"
        anchor = nil
        persist()
    }
    func reset() {
        feedback.stop()
        lastBoundary = 0
        lastPreCueBoundary = nil
        displayedSecond = 0
        snapshot?.elapsed = 0
        snapshot?.state = "idle"
        anchor = nil
        persist()
    }
    func persist() {
        updateIdleTimer()
        reconcileNotifications()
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
    func reconcileNotifications() {
        let current = snapshot
        let elapsed = elapsed
        let enabled = UserDefaults.standard.bool(forKey: "cuppa.backgroundCues.v1")
        let sound = UserDefaults.standard.object(forKey: "cuppa.sound.v1") as? Bool ?? true
        let previous = notificationTask
        notificationTask = Task {
            await previous?.value
            await notifications.reconcile(snapshot: current, elapsed: elapsed, enabled: enabled, sound: sound)
        }
    }
}
