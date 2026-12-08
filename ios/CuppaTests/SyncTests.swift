import XCTest
@testable import Cuppa

/// The sync lane: Supabase sign-in, the row that holds the account library, the arrival
/// merge, the sync cycle and the account file. Every network call goes through a fake
/// transport, so no test reaches Supabase.
final class SyncTests: XCTestCase {

    // MARK: - fakes

    private final class FakeTransport: SyncTransport, @unchecked Sendable {
        var replies: [(SyncRequest) -> SyncReply] = []
        private(set) var requests: [SyncRequest] = []
        init() {}
        func call(_ request: SyncRequest) async -> SyncReply {
            requests.append(request)
            guard !replies.isEmpty else { return .offline }
            return replies.removeFirst()(request)
        }
    }

    private func reply(_ status: Int, _ body: String) -> (SyncRequest) -> SyncReply {
        { _ in .status(status, body) }
    }

    /// The body Supabase returns for a successful password grant.
    private let sessionBody = """
    {"access_token":"access-1","refresh_token":"refresh-1","expires_in":3600,\
    "user":{"id":"600d1fa0-d7c0-48a8-b2d4-7147da14525f","email":"someone@example.com"}}
    """
    private let userId = "600d1fa0-d7c0-48a8-b2d4-7147da14525f"

    private func customRecipe(title: String, updatedAt: String) throws -> Recipe {
        var recipe = try XCTUnwrap(Catalog.bundled().first { $0.category == .espresso })
        recipe.id = "custom-" + UUID().uuidString.lowercased()
        recipe.provenance = nil
        recipe.title = title
        recipe.createdAt = "2026-12-07T00:00:00.000Z"
        recipe.updatedAt = updatedAt
        return recipe
    }

    // MARK: - input checks

    func testEmailIsTrimmedAndRejectedWhenMalformed() {
        XCTAssertEqual(SupabaseAuth.validatedEmail("  someone@example.com "), "someone@example.com")
        for bad in ["", "someone", "someone@", "@example.com", "someone@example", "a b@example.com", "someone@example..com"] {
            XCTAssertNil(SupabaseAuth.validatedEmail(bad), "\(bad) must not be accepted")
        }
    }

    // MARK: - sign in

    func testSignInSpendsNoRequestOnABadAddress() async {
        let transport = FakeTransport()
        let auth = SupabaseAuth(transport: transport, baseUrl: "https://example.test", anonKey: "key", now: { 0 })
        let outcome = await auth.signIn(email: "not-an-address", password: "longenough")
        guard case .invalidEmail = outcome else { return XCTFail("expected invalidEmail, got \(outcome)") }
        XCTAssertTrue(transport.requests.isEmpty, "A malformed address must not reach the server")
    }

    func testShortPasswordIsRefusedLocally() async {
        let transport = FakeTransport()
        let auth = SupabaseAuth(transport: transport, baseUrl: "https://example.test", anonKey: "key", now: { 0 })
        let outcome = await auth.signIn(email: "someone@example.com", password: "short")
        guard case .shortPassword = outcome else { return XCTFail("expected shortPassword, got \(outcome)") }
        XCTAssertTrue(transport.requests.isEmpty)
    }

    func testSignInKeepsTheSessionItWasGiven() async {
        let transport = FakeTransport()
        transport.replies = [reply(200, sessionBody)]
        let auth = SupabaseAuth(transport: transport, baseUrl: "https://example.test", anonKey: "key", now: { 1000 })
        let outcome = await auth.signIn(email: "someone@example.com", password: "longenough")
        guard case .signedIn(let session) = outcome else { return XCTFail("expected signedIn, got \(outcome)") }
        XCTAssertEqual(session.userId, userId)
        XCTAssertEqual(session.accessToken, "access-1")
        XCTAssertEqual(session.refreshToken, "refresh-1")
        XCTAssertEqual(session.expiresAtEpochSeconds, 4600)
        let request = try? XCTUnwrap(transport.requests.first)
        XCTAssertEqual(request?.method, "POST")
        XCTAssertEqual(request?.url, "https://example.test/auth/v1/token?grant_type=password")
        XCTAssertEqual(request?.headers["apikey"], "key")
    }

    func testSignInNamesEachRefusal() async {
        let cases: [(Int, String, String)] = [
            (400, #"{"error_code":"email_not_confirmed"}"#, "unconfirmedEmail"),
            (400, #"{"error_code":"invalid_credentials"}"#, "wrongPassword"),
            (429, #"{"error_code":"over_email_send_rate_limit"}"#, "rateLimited"),
            (500, #"{}"#, "failed"),
        ]
        for (status, body, expected) in cases {
            let transport = FakeTransport()
            transport.replies = [reply(status, body)]
            let auth = SupabaseAuth(transport: transport, baseUrl: "https://example.test", anonKey: "key", now: { 0 })
            let outcome = await auth.signIn(email: "someone@example.com", password: "longenough")
            XCTAssertEqual(SupabaseAuth.name(outcome), expected, "\(status) \(body)")
        }
    }

    func testOfflineIsItsOwnOutcome() async {
        let transport = FakeTransport()
        transport.replies = [{ _ in .offline }]
        let auth = SupabaseAuth(transport: transport, baseUrl: "https://example.test", anonKey: "key", now: { 0 })
        let outcome = await auth.signIn(email: "someone@example.com", password: "longenough")
        guard case .offline = outcome else { return XCTFail("expected offline, got \(outcome)") }
    }

    func testDuplicateSignUpIsNamed() async {
        let transport = FakeTransport()
        transport.replies = [reply(422, #"{"error_code":"user_already_exists","msg":"User already registered"}"#)]
        let auth = SupabaseAuth(transport: transport, baseUrl: "https://example.test", anonKey: "key", now: { 0 })
        let outcome = await auth.signUp(email: "someone@example.com", password: "longenough")
        guard case .duplicateSignUp = outcome else { return XCTFail("expected duplicateSignUp, got \(outcome)") }
    }

    func testEveryOutcomeHasItsOwnSentence() {
        let outcomes: [AuthOutcome] = [.invalidEmail, .shortPassword, .wrongPassword, .unconfirmedEmail,
                                       .duplicateSignUp, .offline, .rateLimited, .expired, .failed(500), .signedIn(
                                        AccountSession(userId: userId, email: "", accessToken: "", refreshToken: "", expiresAtEpochSeconds: 0))]
        let sentences = outcomes.map { SupabaseAuth.sentence($0) }
        XCTAssertEqual(Set(sentences).count, outcomes.count, "Every outcome needs its own sentence")
        XCTAssertFalse(sentences.contains { $0.isEmpty })
    }

    // MARK: - merge

    @MainActor private func store() -> LibraryStore { LibraryStore(inMemory: true) }

    @MainActor func testArrivalAddsTheLaterEditAndKeepsATieLocal() throws {
        let library = store()
        let mine = try customRecipe(title: "Mine", updatedAt: "2026-12-07T00:00:00.000Z")
        try library.save(mine, expectedUpdatedAt: nil)
        var older = mine
        older.title = "Their older edit"
        older.updatedAt = library.recipes[0].updatedAt

        let first = try ArrivalMerge.merge(local: library.snapshot, remote: LibraryRecord(revision: 0, recipes: [older], favoriteIds: []), syncedIds: [])
        XCTAssertEqual(first.summary, ArrivalSummary())
        XCTAssertEqual(first.merged.recipes.first?.title, "Mine", "A tie keeps the device copy")

        var newer = mine
        newer.title = "Their newer edit"
        newer.updatedAt = "2999-01-01T00:00:00.000Z"
        let second = try ArrivalMerge.merge(local: library.snapshot, remote: LibraryRecord(revision: 0, recipes: [newer], favoriteIds: []), syncedIds: [])
        XCTAssertEqual(second.summary.recipesChanged, 1)
        XCTAssertEqual(second.merged.recipes.first?.title, "Their newer edit")
    }

    @MainActor func testArrivalHonoursOnlyDeletionsTheDeviceHasSeen() throws {
        let library = store()
        let seen = try customRecipe(title: "Seen", updatedAt: "2026-12-07T00:00:00.000Z")
        let unseeded = try customRecipe(title: "Never synced", updatedAt: "2026-12-07T00:00:00.000Z")
        try library.save(seen, expectedUpdatedAt: nil)
        try library.save(unseeded, expectedUpdatedAt: nil)
        // The account no longer holds `seen`; `unseeded` was never in the account.
        let merge = try ArrivalMerge.merge(local: library.snapshot, remote: LibraryRecord(revision: 0, recipes: [], favoriteIds: []),
                                           syncedIds: [seen.id])
        XCTAssertEqual(merge.summary.deletionsHonoured, 1)
        XCTAssertEqual(merge.merged.recipes.map(\.id), [unseeded.id])
    }

    @MainActor func testFavoritesAreTheUnionLimitedToKnownIds() throws {
        let library = store()
        let recipe = try customRecipe(title: "Owned", updatedAt: "2026-12-07T00:00:00.000Z")
        try library.save(recipe, expectedUpdatedAt: nil)
        library.toggleFavorite(recipe.id)
        let merge = try ArrivalMerge.merge(local: library.snapshot,
                                           remote: LibraryRecord(revision: 0, recipes: [], favoriteIds: [recipe.id, "not-a-recipe"]),
                                           syncedIds: [])
        XCTAssertEqual(Set(merge.merged.favoriteIds), [recipe.id], "An id neither side can resolve is not a favorite")
        XCTAssertEqual(merge.summary.favoritesAdded, 0, "It was already a favorite on this device")
    }

    // MARK: - device record

    @MainActor func testDeviceRecordCarriesTheWireFieldsTheServerStores() throws {
        let library = store()
        let recipe = try customRecipe(title: "Wire", updatedAt: "2026-12-07T00:00:00.000Z")
        try library.save(recipe, expectedUpdatedAt: nil)
        let object = try XCTUnwrap(JSONSerialization.jsonObject(with: try library.snapshot.encoded() as Data) as? [String: Any])
        XCTAssertNotNil(object["recipes"] as? [Any])
        XCTAssertNotNil(object["favoriteIds"] as? [Any])
    }

    // MARK: - sync cycle

    @MainActor func testEmptyAccountGetsTheDeviceLibraryPushedWithItsOwner() async throws {
        let transport = FakeTransport()
        let library = store()
        let recipe = try customRecipe(title: "Mine", updatedAt: "2026-12-07T00:00:00.000Z")
        try library.save(recipe, expectedUpdatedAt: nil)
        let account = FakeAccountStore()
        account.session = AccountSession(userId: userId, email: "someone@example.com", accessToken: "access-1",
                                         refreshToken: "refresh-1", expiresAtEpochSeconds: 9999999999)
        let sync = LibrarySync(transport: transport, baseUrl: "https://example.test", anonKey: "key",
                               account: account, library: library, curatedIds: [], state: { SyncState() },
                               saveState: { account.written = $0 })
        transport.replies = [reply(200, "[]"),
                             reply(201, #"[{"revision":1}]"#)]
        let status = await sync.syncOnArrival()
        XCTAssertEqual(status, .synced)
        XCTAssertEqual(transport.requests.count, 2)
        let push = try XCTUnwrap(transport.requests.last)
        XCTAssertEqual(push.method, "POST")
        XCTAssertEqual(push.url, "https://example.test/rest/v1/cuppa_library")
        XCTAssertEqual(push.headers["Authorization"], "Bearer access-1")
        let body = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(push.body!.utf8)) as? [String: Any])
        XCTAssertEqual(body["user_id"] as? String, userId, "The insert names its owner")
        XCTAssertEqual(body["revision"] as? Int, 1)
        let inner = try XCTUnwrap(body["library"] as? [String: Any])
        XCTAssertEqual((inner["recipes"] as? [Any])?.count, 1)
        XCTAssertEqual(account.written?.remoteRevision, 1)
        XCTAssertEqual(account.written?.hasAccountCopy, true)
    }

    @MainActor func testRefusedRevisionPullsAgainAndRetriesOnce() async throws {
        let transport = FakeTransport()
        let library = store()
        let row = #"[{"revision":4,"library":{"recipes":[],"favoriteIds":[]}}]"#
        let account = FakeAccountStore()
        account.session = AccountSession(userId: userId, email: "", accessToken: "access-1", refreshToken: "refresh-1", expiresAtEpochSeconds: 9999999999)
        let sync = LibrarySync(transport: transport, baseUrl: "https://example.test", anonKey: "key",
                               account: account, library: library, curatedIds: [], state: { SyncState(hasAccountCopy: true, remoteRevision: 4) },
                               saveState: { account.written = $0 })
        transport.replies = [reply(200, row),                         // pull
                             reply(200, "[]"),                        // refused: no row matched
                             reply(200, row),                         // fresh pull
                             reply(200, #"[{"revision":5}]"#)]        // retry accepted
        let status = await sync.syncOnArrival()
        XCTAssertEqual(status, .synced)
        XCTAssertEqual(transport.requests.count, 4)
        XCTAssertEqual(transport.requests[2].url, "https://example.test/rest/v1/cuppa_library?select=library,revision")
        XCTAssertTrue(transport.requests[3].url?.contains("revision=eq.4") == true)
    }

    @MainActor func testRateLimitedRefreshKeepsTheSession() async throws {
        let transport = FakeTransport()
        let library = store()
        let account = FakeAccountStore()
        account.session = AccountSession(userId: userId, email: "", accessToken: "expired", refreshToken: "refresh-1", expiresAtEpochSeconds: 0)
        let sync = LibrarySync(transport: transport, baseUrl: "https://example.test", anonKey: "key",
                               account: account, library: library, curatedIds: [], state: { SyncState() },
                               saveState: { _ in })
        transport.replies = [reply(401, "{}"), reply(429, "{}")]
        let status = await sync.syncOnArrival()
        XCTAssertEqual(status, .offline, "A rate limit is a wait, not a refusal")
        XCTAssertNotNil(account.session, "A 429 must never sign the device out")
    }

    @MainActor func testExpiredRefreshSignsOutAndLeavesTheLibrary() async throws {
        let transport = FakeTransport()
        let library = store()
        let recipe = try customRecipe(title: "Keep me", updatedAt: "2026-12-07T00:00:00.000Z")
        try library.save(recipe, expectedUpdatedAt: nil)
        let account = FakeAccountStore()
        account.session = AccountSession(userId: userId, email: "", accessToken: "expired", refreshToken: "refresh-1", expiresAtEpochSeconds: 0)
        let sync = LibrarySync(transport: transport, baseUrl: "https://example.test", anonKey: "key",
                               account: account, library: library, curatedIds: [], state: { SyncState() },
                               saveState: { _ in })
        transport.replies = [reply(401, "{}"), reply(400, #"{"error_code":"invalid_grant"}"#)]
        let status = await sync.syncOnArrival()
        XCTAssertEqual(status, .signedOut)
        XCTAssertNil(account.session)
        XCTAssertEqual(library.recipes.map(\.id), [recipe.id], "Sign-out never touches the device library")
    }

    @MainActor func testUnconfiguredBuildMakesNoRequest() async {
        let transport = FakeTransport()
        let sync = LibrarySync(transport: transport, baseUrl: "", anonKey: "",
                               account: FakeAccountStore(), library: store(), curatedIds: [], state: { SyncState() },
                               saveState: { _ in })
        let status = await sync.syncOnArrival()
        XCTAssertEqual(status, .unavailable)
        XCTAssertTrue(transport.requests.isEmpty)
    }

    // MARK: - account file

    func testAccountFileKeepsTheSessionAndArrivalStateApartFromSettings() throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: url) }
        let file = AccountFile(url: url)
        XCTAssertNil(file.session())
        let session = AccountSession(userId: userId, email: "someone@example.com", accessToken: "a", refreshToken: "r", expiresAtEpochSeconds: 1)
        file.replace(session)
        XCTAssertEqual(file.session(), session)
        XCTAssertEqual(file.state(), SyncState())
        file.write(SyncState(syncedIds: ["custom-x"], remoteRevision: 7, hasAccountCopy: true))
        XCTAssertEqual(file.state(), SyncState(syncedIds: ["custom-x"], remoteRevision: 7, hasAccountCopy: true))
        XCTAssertEqual(file.session(), session, "Writing the arrival state keeps the session")
        file.clear()
        XCTAssertNil(file.session())
        XCTAssertEqual(file.state(), SyncState(), "Sign-out drops the arrival state with the session")
        let text = try String(contentsOf: url, encoding: .utf8)
        XCTAssertFalse(text.contains("access"), "After sign-out no token text remains on disk")
    }
}

/// A session that lives only for one test.
final class FakeAccountStore: AccountProviding, @unchecked Sendable {
    var session: AccountSession?
    var written: SyncState?
    init(session: AccountSession? = nil) { self.session = session }
    func currentSession() -> AccountSession? { session }
    func replace(_ session: AccountSession) { self.session = session }
    func clear() { session = nil }
}
