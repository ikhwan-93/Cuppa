package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.MAX_CATALOG_ENTRIES
import com.cuppa.coffee.core.model.MAX_CUSTOM_RECIPES
import com.cuppa.coffee.core.model.MAX_FAVORITE_IDS
import com.cuppa.coffee.core.model.RELEASE_MAX_ENTRIES
import com.cuppa.coffee.core.model.RELEASE_MIN_ENTRIES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrimitivesTest {

    @Test
    fun theSharedLimitsMatchDocTwo() {
        assertEquals(1000, MAX_CATALOG_ENTRIES)
        assertEquals(500, MAX_CUSTOM_RECIPES)
        assertEquals(1500, MAX_FAVORITE_IDS)
        assertEquals(16, RELEASE_MIN_ENTRIES)
        assertEquals(20, RELEASE_MAX_ENTRIES)
    }

    @Test
    fun normalizeTextTrimsTheEndsAndKeepsInteriorSpaces() {
        assertEquals("Bench test", normalizeText("  Bench test  "))
        assertEquals("a  b", normalizeText("  a  b  "))
    }

    /** Java's `Char.isWhitespace()` excludes these, but JavaScript's `\s` does not. */
    @Test
    fun normalizeTextTrimsUnicodeWhiteSpaceJavaDoesNotRecognise() {
        assertEquals("Bench", normalizeText("\u00A0Bench\u00A0"))
        assertEquals("Bench", normalizeText("\u3000Bench"))
        assertEquals("Bench", normalizeText("\uFEFFBench"))
        assertEquals("Bench", normalizeText("\u202FBench\u205F"))
    }

    /** Review Focus 4: NFD input must come back composed, or the data forks. */
    @Test
    fun normalizeTextComposesDecomposedInput() {
        val normalized = normalizeText("Cafe\u0301")
        assertEquals("Caf\u00E9", normalized)
        assertEquals(4, scalarLength(normalized))
    }

    @Test
    fun scalarLengthCountsCodePointsNotUtf16Units() {
        assertEquals(3, scalarLength("abc"))
        assertEquals(1, scalarLength("\uD83D\uDE00"))
        assertEquals(3, scalarLength("a\uD83D\uDE00b"))
    }

    /** Review Focus 3: an 80-code-point title of emoji must pass an 80 limit. */
    @Test
    fun scalarLengthCountsEightyEmojiAsEighty() {
        val title = "\uD83D\uDE00".repeat(80)
        assertEquals(160, title.length)
        assertEquals(80, scalarLength(title))
    }

    @Test
    fun isCuratedIdAcceptsSlugsAndRefusesEverythingElse() {
        assertTrue(isCuratedId("kasuya-4-6"))
        assertFalse("too short", isCuratedId("ab"))
        assertFalse("too long", isCuratedId("a".repeat(65)))
        assertFalse("uppercase", isCuratedId("Kasuya"))
        assertFalse("underscore", isCuratedId("kasuya_46"))
        assertFalse("custom prefix", isCuratedId("custom-foo"))
        assertFalse("empty", isCuratedId(""))
        assertFalse("trailing dash", isCuratedId("kasuya-"))
    }

    @Test
    fun isCustomIdAcceptsOnlyAversionFourUuid() {
        assertTrue(isCustomId("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"))
        assertFalse(isCustomId("custom-not-a-uuid"))
        assertFalse("uppercase hex", isCustomId("custom-3F1C8A52-6b1e-4c3d-9a8b-2d4e6f708192"))
        assertFalse("version 3", isCustomId("custom-3f1c8a52-6b1e-3c3d-9a8b-2d4e6f708192"))
        assertFalse("variant c", isCustomId("custom-3f1c8a52-6b1e-4c3d-ca8b-2d4e6f708192"))
    }

    @Test
    fun isCanonicalTimestampChecksTheCalendarAsWellAsTheShape() {
        assertTrue(isCanonicalTimestamp("2026-01-02T03:04:05.006Z"))
        assertFalse("impossible day", isCanonicalTimestamp("2026-02-30T00:00:00.000Z"))
        assertFalse("month 13", isCanonicalTimestamp("2026-13-01T00:00:00.000Z"))
        assertFalse("hour 24", isCanonicalTimestamp("2026-01-01T24:00:00.000Z"))
        assertFalse("no milliseconds", isCanonicalTimestamp("2026-01-01T00:00:00Z"))
        assertFalse("space separator", isCanonicalTimestamp("2026-01-01 00:00:00.000Z"))
        assertTrue("leap year", isCanonicalTimestamp("2024-02-29T00:00:00.000Z"))
        assertFalse("non-leap year", isCanonicalTimestamp("2023-02-29T00:00:00.000Z"))
        assertFalse("century non-leap", isCanonicalTimestamp("1900-02-29T00:00:00.000Z"))
        assertTrue("400-year leap", isCanonicalTimestamp("2000-02-29T00:00:00.000Z"))
        assertFalse("year zero", isCanonicalTimestamp("0000-01-01T00:00:00.000Z"))
        assertFalse("minute 60", isCanonicalTimestamp("2026-01-01T00:60:00.000Z"))
        assertFalse("second 60", isCanonicalTimestamp("2026-01-01T00:00:60.000Z"))
    }

    @Test
    fun isValidSourceUrlAcceptsOnlyAnHttpsUrlWithAHostAndNoCredentials() {
        assertTrue(isValidSourceUrl("https://example.com/a"))
        assertFalse("http", isValidSourceUrl("http://example.com/a"))
        assertFalse("credentials", isValidSourceUrl("https://user:pass@example.com/a"))
        assertFalse("no host", isValidSourceUrl("https://"))
        assertFalse("not a url", isValidSourceUrl("not a url"))
        assertFalse("empty", isValidSourceUrl(""))
        assertFalse("too long", isValidSourceUrl("https://example.com/" + "a".repeat(2029)))
    }

    @Test
    fun theCollectorAccumulatesIssuesInCallOrder() {
        val collector = Collector()
        assertTrue(collector.ok)
        assertEquals(emptyList<Issue>(), collector.issues)

        collector.add("/a", IssueCode.REQUIRED)
        assertFalse(collector.ok)
        collector.add("/b", IssueCode.OUT_OF_RANGE)

        assertEquals(
            listOf(Issue("/a", IssueCode.REQUIRED), Issue("/b", IssueCode.OUT_OF_RANGE)),
            collector.issues,
        )
    }
}
