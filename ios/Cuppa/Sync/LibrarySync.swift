import Foundation

/// Pull, merge, write and push against the account's single library row.
///
/// The row's `revision` is the guard: a write carries the revision it was built
/// on, the server refuses a stale one, and the cycle is retried once after a
/// fresh pull. A failure never changes the device library: only a successful
/// merge is written, through the revision-checked store.
@MainActor
final class LibrarySync {
    private let transport: SyncTransport
    private let baseUrl: String
    private let anonKey: String
    private let account: AccountProviding
    private let library: LibraryStore
    private let curatedIds: [String]
    private let state: () -> SyncState
    private let saveState: (SyncState) -> Void

    /// Set by the last failure so the caller reports the real reason.
    private var lastStatus: SyncStatus = .offline

    private static let returnRepresentation = ["Prefer": "return=representation"]

    init(transport: SyncTransport, baseUrl: String, anonKey: String,
         account: AccountProviding, library: LibraryStore, curatedIds: [String],
         state: @escaping () -> SyncState, saveState: @escaping (SyncState) -> Void) {
        self.transport = transport
        self.baseUrl = baseUrl
        self.anonKey = anonKey
        self.account = account
        self.library = library
        self.curatedIds = curatedIds
        self.state = state
        self.saveState = saveState
    }

    var configured: Bool { !baseUrl.isEmpty && !anonKey.isEmpty }

    private var auth: SupabaseAuth { SupabaseAuth(transport: transport, baseUrl: baseUrl, anonKey: anonKey) }

    /// Sign-in and app start: pull, merge silently, write locally, then push.
    func syncOnArrival() async -> SyncStatus {
        guard configured else { return .unavailable }
        guard let session = account.currentSession() else { return .signedOut }

        var pulled: Remote
        switch await pull(session) {
        case .failed(let status): return status
        case .ok(let remote): pulled = remote
        }

        // Two attempts at most: a refused revision is retried once after a fresh pull.
        for attempt in 0..<2 {
            guard let merged = mergeAndWrite(pulled) else { return lastStatus }
            switch await push(session, remote: pulled, merged: merged) {
            case .accepted: return .synced
            case .stopped(let status): return status
            case .refused:
                guard attempt == 0 else { return .notOnAccount }
                switch await pull(session) {
                case .failed(let status): return status
                case .ok(let remote): pulled = remote
                }
            }
        }
        return .notOnAccount
    }

    /// The hook after a local save, delete or favourite change. It never changes
    /// the device library; a refused push is a status the next sync resolves.
    func pushAfterLocalWrite() async -> SyncStatus {
        guard configured else { return .unavailable }
        guard let session = account.currentSession() else { return .signedOut }
        let stored = state()
        guard stored.hasAccountCopy else { return await syncOnArrival() }

        let remote = Remote(revision: stored.remoteRevision,
                            record: LibraryRecord(revision: stored.remoteRevision, recipes: [], favoriteIds: []),
                            hasRow: true)
        switch await push(session, remote: remote, merged: library.snapshot) {
        case .accepted: return .synced
        case .stopped(let status): return status
        case .refused: return .notOnAccount
        }
    }

    /// Sign out: drop the device's tokens and leave its recipes alone.
    func signOut() async {
        let session = account.currentSession()
        account.clear()
        saveState(SyncState())
        if configured, let session { await auth.signOut(accessToken: session.accessToken) }
    }

    // MARK: - pull

    private enum Pull {
        case ok(Remote)
        case failed(SyncStatus)
    }

    /// The account copy plus the revision a write must be built on.
    private struct Remote {
        var revision: Int
        var record: LibraryRecord
        var hasRow: Bool
    }

    private func pull(_ session: AccountSession) async -> Pull {
        let request = SyncRequest(
            method: "GET", url: "\(baseUrl)/rest/v1/cuppa_library?select=library,revision",
            headers: headers(session))
        let reply: (status: Int, body: String)
        switch await call(session, request) {
        case .offline: return .failed(.offline)
        case .unauthorized: return .failed(.signedOut)
        case .reply(let code, let text): reply = (code, text)
        }
        guard (200...299).contains(reply.status) else {
            lastStatus = reply.status == 401 ? .signedOut : .notOnAccount
            return .failed(lastStatus)
        }

        // No row yet: the account is empty and the first push inserts it.
        guard let row = (Self.array(reply.body)?.first) as? [String: Any] else {
            return .ok(Remote(revision: 0, record: LibraryRecord(revision: 0, recipes: [], favoriteIds: []), hasRow: false))
        }
        guard let revision = (row["revision"] as? NSNumber)?.intValue,
              let stored = row["library"] as? [String: Any],
              let wires = stored["recipes"] as? [Any],
              let favoriteIds = stored["favoriteIds"] as? [String],
              let recipes = Self.recipes(from: wires) else {
            lastStatus = .notOnAccount
            return .failed(lastStatus)
        }
        return .ok(Remote(revision: revision,
                          record: LibraryRecord(revision: revision, recipes: recipes, favoriteIds: favoriteIds),
                          hasRow: true))
    }

    // MARK: - merge

    /// The merged library, or nil when the pull or the write was refused.
    private func mergeAndWrite(_ pulled: Remote) -> LibrarySnapshot? {
        let stored = state()
        do {
            let result = try ArrivalMerge.merge(local: library.snapshot, remote: pulled.record,
                                                syncedIds: stored.syncedIds, curatedIds: curatedIds)
            try library.applyArrival(result.merged)
            return result.merged
        } catch {
            lastStatus = .notOnAccount
            return nil
        }
    }

    // MARK: - push

    private enum Push {
        case accepted
        case refused
        case stopped(SyncStatus)
    }

    private func push(_ session: AccountSession, remote: Remote, merged: LibrarySnapshot) async -> Push {
        let revision = remote.revision + 1
        let request: SyncRequest
        if remote.hasRow {
            request = SyncRequest(
                method: "PATCH",
                url: "\(baseUrl)/rest/v1/cuppa_library?revision=eq.\(remote.revision)",
                headers: headers(session, extra: Self.returnRepresentation),
                body: payload(merged, revision: revision))
        } else {
            // The insert names its own owner. The table fills `user_id` from
            // `auth.uid()` when it has that default, and the policy still decides
            // ownership either way.
            request = SyncRequest(
                method: "POST", url: "\(baseUrl)/rest/v1/cuppa_library",
                headers: headers(session, extra: Self.returnRepresentation),
                body: payload(merged, revision: revision, userId: session.userId))
        }

        let reply: (status: Int, body: String)
        switch await call(session, request) {
        case .offline: return .stopped(.offline)
        case .unauthorized: return .stopped(.signedOut)
        case .reply(let code, let text): reply = (code, text)
        }
        guard (200...299).contains(reply.status) else {
            lastStatus = reply.status == 401 ? .signedOut : .notOnAccount
            return .stopped(lastStatus)
        }

        // With `return=representation`, an empty array means the revision guard
        // matched no row: the write was refused, not applied.
        let rows = Self.array(reply.body)
        if let rows, rows.isEmpty { return .refused }
        let accepted = (rows?.first as? [String: Any]).flatMap { ($0["revision"] as? NSNumber)?.intValue } ?? revision

        saveState(SyncState(syncedIds: Set(merged.recipes.map(\.id)),
                            remoteRevision: accepted, hasAccountCopy: true))
        return .accepted
    }

    private func payload(_ merged: LibrarySnapshot, revision: Int, userId: String? = nil) -> String {
        let libraryObject = (try? merged.encoded()).map { String(decoding: $0, as: UTF8.self) } ?? "{}"
        if let userId, !userId.isEmpty {
            return "{\"user_id\":\"\(Self.escape(userId))\",\"library\":\(libraryObject),\"revision\":\(revision)}"
        }
        return "{\"library\":\(libraryObject),\"revision\":\(revision)}"
    }

    // MARK: - auth

    private enum Outcome {
        case reply(Int, String)
        case offline
        case unauthorized
    }

    /// One request; a 401 refreshes the session once, then signs out when refused.
    private func call(_ session: AccountSession, _ request: SyncRequest) async -> Outcome {
        let first = await transport.call(request)
        switch first {
        case .offline: return .offline
        case .status(let status, let body) where status != 401: return .reply(status, body)
        case .status:
            switch await auth.refresh(refreshToken: session.refreshToken) {
            case .offline: return .offline
            case .signedIn(let refreshed):
                account.replace(refreshed)
                var retried = request
                retried.headers["Authorization"] = "Bearer \(refreshed.accessToken)"
                switch await transport.call(retried) {
                case .offline: return .offline
                case .status(let status, let body): return .reply(status, body)
                }
            // A rate limit is a wait, not a refusal: keep the session and try later.
            case .rateLimited: return .offline
            default:
                account.clear()
                saveState(SyncState())
                return .unauthorized
            }
        }
    }

    private func headers(_ session: AccountSession, extra: [String: String] = [:]) -> [String: String] {
        var headers = ["apikey": anonKey, "Authorization": "Bearer \(session.accessToken)",
                       "Accept": "application/json", "Content-Type": "application/json"]
        for (key, value) in extra { headers[key] = value }
        return headers
    }

    // MARK: - decoding

    private static func array(_ body: String) -> [Any]? {
        guard let data = body.data(using: .utf8) else { return nil }
        return try? JSONSerialization.jsonObject(with: data) as? [Any]
    }

    /// Every record must validate for this build, so a recipe a newer app wrote
    /// refuses the pull instead of being dropped.
    private static func recipes(from wires: [Any]) -> [Recipe]? {
        var recipes: [Recipe] = []
        for wire in wires {
            guard let data = try? JSONSerialization.data(withJSONObject: wire),
                  let recipe = try? JSONDecoder().decode(Recipe.self, from: data) else { return nil }
            do { try Validation.customFields(recipe) } catch { return nil }
            recipes.append(recipe)
        }
        return recipes
    }

    private static func escape(_ value: String) -> String {
        value.replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
    }
}
