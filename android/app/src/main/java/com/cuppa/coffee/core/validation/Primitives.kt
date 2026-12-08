package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import java.net.URI
import java.net.URISyntaxException
import java.text.Normalizer

private val CURATED_ID_PATTERN = Regex("^[a-z0-9]+(?:-[a-z0-9]+)*$")
private val CUSTOM_ID_PATTERN =
    Regex("^custom-[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
private val TIMESTAMP_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z$")

/**
 * The characters JavaScript's `\s` matches. `String.trim()` uses
 * `Char.isWhitespace()`, which excludes the no-break space, the ideographic
 * space and the BOM, so trimming with it would fork the data against the web
 * validator.
 */
private val JS_WHITESPACE: Set<Char> = buildSet {
    addAll('\u0009'..'\u000D')
    add('\u0020')
    add('\u00A0')
    add('\u1680')
    addAll('\u2000'..'\u200A')
    add('\u2028')
    add('\u2029')
    add('\u202F')
    add('\u205F')
    add('\u3000')
    add('\uFEFF')
}

fun isCuratedId(id: String): Boolean =
    id.length in 3..64 && CURATED_ID_PATTERN.matches(id) && !id.startsWith("custom-")

fun isCustomId(id: String): Boolean = CUSTOM_ID_PATTERN.matches(id)

/** NFC-normalizes and trims Unicode white space at both ends. */
fun normalizeText(value: String): String {
    val normalized = Normalizer.normalize(value, Normalizer.Form.NFC)
    var start = 0
    while (start < normalized.length && normalized[start] in JS_WHITESPACE) start += 1
    var end = normalized.length
    while (end > start && normalized[end - 1] in JS_WHITESPACE) end -= 1
    return normalized.substring(start, end)
}

/** Counts code points, not UTF-16 units, so an emoji counts once. */
fun scalarLength(value: String): Int = value.codePointCount(0, value.length)

/** C0 and C1 control characters, which no stored text may contain. */
fun hasControlCharacter(value: String): Boolean = value.any { it.code <= 0x1F || it.code in 0x7F..0x9F }

fun isCanonicalTimestamp(value: String): Boolean {
    if (!TIMESTAMP_PATTERN.matches(value)) return false
    val year = value.substring(0, 4).toInt()
    val month = value.substring(5, 7).toInt()
    val day = value.substring(8, 10).toInt()
    val hour = value.substring(11, 13).toInt()
    val minute = value.substring(14, 16).toInt()
    val second = value.substring(17, 19).toInt()
    if (year < 1 || year > 9999) return false
    if (month < 1 || month > 12) return false
    if (day < 1 || day > daysInMonth(year, month)) return false
    if (hour > 23 || minute > 59 || second > 59) return false
    return true
}

private fun daysInMonth(year: Int, month: Int): Int {
    val lengths = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    if (month == 2 && isLeapYear(year)) return 29
    return lengths.getOrElse(month - 1) { 0 }
}

private fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

/**
 * Accepts only an absolute `https` URL with a host and no credentials.
 *
 * `java.net.URI` is stricter than the web's `URL` in two ways: it refuses a
 * space anywhere in the URL, and `host` is null for a non-ASCII (IDN) host. The
 * catalog's sources are ASCII and space-free, so both differences are
 * unreachable through validated data; a source URL with either shape is
 * refused rather than stored.
 */
fun isValidSourceUrl(value: String): Boolean {
    if (value.isEmpty() || scalarLength(value) > 2048) return false
    val uri = try {
        URI(value)
    } catch (invalid: URISyntaxException) {
        return false
    }
    if (uri.scheme != "https") return false
    if (uri.host.isNullOrEmpty()) return false
    if (uri.userInfo != null) return false
    return true
}

/** Accumulates issues in call order so a caller sees every problem at once. */
class Collector {

    private val collected = mutableListOf<Issue>()

    val issues: List<Issue> get() = collected

    val ok: Boolean get() = collected.isEmpty()

    fun add(path: String, code: IssueCode) {
        collected.add(Issue(path, code))
    }
}
