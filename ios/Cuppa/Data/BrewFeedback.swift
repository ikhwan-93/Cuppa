import AVFoundation
import UIKit

/// What the brew store needs from cue feedback. The store holds this rather than
/// a concrete `BrewFeedback` so tests can inject a silent stand-in: the real
/// one drives `AVAudioSession` and the haptic generators, and a test that
/// toggled the audio session up and down on every cue blocked inside the
/// simulator's audio daemon instead of finishing.
@MainActor protocol BrewCueFeedback: AnyObject {
    func stop()
    func play(finished: Bool)
    func playPreCue()
}

/// The real cue feedback: a sound and a haptic for each pour cue, a lighter tick
/// shortly before one, and a release of the audio session when the cue ends.
@MainActor final class BrewFeedback: BrewCueFeedback {
    private var player: AVAudioPlayer?
    /// Releases the audio session once the cue has played out. The category is
    /// set with `.duckOthers`, which lowers other apps' audio for as long as the
    /// session stays active — without this the ducking outlived the cue and the
    /// user's music stayed quiet for the rest of the brew.
    private var releaseTask: Task<Void, Never>?

    func stop() {
        releaseTask?.cancel()
        releaseTask = nil
        player?.stop()
        player = nil
        deactivate()
    }

    func play(finished: Bool) {
        play(sound: finished ? "finish" : "stage") {
            if finished { UINotificationFeedbackGenerator().notificationOccurred(.success) }
            else { UIImpactFeedbackGenerator(style: .rigid).impactOccurred() }
        }
    }

    /// A light tick shortly before a pour cue: quieter than the cue itself so
    /// the two are easy to tell apart by ear.
    func playPreCue() {
        play(sound: "prestage", volume: 0.55) {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
        }
    }

    private var hapticsEnabled: Bool { UserDefaults.standard.object(forKey: "cuppa.haptics.v1") as? Bool ?? true }
    private var soundEnabled: Bool { UserDefaults.standard.object(forKey: "cuppa.sound.v1") as? Bool ?? true }

    private func play(sound name: String, volume: Float = 1, haptic: @MainActor () -> Void) {
        guard UIApplication.shared.applicationState == .active else { return }
        if hapticsEnabled { haptic() }
        guard soundEnabled,
              let url = Bundle.main.url(forResource: name, withExtension: "wav") else { return }
        do {
            // `.playback` plays over the silent switch and other apps' audio;
            // `.ambient` was silenced by the ringer switch and ducked under
            // music, which is why the cue was easy to miss. Other audio keeps
            // playing at a lower level for the length of the cue (a spoken
            // track is mixed under it rather than paused) instead of stopping.
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .default, options: [.duckOthers, .interruptSpokenAudioAndMixWithOthers])
            try session.setActive(true)
            let cue = try AVAudioPlayer(contentsOf: url)
            cue.volume = volume
            cue.play()
            player = cue
            scheduleRelease(after: cue.duration)
        } catch { player = nil; deactivate() }
    }

    /// Hands the audio session back when the cue ends, so other apps' volume is
    /// restored. A newer cue cancels the pending release and starts its own.
    private func scheduleRelease(after seconds: TimeInterval) {
        releaseTask?.cancel()
        releaseTask = Task { [weak self] in
            try? await Task.sleep(for: .seconds(seconds + 0.1))
            guard !Task.isCancelled else { return }
            self?.player?.stop()
            self?.player = nil
            self?.deactivate()
        }
    }

    private func deactivate() {
        try? AVAudioSession.sharedInstance().setActive(false, options: [.notifyOthersOnDeactivation])
    }
}
