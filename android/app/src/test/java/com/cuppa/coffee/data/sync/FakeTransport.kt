package com.cuppa.coffee.data.sync

/** A scripted [HttpTransport] for the sync tests; never touches a socket. */
class FakeTransport : HttpTransport {

    data class Sent(val method: String, val url: String, val headers: Map<String, String>, val body: String?)

    val requests = mutableListOf<Sent>()

    private val replies = ArrayDeque<HttpOutcome>()

    fun reply(status: Int, body: String): FakeTransport {
        replies.addLast(HttpOutcome.Reply(status, body))
        return this
    }

    fun fail(): FakeTransport {
        replies.addLast(HttpOutcome.Offline)
        return this
    }

    override suspend fun call(request: HttpRequest): HttpOutcome {
        requests.add(Sent(request.method, request.url, request.headers, request.body))
        return replies.removeFirstOrNull() ?: error("no scripted reply for ${request.method} ${request.url}")
    }
}

/** A no-op sleeper so a retry test does not wait. */
class Sleep(private val record: MutableList<Long> = mutableListOf()) : (Long) -> Unit {
    override fun invoke(milliseconds: Long) {
        record.add(milliseconds)
    }
}
