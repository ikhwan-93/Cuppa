package com.cuppa.coffee.data.sync

/**
 * One request the sync layer hands to a transport. Callers never touch
 * `HttpURLConnection` directly, so every status mapping and retry rule is
 * unit-testable with a fake.
 */
data class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String>,
    val body: String? = null,
)

/** The only two things that can happen: the server replied, or it was not reachable. */
sealed interface HttpOutcome {
    data class Reply(val status: Int, val body: String) : HttpOutcome
    data object Offline : HttpOutcome
}

interface HttpTransport {
    suspend fun call(request: HttpRequest): HttpOutcome
}
