import Foundation

/// One HTTP request, with no dependency on `URLSession`, so the sync lane can be
/// driven by a fake in tests and by the real session in the app.
struct SyncRequest: Sendable, Equatable {
    var method: String
    var url: String
    var headers: [String: String]
    var body: String? = nil
}

enum SyncReply: Sendable, Equatable {
    case status(Int, String)

    /// No reply at all: no network, a refused connection or a timeout.
    case offline
}

protocol SyncTransport: Sendable {
    func call(_ request: SyncRequest) async -> SyncReply
}

/// The real transport. A failure to reach the server becomes `.offline` rather
/// than an error, so every caller has one place to handle "no network".
final class URLSessionTransport: SyncTransport, @unchecked Sendable {
    private let session: URLSession
    init(session: URLSession = .shared) { self.session = session }

    func call(_ request: SyncRequest) async -> SyncReply {
        guard let url = URL(string: request.url) else { return .offline }
        var outgoing = URLRequest(url: url)
        outgoing.httpMethod = request.method
        outgoing.timeoutInterval = 30
        for (key, value) in request.headers { outgoing.setValue(value, forHTTPHeaderField: key) }
        if let body = request.body { outgoing.httpBody = Data(body.utf8) }
        do {
            let (data, response) = try await session.data(for: outgoing)
            guard let http = response as? HTTPURLResponse else { return .offline }
            return .status(http.statusCode, String(decoding: data, as: UTF8.self))
        } catch {
            return .offline
        }
    }
}

/// What the last sync did, which is the one line Settings shows.
enum SyncStatus: String, Sendable, Equatable {
    /// The account copy and the device agree.
    case synced
    /// Nothing was sent because there is no network or the server is busy.
    case offline
    /// Nothing was sent because the device is signed out or the session expired.
    case signedOut
    /// The local write stands, but the account copy has not accepted it yet.
    case notOnAccount
    /// The build has no URL or key, so accounts cannot be reached.
    case unavailable
}

/// The ids the device knew after the last successful sync, plus the row revision.
struct SyncState: Sendable, Equatable, Codable {
    var syncedIds: Set<String> = []
    var remoteRevision: Int = 0
    var hasAccountCopy: Bool = false
}

/// A signed-in session: exactly the values the app needs to keep.
struct AccountSession: Sendable, Equatable, Codable {
    var userId: String
    var email: String
    var accessToken: String
    var refreshToken: String
    var expiresAtEpochSeconds: Int
}

/// The persisted session and arrival bookkeeping.
protocol AccountProviding: AnyObject {
    func currentSession() -> AccountSession?
    func replace(_ session: AccountSession)
    func clear()
}

/// The account's library exactly as the server holds it: recipes and favorite ids.
struct LibraryRecord: Sendable {
    var revision: Int
    var recipes: [Recipe]
    var favoriteIds: [String]
}

/// The device's library as a merge input: no revision, only what can be read.
struct LibrarySnapshot: Sendable {
    var recipes: [Recipe]
    var favoriteIds: [String]

    /// The `library` column value: `{ recipes: [...], favoriteIds: [...] }`.
    func encoded() throws -> Data {
        let payload: [String: Any] = ["recipes": try recipes.map(SyncWire.object), "favoriteIds": favoriteIds]
        return try JSONSerialization.data(withJSONObject: payload, options: [.sortedKeys])
    }
}

/// One field-level helper so a recipe is encoded the same way the catalog is,
/// with absent optionals left out rather than written as `null`.
enum SyncWire {
    static func object(_ recipe: Recipe) throws -> [String: Any] {
        let data = try JSONEncoder().encode(recipe)
        guard let object = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw ValidationError(code: "invalid_field", path: "/recipes")
        }
        return object
    }
}
