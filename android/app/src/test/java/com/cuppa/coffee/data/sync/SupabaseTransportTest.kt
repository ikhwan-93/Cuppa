package com.cuppa.coffee.data.sync

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.URLConnection

/**
 * The transport promises that a network it cannot use is [HttpOutcome.Offline] and
 * never an exception, because a caller that has to catch would crash the screen
 * instead of showing "offline". Android refuses a socket without the INTERNET
 * permission by throwing `SecurityException` from inside DNS resolution, which is
 * not an `IOException`, so this is the case that used to kill the app on sign-up.
 */
class SupabaseTransportTest {

    private val request = HttpRequest(
        method = "POST",
        url = "https://example.supabase.co/auth/v1/signup",
        headers = mapOf("apikey" to "test-anon-key"),
        body = """{"email":"brew@example.com","password":"correct horse"}""",
    )

    private fun transport(open: (String) -> URLConnection) = SupabaseTransport(open = open)

    @Test
    fun aPermissionRefusalIsOfflineRatherThanACrash() = runBlocking {
        val refused = transport { throw SecurityException("Permission denied (missing INTERNET permission?)") }
        assertEquals(HttpOutcome.Offline, refused.call(request))
    }

    @Test
    fun aConnectionFailureIsOffline() = runBlocking {
        val unreachable = transport { throw IOException("no route to host") }
        assertEquals(HttpOutcome.Offline, unreachable.call(request))
    }
}
