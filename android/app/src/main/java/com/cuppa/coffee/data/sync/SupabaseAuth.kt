package com.cuppa.coffee.data.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** A signed-in session, exactly the values the app needs to keep. */
data class AccountSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
)

/** One of the spec's named refusals, plus the two that are not the server's fault. */
sealed interface AuthOutcome {
    data class SignedIn(val session: AccountSession) : AuthOutcome
    data object InvalidEmail : AuthOutcome
    data object ShortPassword : AuthOutcome
    data object WrongPassword : AuthOutcome
    data object UnconfirmedEmail : AuthOutcome
    data object DuplicateSignUp : AuthOutcome
    data object Offline : AuthOutcome
    data object Expired : AuthOutcome

    /** The server is asking us to wait. Not a refusal: nothing is wrong with the input. */
    data object RateLimited : AuthOutcome
    data class Failed(val status: Int) : AuthOutcome
}

/**
 * Supabase's email/password endpoints. Input is validated before a request is
 * made, so an absent or malformed address never spends a round trip. No method
 * logs or returns the password, the anon key or a token as text.
 */
class SupabaseAuth(
    private val transport: HttpTransport,
    private val baseUrl: String,
    private val anonKey: String,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
) {

    suspend fun signUp(email: String, password: String): AuthOutcome {
        val address = validatedEmail(email) ?: return AuthOutcome.InvalidEmail
        if (password.length < MIN_PASSWORD) return AuthOutcome.ShortPassword
        return when (
            val reply = transport.call(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/signup",
                    headers = headers(),
                    body = credentials(address, password),
                ),
            )
        ) {
            HttpOutcome.Offline -> AuthOutcome.Offline
            is HttpOutcome.Reply -> when {
                reply.status in 200..299 -> sessionOf(reply.body)?.let { AuthOutcome.SignedIn(it) }
                    // Supabase answers a confirmation-only sign-up with a bare user.
                    ?: AuthOutcome.UnconfirmedEmail

                isDuplicate(reply.body) -> AuthOutcome.DuplicateSignUp
                errorCode(reply.body) == "email_not_confirmed" -> AuthOutcome.UnconfirmedEmail
                reply.status == 429 -> AuthOutcome.RateLimited
                reply.status == 400 && errorCode(reply.body) == "invalid_credentials" ->
                    AuthOutcome.Failed(reply.status)

                else -> AuthOutcome.Failed(reply.status)
            }
        }
    }

    suspend fun signIn(email: String, password: String): AuthOutcome {
        val address = validatedEmail(email) ?: return AuthOutcome.InvalidEmail
        if (password.length < MIN_PASSWORD) return AuthOutcome.ShortPassword
        return when (
            val reply = transport.call(
                HttpRequest(
                    method = "POST",
                    url = "$baseUrl/auth/v1/token?grant_type=password",
                    headers = headers(),
                    body = credentials(address, password),
                ),
            )
        ) {
            HttpOutcome.Offline -> AuthOutcome.Offline
            is HttpOutcome.Reply -> when {
                reply.status in 200..299 -> sessionOf(reply.body)?.let { AuthOutcome.SignedIn(it) }
                    ?: AuthOutcome.Failed(reply.status)

                errorCode(reply.body) == "email_not_confirmed" -> AuthOutcome.UnconfirmedEmail
                reply.status == 429 -> AuthOutcome.RateLimited
                reply.status == 400 || reply.status == 401 -> AuthOutcome.WrongPassword
                else -> AuthOutcome.Failed(reply.status)
            }
        }
    }

    suspend fun refresh(refreshToken: String): AuthOutcome = when (
        val reply = transport.call(
            HttpRequest(
                method = "POST",
                url = "$baseUrl/auth/v1/token?grant_type=refresh_token",
                headers = headers(),
                body = """{"refresh_token":"${escape(refreshToken)}"}""",
            ),
        )
    ) {
        HttpOutcome.Offline -> AuthOutcome.Offline
        is HttpOutcome.Reply -> when {
            reply.status in 200..299 -> sessionOf(reply.body)?.let { AuthOutcome.SignedIn(it) }
                ?: AuthOutcome.Expired

            reply.status == 429 -> AuthOutcome.RateLimited
            reply.status == 400 || reply.status == 401 -> AuthOutcome.Expired
            else -> AuthOutcome.Failed(reply.status)
        }
    }

    /** Best effort: a failed sign-out still clears the device's copy. */
    suspend fun signOut(accessToken: String): Boolean = when (
        transport.call(
            HttpRequest(
                method = "POST",
                url = "$baseUrl/auth/v1/logout",
                headers = headers() + mapOf("Authorization" to "Bearer $accessToken"),
                body = "{}",
            ),
        )
    ) {
        HttpOutcome.Offline -> false
        is HttpOutcome.Reply -> true
    }

    private fun sessionOf(body: String): AccountSession? {
        val obj = parse(body) ?: return null
        val access = obj.string("access_token") ?: return null
        val refresh = obj.string("refresh_token") ?: return null
        val user = obj["user"] as? JsonObject ?: return null
        val userId = user.string("id") ?: return null
        val email = user.string("email").orEmpty()
        val lifetime = obj["expires_in"]?.let { (it as? JsonPrimitive)?.longOrNull } ?: DEFAULT_LIFETIME
        return AccountSession(userId, email, access, refresh, now() + lifetime)
    }

    private fun errorCode(body: String): String? {
        val obj = parse(body) ?: return null
        return obj.string("error_code") ?: obj.string("code")
    }

    private fun isDuplicate(body: String): Boolean {
        val code = errorCode(body)
        if (code == "user_already_exists" || code == "email_exists") return true
        return parse(body)?.string("message")?.contains("already registered", ignoreCase = true) == true
    }

    private fun parse(body: String): JsonObject? = try {
        JSON.parseToJsonElement(body).jsonObject
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

    private fun headers(): Map<String, String> = mapOf(
        "apikey" to anonKey,
        "Content-Type" to "application/json",
        "Accept" to "application/json",
    )

    private fun credentials(email: String, password: String): String =
        """{"email":"${escape(email)}","password":"${escape(password)}"}"""

    companion object {

        /** The shortest password Supabase's default policy accepts. */
        const val MIN_PASSWORD = 8

        private const val DEFAULT_LIFETIME = 3600L

        private val JSON = Json { ignoreUnknownKeys = true }

        private val EMAIL = Regex("^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$")

        /** A trimmed address, or null when nothing usable was entered. */
        fun validatedEmail(raw: String): String? {
            val trimmed = raw.trim()
            return if (EMAIL.matches(trimmed)) trimmed else null
        }

        private fun escape(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}
