import Foundation

/// The account file: the session and the arrival bookkeeping in one JSON file,
/// held apart from `UserDefaults` and from the brew session. It is created with
/// file protection, so the tokens never sit in an exported preference plist,
/// and it is never part of a manual backup.
final class AccountFile: AccountProviding {
    private struct Contents: Codable {
        var session: AccountSession?
        var state: SyncState?
    }

    private let url: URL
    private let lock = NSLock()
    private var cached: Contents?

    init(url: URL? = nil) {
        self.url = url ?? ((try? FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                                         appropriateFor: nil, create: true))?
            .appendingPathComponent("cuppa-account-v1.json"))
            ?? FileManager.default.temporaryDirectory.appendingPathComponent("cuppa-account-v1.json")
    }

    func currentSession() -> AccountSession? { read().session }
    func session() -> AccountSession? { currentSession() }
    func replace(_ session: AccountSession) { update { $0.session = session } }
    func clear() { update { $0.session = nil; $0.state = nil } }
    func state() -> SyncState { read().state ?? SyncState() }
    func write(_ state: SyncState) { update { $0.state = state } }

    private func read() -> Contents {
        lock.lock()
        defer { lock.unlock() }
        if let cached { return cached }
        let contents = (try? Data(contentsOf: url))
            .flatMap { try? JSONDecoder().decode(Contents.self, from: $0) } ?? Contents()
        cached = contents
        return contents
    }

    private func update(_ change: (inout Contents) -> Void) {
        lock.lock()
        defer { lock.unlock() }
        var contents = cached ?? (try? Data(contentsOf: url)).flatMap { try? JSONDecoder().decode(Contents.self, from: $0) } ?? Contents()
        change(&contents)
        cached = contents
        guard let data = try? JSONEncoder().encode(contents) else { return }
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        #if os(iOS)
        try? FileManager.default.setAttributes([.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication],
                                               ofItemAtPath: url.path)
        #endif
    }
}
