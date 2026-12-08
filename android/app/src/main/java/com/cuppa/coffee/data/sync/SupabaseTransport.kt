package com.cuppa.coffee.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection

/**
 * The one real transport: `HttpURLConnection`, off the main thread, with a short
 * timeout so a sync never hangs a screen. A failure to connect is [HttpOutcome.Offline]
 * and never an exception, so callers treat the network as absent rather than broken.
 *
 * Android refuses the socket itself, before any connection attempt, when the app does
 * not hold `android.permission.INTERNET`: DNS resolution throws `SecurityException`,
 * which is not an [IOException]. A transport that only caught `IOException` let that
 * escape and killed the process, so the platform's refusal is offline too.
 *
 * [open] exists so the refusal is testable without a device; production uses the default.
 */
class SupabaseTransport(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 20_000,
    private val open: (String) -> URLConnection = { URL(it).openConnection() },
) : HttpTransport {

    override suspend fun call(request: HttpRequest): HttpOutcome = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (open(request.url) as HttpURLConnection).apply {
                requestMethod = request.method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                request.headers.forEach { (name, value) -> setRequestProperty(name, value) }
                if (request.body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            if (request.body != null) {
                connection.outputStream.use { it.write(request.body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            HttpOutcome.Reply(status, text)
        } catch (_: IOException) {
            HttpOutcome.Offline
        } catch (_: SecurityException) {
            HttpOutcome.Offline
        } finally {
            connection?.disconnect()
        }
    }
}
