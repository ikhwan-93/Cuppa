package com.cuppa.coffee.data.backup

import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class CappedStreamTest {

    /** A stream that never ends, and counts both the calls and the bytes it hands out. */
    private class EndlessStream : InputStream() {
        var readCalls = 0
            private set
        var bytesSupplied = 0
            private set

        override fun read(): Int {
            readCalls += 1
            bytesSupplied += 1
            return 0
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            readCalls += 1
            b.fill(0, off, off + len)
            bytesSupplied += len
            return len
        }
    }

    private class BrokenStream(private val before: Int) : InputStream() {
        private var handedOut = 0

        override fun read(): Int {
            if (handedOut >= before) throw IOException("the pipe broke")
            handedOut += 1
            return 0
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (handedOut >= before) throw IOException("the pipe broke")
            val chunk = minOf(len, before - handedOut)
            b.fill(0, off, off + chunk)
            handedOut += chunk
            return chunk
        }
    }

    private class CloseThrowsStream : OutputStream() {
        var written = 0
            private set

        override fun write(b: Int) {
            written += 1
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            written += len
        }

        override fun close() {
            throw IOException("the disk is full")
        }
    }

    @Test
    fun aStreamOfExactlyTheCapIsAccepted() {
        val bytes = ByteArray(10) { it.toByte() }
        val result = readCapped(ByteArrayInputStream(bytes), maxBytes = 10)

        assertTrue("expected the document to be accepted, got $result", result is Result.Ok)
        assertArrayEquals(bytes, (result as Result.Ok).value)
    }

    @Test
    fun aStreamOneByteOverTheCapIsRefused() {
        val result = readCapped(ByteArrayInputStream(ByteArray(11)), maxBytes = 10)
        assertEquals(Result.Fail(listOf(Issue("", IssueCode.TOO_LARGE))), result)
    }

    /** Review Focus 4: the import stream never ends. */
    @Test
    fun anEndlessStreamIsRefusedWithoutBeingDrained() {
        val stream = EndlessStream()
        val result = readCapped(stream)

        assertEquals(Result.Fail(listOf(Issue("", IssueCode.TOO_LARGE))), result)
        assertTrue(
            "the reader must stop at the cap, supplied ${stream.bytesSupplied}",
            stream.bytesSupplied <= MAX_IMPORT_BYTES + 1,
        )
        assertTrue(
            "the reader must not loop forever, made ${stream.readCalls} calls",
            stream.readCalls <= MAX_IMPORT_BYTES / 8192 + 2,
        )
    }

    @Test
    fun aStreamThatBreaksMidReadIsRefused() {
        val result = readCapped(BrokenStream(before = 100))
        assertEquals(Result.Fail(listOf(Issue("", IssueCode.STORAGE_FAILED))), result)
    }

    @Test
    fun writingWritesEveryByte() {
        val bytes = ByteArray(64) { (it * 3).toByte() }
        val sink = ByteArrayOutputStream()

        val result = writeAll(sink, bytes)
        assertTrue("expected the write to succeed, got $result", result is Result.Ok)
        assertArrayEquals(bytes, sink.toByteArray())
    }

    /** Success is never reported before the stream has closed. */
    @Test
    fun aStreamWhoseCloseThrowsIsRefused() {
        val sink = CloseThrowsStream()
        val result = writeAll(sink, ByteArray(32))

        assertEquals(Result.Fail(listOf(Issue("", IssueCode.STORAGE_FAILED))), result)
        assertEquals("the bytes were still written before the close failed", 32, sink.written)
    }
}
