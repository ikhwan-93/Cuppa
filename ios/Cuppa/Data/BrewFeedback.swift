import AVFoundation
import UIKit

@MainActor final class BrewFeedback {
    private var player: AVAudioPlayer?
    func stop() { player?.stop() }
    func play(finished: Bool) {
        guard UIApplication.shared.applicationState == .active else { return }
        if UserDefaults.standard.object(forKey: "cuppa.haptics.v1") as? Bool ?? true {
            if finished { UINotificationFeedbackGenerator().notificationOccurred(.success) }
            else { UIImpactFeedbackGenerator(style: .soft).impactOccurred() }
        }
        guard UserDefaults.standard.object(forKey: "cuppa.sound.v1") as? Bool ?? true,
              let url = Bundle.main.url(forResource: finished ? "finish" : "stage", withExtension: "wav") else { return }
        do {
            try AVAudioSession.sharedInstance().setCategory(.ambient)
            try AVAudioSession.sharedInstance().setActive(true)
            player = try AVAudioPlayer(contentsOf: url)
            player?.play()
        } catch { player = nil }
    }
}
