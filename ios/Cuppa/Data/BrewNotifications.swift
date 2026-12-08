import Foundation
import UserNotifications
import UIKit

actor BrewNotifications {
    private var generation = 0
    func reconcile(snapshot: BrewSnapshot?, elapsed: Double, enabled: Bool, sound: Bool) async {
        generation += 1
        let current = generation
        let center = UNUserNotificationCenter.current()
        let existing = await center.pendingNotificationRequests().filter { $0.identifier.hasPrefix("cuppa.") }.map(\.identifier)
        guard current == generation else { return }
        center.removePendingNotificationRequests(withIdentifiers: existing)
        let delivered = await center.deliveredNotifications().filter { $0.request.identifier.hasPrefix("cuppa.") }.map { $0.request.identifier }
        guard current == generation else { return }
        center.removeDeliveredNotifications(withIdentifiers: delivered)
        guard enabled, let snapshot, snapshot.state == "running" else { return }
        let settings = await center.notificationSettings()
        guard current == generation, settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional else { return }
        let duration = snapshot.recipe.method.durationSeconds ?? snapshot.recipe.method.shotTargetSeconds ?? 0
        var boundaries = (snapshot.recipe.method.stages ?? []).enumerated().map { ($0.offset, $0.element.atSeconds, $0.element.label) }
        boundaries.append((boundaries.count, duration, snapshot.recipe.category == .espresso ? "Time check — stop at target weight" : "Check drawdown"))
        let started = ContinuousClock.now
        for (index, seconds, label) in boundaries where Double(seconds) > elapsed {
            guard current == generation else { return }
            let delay = started.duration(to: .now).components
            let remaining = Double(seconds) - elapsed - Double(delay.seconds) - Double(delay.attoseconds) / 1e18
            guard remaining > 0 else { continue }
            let content = UNMutableNotificationContent()
            content.title = label
            content.body = "Notifications may be delayed or silenced. Watch your scale."
            if sound { content.sound = .default }
            let id = "cuppa.\(snapshot.sessionId).\(index)"
            let request = UNNotificationRequest(identifier: id, content: content,
                trigger: UNTimeIntervalNotificationTrigger(timeInterval: max(1, remaining), repeats: false))
            try? await center.add(request)
            if current != generation { center.removePendingNotificationRequests(withIdentifiers: [id]); return }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        return true
    }
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions { [] }
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let identifier = response.notification.request.identifier
        await MainActor.run { NotificationCenter.default.post(name: .init("CuppaOpenBrew"), object: identifier) }
    }
}
