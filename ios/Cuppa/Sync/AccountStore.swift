import Foundation
import Observation

/// The one account the device is signed in to, and the sync status the Settings
/// row shows. It owns the `AccountFile` and runs the sync cycle, so a screen only
/// has to read `session` and call the verbs.
///
/// The library is passed in per call rather than held, so the store can be
/// created before the store it writes through. `curatedIds` is the bundled
/// catalog, set once at launch; it only widens which favorite ids a merge can
/// resolve, so an empty value is safe before the catalog opens.
@MainActor @Observable
final class AccountStore {
    private(set) var session: AccountSession?
    private(set) var status: SyncStatus = .signedOut
    private(set) var busy = false

    /// The bundled catalog's recipe ids, so a stock favorite survives a merge.
    var curatedIds: [String] = []

    private let file: AccountFile
    private let transport: SyncTransport
    private let baseUrl: String
    private let anonKey: String

    /// True when the build carries a URL and key; Settings hides the account
    /// section entirely when it does not.
    var configured: Bool { !baseUrl.isEmpty && !anonKey.isEmpty }
    var signedIn: Bool { session != nil }

    init(file: AccountFile = AccountFile(),
         transport: SyncTransport = URLSessionTransport(),
         baseUrl: String = AccountStore.bundleValue("CuppaSupabaseURL"),
         anonKey: String = AccountStore.bundleValue("CuppaSupabaseAnonKey")) {
        self.file = file
        self.transport = transport
        self.baseUrl = baseUrl
        self.anonKey = anonKey
        self.session = file.currentSession()
    }

    private func sync(_ library: LibraryStore) -> LibrarySync {
        LibrarySync(transport: transport, baseUrl: baseUrl, anonKey: anonKey, account: file,
                    library: library, curatedIds: curatedIds,
                    state: { [file] in file.state() }, saveState: { [file] in file.write($0) })
    }

    private var auth: SupabaseAuth {
        SupabaseAuth(transport: transport, baseUrl: baseUrl, anonKey: anonKey)
    }

    /// The status line under the account section.
    var statusText: String {
        if !configured { return "Accounts are not configured in this build." }
        if busy { return "Syncing..." }
        if !signedIn { return "Your recipes stay on this device." }
        switch status {
        case .synced: return "Your recipes are in step with the account."
        case .offline: return "No connection. Changes stay on this device until the next sync."
        case .signedOut: return "Signed out. Your recipes stay on this device."
        case .notOnAccount: return "Saved here, not yet on the account. The next sync will send it."
        case .unavailable: return "Accounts are not configured in this build."
        }
    }

    func signIn(email: String, password: String, library: LibraryStore) async -> AuthOutcome {
        busy = true
        defer { busy = false }
        let outcome = await auth.signIn(email: email, password: password)
        guard case .signedIn(let newSession) = outcome else { return outcome }
        file.replace(newSession)
        session = newSession
        status = await sync(library).syncOnArrival()
        return outcome
    }

    func signUp(email: String, password: String, library: LibraryStore) async -> AuthOutcome {
        busy = true
        defer { busy = false }
        let outcome = await auth.signUp(email: email, password: password)
        guard case .signedIn(let newSession) = outcome else { return outcome }
        file.replace(newSession)
        session = newSession
        status = await sync(library).syncOnArrival()
        return outcome
    }

    func signOut() async {
        busy = true
        defer { busy = false }
        if let session { await auth.signOut(accessToken: session.accessToken) }
        file.clear()
        session = nil
        status = .signedOut
    }

    /// App start and opening Settings: pull and merge when signed in.
    func refresh(library: LibraryStore) async {
        guard signedIn, !busy else { return }
        busy = true
        defer { busy = false }
        status = await sync(library).syncOnArrival()
    }

    /// After a local save, delete or favorite change.
    func pushAfterLocalWrite(library: LibraryStore) {
        guard signedIn, !busy else { return }
        Task { @MainActor in
            let result = await sync(library).pushAfterLocalWrite()
            if !busy { status = result }
        }
    }

    nonisolated private static func bundleValue(_ key: String) -> String {
        let raw = (Bundle.main.object(forInfoDictionaryKey: key) as? String) ?? ""
        // A build without an xcconfig value keeps the literal `$(NAME)` token.
        return raw.hasPrefix("$(") ? "" : raw
    }
}
