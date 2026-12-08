package com.cuppa.coffee.data.sync

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sign-in refusals must each be distinguishable, because the screen gives each
 * one its own sentence. The fake transport records what was sent so the test can
 * also prove no request is made for input that is refused locally.
 */
class SupabaseAuthTest {

    private val url = "https://example.supabase.co"
    private val key = "test-anon-key"

    private fun auth(transport: FakeTransport): SupabaseAuth =
        SupabaseAuth(transport, url, key, { })

    private fun errorBody(message: String, code: String = "invalid_credentials"): String =
        """{"code":$code,"error_code":$code,"msg":"$message","message":"$message"}"""

    private fun sessionBody(): String = """
        {"access_token":"access-token","refresh_token":"refresh-token","expires_in":3600,
         "user":{"id":"user-1","email":"brew@example.com"}}
    """.trimIndent()

    @Test
    fun anAbsentOrEmptyEmailIsRefusedWithoutARequest() = runBlocking {
        val transport = FakeTransport()
        assertEquals(AuthOutcome.InvalidEmail, auth(transport).signIn("", "correct horse"))
        assertEquals(AuthOutcome.InvalidEmail, auth(transport).signIn("   ", "correct horse"))
        assertEquals(AuthOutcome.InvalidEmail, auth(transport).signUp("", "correct horse"))
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun anEmailWithoutAnAtSignOrDomainIsInvalid() = runBlocking {
        val transport = FakeTransport()
        listOf("brew", "brew@", "@example.com", "brew@example", "br ew@example.com").forEach {
            assertEquals("for <$it>", AuthOutcome.InvalidEmail, auth(transport).signIn(it, "correct horse"))
        }
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun aShortPasswordIsRefusedWithoutARequest() = runBlocking {
        val transport = FakeTransport()
        assertEquals(AuthOutcome.ShortPassword, auth(transport).signIn("brew@example.com", "short"))
        assertEquals(AuthOutcome.ShortPassword, auth(transport).signUp("brew@example.com", "short"))
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun aSuccessfulSignInReturnsTheSession() = runBlocking {
        val transport = FakeTransport().reply(200, sessionBody())
        val outcome = auth(transport).signIn("brew@example.com", "correct horse")
        val signedIn = outcome as AuthOutcome.SignedIn
        assertEquals("user-1", signedIn.session.userId)
        assertEquals("access-token", signedIn.session.accessToken)
        assertEquals("refresh-token", signedIn.session.refreshToken)
        assertEquals("$url/auth/v1/token?grant_type=password", transport.requests.single().url)
        assertEquals("POST", transport.requests.single().method)
        assertEquals(key, transport.requests.single().headers["apikey"])
    }

    @Test
    fun aWrongPasswordIsItsOwnOutcome() = runBlocking {
        val transport = FakeTransport().reply(400, errorBody("Invalid login credentials"))
        assertEquals(AuthOutcome.WrongPassword, auth(transport).signIn("brew@example.com", "correct horse"))
    }

    @Test
    fun anUnconfirmedEmailIsItsOwnOutcome() = runBlocking {
        val transport = FakeTransport().reply(400, errorBody("Email not confirmed", "email_not_confirmed"))
        assertEquals(AuthOutcome.UnconfirmedEmail, auth(transport).signIn("brew@example.com", "correct horse"))
    }

    @Test
    fun aDuplicateSignUpIsItsOwnOutcome() = runBlocking {
        val transport = FakeTransport()
            .reply(422, errorBody("User already registered", "user_already_exists"))
        assertEquals(AuthOutcome.DuplicateSignUp, auth(transport).signUp("brew@example.com", "correct horse"))
    }

    @Test
    fun aTransportFailureIsOffline() = runBlocking {
        val transport = FakeTransport().fail().fail()
        assertEquals(AuthOutcome.Offline, auth(transport).signIn("brew@example.com", "correct horse"))
        assertEquals(AuthOutcome.Offline, auth(transport).signUp("brew@example.com", "correct horse"))
    }

    @Test
    fun anExpiredRefreshSessionIsExpiredNotOffline() = runBlocking {
        val transport = FakeTransport().reply(400, errorBody("Invalid Refresh Token", "refresh_token_not_found"))
        assertEquals(AuthOutcome.Expired, auth(transport).refresh("stale-refresh-token"))
    }

    @Test
    fun aFailedRefreshWithA401IsExpired() = runBlocking {
        val transport = FakeTransport().reply(401, errorBody("JWT expired", "token_expired"))
        assertEquals(AuthOutcome.Expired, auth(transport).refresh("stale-refresh-token"))
    }

    @Test
    fun signUpThatNeedsConfirmationIsReportedAsUnconfirmed() = runBlocking {
        val transport = FakeTransport().reply(200, """{"id":"user-1","email":"brew@example.com"}""")
        assertEquals(
            AuthOutcome.UnconfirmedEmail,
            auth(transport).signUp("brew@example.com", "correct horse"),
        )
    }

    @Test
    fun anUnknownSignInRefusalIsFailedWithItsStatus() = runBlocking {
        val transport = FakeTransport().reply(500, """{"message":"server exploded"}""")
        assertEquals(AuthOutcome.Failed(500), auth(transport).signIn("brew@example.com", "correct horse"))
    }

    @Test
    fun aRateLimitedSignUpIsItsOwnOutcome() = runBlocking {
        val transport = FakeTransport().reply(
            429,
            errorBody("For security purposes, you can only request this after 5 seconds.", "over_email_send_rate_limit"),
        )
        assertEquals(AuthOutcome.RateLimited, auth(transport).signUp("brew@example.com", "correct horse"))
    }

    @Test
    fun aRateLimitedSignInIsItsOwnOutcome() = runBlocking {
        val transport = FakeTransport().reply(
            429,
            errorBody("Too many requests", "over_request_rate_limit"),
        )
        assertEquals(AuthOutcome.RateLimited, auth(transport).signIn("brew@example.com", "correct horse"))
    }

    @Test
    fun aRateLimitedRefreshIsItsOwnOutcomeRatherThanExpired() = runBlocking {
        val transport = FakeTransport().reply(
            429,
            errorBody("Too many requests", "over_request_rate_limit"),
        )
        assertEquals(AuthOutcome.RateLimited, auth(transport).refresh("refresh-token"))
    }
}
