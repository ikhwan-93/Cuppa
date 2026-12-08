package com.cuppa.coffee.data.backup

import com.cuppa.coffee.core.backup.MAX_BACKUP_BYTES
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * One byte past the largest accepted document. Reading up to this many bytes is
 * what lets the reader tell "exactly at the limit" from "over the limit".
 */
const val MAX_IMPORT_BYTES = MAX_BACKUP_BYTES + 1

private const val CHUNK_BYTES = 8 * 1024

/**
 * Reads at most [MAX_IMPORT_BYTES] bytes and refuses anything larger.
 *
 * The reported length and the MIME type are never trusted: a document is too
 * large exactly when it still has a byte left after the cap is full.
 */
fun readCapped(input: InputStream, maxBytes: Int = MAX_IMPORT_BYTES): Result<ByteArray> {
    val buffer = ByteArray(CHUNK_BYTES)
    val collected = ByteArrayOutputStream()
    var total = 0

    try {
        while (total < maxBytes) {
            val wanted = minOf(CHUNK_BYTES, maxBytes - total)
            val read = input.read(buffer, 0, wanted)
            if (read == -1) return ok(collected.toByteArray())
            collected.write(buffer, 0, read)
            total += read
        }
        // The cap is full; one more byte means the document is over the limit.
        if (input.read() != -1) {
            return fail(listOf(issue("", IssueCode.TOO_LARGE)))
        }
        return ok(collected.toByteArray())
    } catch (broken: IOException) {
        return fail(listOf(issue("", IssueCode.STORAGE_FAILED)))
    }
}

/**
 * Writes everything, flushes and closes. Success is reported only after the
 * close returns, so a full disk that fails on close is a failure.
 */
fun writeAll(output: OutputStream, bytes: ByteArray): Result<Unit> = try {
    output.write(bytes)
    output.flush()
    output.close()
    ok(Unit)
} catch (broken: IOException) {
    fail(listOf(issue("", IssueCode.STORAGE_FAILED)))
}
