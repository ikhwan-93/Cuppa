package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.testing.Fixtures
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrictJsonTest {

    private fun bytes(text: String): ByteArray = text.toByteArray(Charsets.UTF_8)

    private fun assertInvalid(text: String, options: StrictJsonOptions = StrictJsonOptions()) {
        assertInvalidBytes(bytes(text), options)
    }

    private fun assertInvalidBytes(input: ByteArray, options: StrictJsonOptions = StrictJsonOptions()) {
        val result = parseStrictJson(input, options)
        assertTrue("expected a failure, got $result", result is Result.Fail)
        val issues = (result as Result.Fail).issues
        assertEquals("exactly one issue expected, got $issues", 1, issues.size)
        assertEquals("", issues[0].path)
        assertEquals(IssueCode.INVALID_JSON, issues[0].code)
    }

    private fun assertValid(text: String): JsonObject {
        val result = parseStrictJson(bytes(text))
        assertTrue("expected a parsed value, got $result", result is Result.Ok)
        return (result as Result.Ok).value as JsonObject
    }

    @Test
    fun aSimpleObjectParses() {
        val element = assertValid("""{"a":1}""")
        assertEquals(setOf("a"), element.keys)
    }

    @Test
    fun theBundledCatalogParses() {
        val result = parseStrictJson(bytes(Fixtures.text("recipes.json")))
        assertTrue("expected the catalog to parse, got $result", result is Result.Ok)
        assertTrue((result as Result.Ok).value is JsonObject)
    }

    @Test
    fun inputOverTheByteLimitFailsWithTooLarge() {
        val result = parseStrictJson(bytes("123456789"), StrictJsonOptions(maxBytes = 8))
        assertTrue(result is Result.Fail)
        val issues = (result as Result.Fail).issues
        assertEquals(1, issues.size)
        assertEquals("", issues[0].path)
        assertEquals(IssueCode.TOO_LARGE, issues[0].code)
    }

    @Test
    fun trailingContentAfterTheRootValueIsRejected() {
        assertInvalid("""{"a":1} trailing""")
    }

    @Test
    fun truncatedAndEmptyInputIsRejected() {
        assertInvalid("{")
        assertInvalid("")
    }

    @Test
    fun aNumberFollowedByALetterIsRejected() {
        assertInvalid("""{"a":1x}""")
    }

    @Test
    fun aLeadingZeroIsRejected() {
        assertInvalid("""{"a":01}""")
    }

    @Test
    fun aRawControlCharacterInsideAStringIsRejected() {
        assertInvalid("{\"a\":\"\u0001\"}")
    }

    @Test
    fun aLoneHighSurrogateEscapeIsRejected() {
        assertInvalid("""{"a":"\ud800"}""")
    }

    @Test
    fun aLoneLowSurrogateEscapeIsRejected() {
        assertInvalid("""{"a":"\udc00"}""")
    }

    @Test
    fun aValidSurrogatePairIsAccepted() {
        assertValid("""{"a":"\ud83d\ude00"}""")
    }

    @Test
    fun nestingUpToTheDepthLimitIsAcceptedAndBeyondItIsRejected() {
        fun nested(levels: Int): String = "{\"a\":".repeat(levels) + "1" + "}".repeat(levels)
        assertValid(nested(12))
        assertInvalid(nested(13))
    }

    @Test
    fun oneLeadingBomIsAcceptedAndTwoAreRejected() {
        assertValid("\uFEFF{\"a\":1}")
        assertInvalid("\uFEFF\uFEFF{\"a\":1}")
    }

    /** Review Focus 1: a duplicate key must not silently collapse. */
    @Test
    fun aDuplicateKeyIsRejected() {
        assertInvalid("""{"a":1,"a":2}""")
    }

    /** Review Focus 2: invalid UTF-8 must be refused, not replaced with U+FFFD. */
    @Test
    fun invalidUtf8BytesAreRejectedAndValidMultibyteTextIsAccepted() {
        val invalid = byteArrayOf(
            0x7B, 0x22, 0x61, 0x22, 0x3A, 0x22, 0xFF.toByte(), 0x22, 0x7D,
        )
        assertInvalidBytes(invalid)

        val valid = byteArrayOf(
            0x7B, 0x22, 0x61, 0x22, 0x3A, 0x22, 0xC3.toByte(), 0xA9.toByte(), 0x22, 0x7D,
        )
        val result = parseStrictJson(valid)
        assertTrue("expected a parsed value, got $result", result is Result.Ok)
    }
}
