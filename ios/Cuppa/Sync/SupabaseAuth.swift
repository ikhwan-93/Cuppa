import Foundation

/// One of the spec's named refusals, plus the two that are not the server's fault.
enum AuthOutcome: Sendable, Equatable {
    case signedIn(AccountSession)
    case invalidEmail
    case shortPassword
    case wrongPassword
    case unconfirmedEmail
    case duplicateSignUp
    case offline
    case expired

    /// The server is asking us to wait. Not a refusal: nothing is wrong with the input.
    case rateLimited
    case failed(Int)
}

/// Supabase's email/password endpoints. Input is validated before a request is
/// made, so an absent or malformed address never spends a round trip. No method
/// logs or returns the password, the anon key or a token as text.
struct SupabaseAuth: Sendable {
    /// The shortest password Supabase's default policy accepts.
    static let minimumPasswordLength = 8

    private static let emailPattern = "^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$"
    private static let defaultLifetime = 3600

    private let transport: SyncTransport
    private let baseUrl: String
    private let anonKey: String
    private let now: @Sendable () -> Int

    init(transport: SyncTransport, baseUrl: String, anonKey: String,
         now: @escaping @Sendable () -> Int = { Int(Date().timeIntervalSince1970) }) {
        self.transport = transport
        self.baseUrl = baseUrl
        self.anonKey = anonKey
        self.now = now
    }

    /// A trimmed address, or nil when nothing usable was entered.
    static func validatedEmail(_ raw: String) -> String? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              trimmed.range(of: emailPattern, options: .regularExpression) != nil else { return nil }
        return trimmed
    }

    func signUp(email: String, password: String) async -> AuthOutcome {
        guard let address = Self.validatedEmail(email) else { return .invalidEmail }
        guard password.count >= Self.minimumPasswordLength else { return .shortPassword }
        return await send(path: "signup", body: credentials(email: address, password: password)) { status, body in
            if (200...299).contains(status) {
                // A confirmation-only sign-up answers with a bare user, not a session.
                return self.session(from: body).map(AuthOutcome.signedIn) ?? .unconfirmedEmail
            }
            if self.isDuplicate(body) { return .duplicateSignUp }
            if self.errorCode(body) == "email_not_confirmed" { return .unconfirmedEmail }
            if status == 429 { return .rateLimited }
            return .failed(status)
        }
    }

    func signIn(email: String, password: String) async -> AuthOutcome {
        guard let address = Self.validatedEmail(email) else { return .invalidEmail }
        guard password.count >= Self.minimumPasswordLength else { return .shortPassword }
        return await send(path: "token?grant_type=password", body: credentials(email: address, password: password)) { status, body in
            if (200...299).contains(status) {
                return self.session(from: body).map(AuthOutcome.signedIn) ?? .failed(status)
            }
            if self.errorCode(body) == "email_not_confirmed" { return .unconfirmedEmail }
            if status == 429 { return .rateLimited }
            if status == 400 || status == 401 { return .wrongPassword }
            return .failed(status)
        }
    }

    func refresh(refreshToken: String) async -> AuthOutcome {
        await send(path: "token?grant_type=refresh_token",
                   body: "{\"refresh_token\":\"\(Self.escape(refreshToken))\"}") { status, body in
            if (200...299).contains(status) {
                return self.session(from: body).map(AuthOutcome.signedIn) ?? .expired
            }
            if status == 429 { return .rateLimited }
            if status == 400 || status == 401 { return .expired }
            return .failed(status)
        }
    }

    /// Best effort: a failed sign-out still clears the device's copy.
    @discardableResult
    func signOut(accessToken: String) async -> Bool {
        let reply = await transport.call(SyncRequest(
            method: "POST", url: "\(baseUrl)/auth/v1/logout",
            headers: headers(token: accessToken), body: "{}"))
        if case .offline = reply { return false }
        return true
    }

    /// The one-line sentence Settings shows for a refusal.
    static func sentence(_ outcome: AuthOutcome) -> String {
        switch outcome {
        case .signedIn: return "Signed in."
        case .invalidEmail: return "Enter an email address, like name@example.com."
        case .shortPassword: return "Use at least \(Self.minimumPasswordLength) characters for the password."
        case .wrongPassword: return "That email and password do not match an account."
        case .unconfirmedEmail: return "Confirm your email address first, then sign in."
        case .duplicateSignUp: return "That email already has an account. Sign in instead."
        case .offline: return "No connection. Your recipes stay on this device."
        case .rateLimited: return "Too many attempts. Wait a minute and try again."
        case .expired: return "Your session expired. Sign in again."
        case .failed: return "The account server could not be reached. Try again later."
        }
    }

    /// The test-facing name of an outcome.
    static func name(_ outcome: AuthOutcome) -> String {
        switch outcome {
        case .signedIn: return "signedIn"
        case .invalidEmail: return "invalidEmail"
        case .shortPassword: return "shortPassword"
        case .wrongPassword: return "wrongPassword"
        case .unconfirmedEmail: return "unconfirmedEmail"
        case .duplicateSignUp: return "duplicateSignUp"
        case .offline: return "offline"
        case .rateLimited: return "rateLimited"
        case .expired: return "expired"
        case .failed: return "failed"
        }
    }

    // MARK: - request plumbing

    private func send(path: String, body: String,
                      classify: (Int, String) -> AuthOutcome) async -> AuthOutcome {
        let reply = await transport.call(SyncRequest(
            method: "POST", url: "\(baseUrl)/auth/v1/\(path)", headers: headers(), body: body))
        switch reply {
        case .offline: return .offline
        case let .status(status, responseBody): return classify(status, responseBody)
        }
    }

    private func session(from body: String) -> AccountSession? {
        guard let object = Self.parse(body),
              let access = Self.string(object, "access_token"),
              let refresh = Self.string(object, "refresh_token"),
              let user = object["user"] as? [String: Any],
              let userId = Self.string(user, "id") else { return nil }
        let email = Self.string(user, "email") ?? ""
        let lifetime = (object["expires_in"] as? NSNumber)?.intValue ?? Self.defaultLifetime
        return AccountSession(userId: userId, email: email, accessToken: access,
                              refreshToken: refresh, expiresAtEpochSeconds: now() + lifetime)
    }

    private func errorCode(_ body: String) -> String? {
        guard let object = Self.parse(body) else { return nil }
        return Self.string(object, "error_code") ?? Self.string(object, "code")
    }

    private func isDuplicate(_ body: String) -> Bool {
        if let code = errorCode(body), code == "user_already_exists" || code == "email_exists" { return true }
        return Self.string(Self.parse(body) ?? [:], "message")?
            .range(of: "already registered", options: .caseInsensitive) != nil
    }

    private func headers(token: String? = nil) -> [String: String] {
        var headers = ["apikey": anonKey, "Content-Type": "application/json", "Accept": "application/json"]
        if let token { headers["Authorization"] = "Bearer \(token)" }
        return headers
    }

    private func credentials(email: String, password: String) -> String {
        "{\"email\":\"\(Self.escape(email))\",\"password\":\"\(Self.escape(password))\"}"
    }

    private static func parse(_ body: String) -> [String: Any]? {
        guard let data = body.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        return object
    }

    private static func string(_ object: [String: Any], _ key: String) -> String? {
        (object[key] as? String).flatMap { $0.isEmpty ? nil : $0 }
    }

    private static func escape(_ value: String) -> String {
        value.replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
    }
}
