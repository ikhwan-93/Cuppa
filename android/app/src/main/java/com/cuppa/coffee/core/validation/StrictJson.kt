package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

data class StrictJsonOptions(
    val maxBytes: Int = 2 * 1024 * 1024,
    val maxDepth: Int = 12,
)

/**
 * Token-level strict reader. A lenient parser silently collapses duplicate keys
 * and accepts nesting of any depth, and `String(bytes, Charsets.UTF_8)` replaces
 * malformed sequences instead of refusing them, so framing is validated here
 * before the value is produced. See `docs/02-DATA-SCHEMA.md` §1.
 */
fun parseStrictJson(
    bytes: ByteArray,
    options: StrictJsonOptions = StrictJsonOptions(),
): Result<JsonElement> {
    if (bytes.size > options.maxBytes) {
        return fail(listOf(issue("", IssueCode.TOO_LARGE)))
    }

    val decoded = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (invalid: CharacterCodingException) {
        return fail(listOf(issue("", IssueCode.INVALID_JSON)))
    }

    // A single leading BOM is stripped; a second one survives and is rejected by
    // the scanner, because it is not JSON whitespace.
    val text = if (decoded.startsWith("\uFEFF")) decoded.substring(1) else decoded

    if (!Scanner(text, options.maxDepth).validate()) {
        return fail(listOf(issue("", IssueCode.INVALID_JSON)))
    }

    return try {
        ok(CuppaJson.parseToJsonElement(text))
    } catch (invalid: SerializationException) {
        fail(listOf(issue("", IssueCode.INVALID_JSON)))
    }
}

private val SIMPLE_ESCAPES = setOf('"', '\\', '/', 'b', 'f', 'n', 'r', 't')
private val HEX_PATTERN = Regex("^[0-9a-fA-F]{4}$")

private class Scanner(private val text: String, private val maxDepth: Int) {

    private var index = 0

    fun validate(): Boolean {
        skipWhitespace()
        if (!value(1)) return false
        skipWhitespace()
        return index == text.length
    }

    private fun peek(): Char? = if (index < text.length) text[index] else null

    private fun skipWhitespace() {
        while (index < text.length) {
            val char = text[index]
            if (char != ' ' && char != '\t' && char != '\n' && char != '\r') return
            index += 1
        }
    }

    private fun value(depth: Int): Boolean {
        val char = peek() ?: return false
        return when (char) {
            '{' -> readObject(depth)
            '[' -> readArray(depth)
            '"' -> readString() != null
            't' -> literal("true")
            'f' -> literal("false")
            'n' -> literal("null")
            else -> number()
        }
    }

    private fun literal(word: String): Boolean {
        if (!text.startsWith(word, index)) return false
        index += word.length
        return true
    }

    private fun readObject(depth: Int): Boolean {
        if (depth > maxDepth) return false
        index += 1
        skipWhitespace()
        if (peek() == '}') {
            index += 1
            return true
        }

        val keys = HashSet<String>()
        while (true) {
            skipWhitespace()
            if (peek() != '"') return false
            val key = readString() ?: return false
            // A duplicate key would let the text and the parsed value disagree.
            if (!keys.add(key)) return false

            skipWhitespace()
            if (peek() != ':') return false
            index += 1
            skipWhitespace()
            if (!value(depth + 1)) return false

            skipWhitespace()
            val next = peek()
            if (next == ',') {
                index += 1
            } else if (next == '}') {
                index += 1
                return true
            } else {
                return false
            }
        }
    }

    private fun readArray(depth: Int): Boolean {
        if (depth > maxDepth) return false
        index += 1
        skipWhitespace()
        if (peek() == ']') {
            index += 1
            return true
        }

        while (true) {
            skipWhitespace()
            if (!value(depth + 1)) return false
            skipWhitespace()
            val next = peek()
            if (next == ',') {
                index += 1
            } else if (next == ']') {
                index += 1
                return true
            } else {
                return false
            }
        }
    }

    /** Reads a JSON string, returning its decoded value. */
    private fun readString(): String? {
        if (peek() != '"') return null
        index += 1
        val decoded = StringBuilder()

        while (true) {
            val char = peek() ?: return null
            if (char == '"') {
                index += 1
                return decoded.toString()
            }
            if (char == '\\') {
                if (index + 1 >= text.length) return null
                val escape = text[index + 1]
                if (escape == 'u') {
                    val unit = readHex(index + 2) ?: return null
                    if (unit in 0xD800..0xDBFF) {
                        val low = if (text.startsWith("\\u", index + 6)) readHex(index + 8) else null
                        if (low == null || low !in 0xDC00..0xDFFF) return null
                        decoded.append(unit.toChar())
                        decoded.append(low.toChar())
                        index += 12
                        continue
                    }
                    if (unit in 0xDC00..0xDFFF) return null
                    decoded.append(unit.toChar())
                    index += 6
                    continue
                }
                if (escape !in SIMPLE_ESCAPES) return null
                decoded.append(unescapeSimple(escape))
                index += 2
                continue
            }
            if (char.code < 0x20) return null
            decoded.append(char)
            index += 1
        }
    }

    private fun readHex(start: Int): Int? {
        if (start + 4 > text.length) return null
        val hex = text.substring(start, start + 4)
        if (!HEX_PATTERN.matches(hex)) return null
        return hex.toInt(16)
    }

    private fun number(): Boolean {
        val start = index
        if (peek() == '-') index += 1

        val first = peek()
        if (first == '0') {
            index += 1
        } else if (first != null && first in '1'..'9') {
            while (isDigit(peek())) index += 1
        } else {
            return false
        }

        if (peek() == '.') {
            index += 1
            if (!isDigit(peek())) return false
            while (isDigit(peek())) index += 1
        }

        val exponent = peek()
        if (exponent == 'e' || exponent == 'E') {
            index += 1
            val sign = peek()
            if (sign == '+' || sign == '-') index += 1
            if (!isDigit(peek())) return false
            while (isDigit(peek())) index += 1
        }

        val after = peek()
        if (after != null && (after in 'a'..'z' || after in 'A'..'Z' || after == '_' || after == '$')) {
            return false
        }
        return index > start
    }

    private fun isDigit(char: Char?): Boolean = char != null && char in '0'..'9'
}

private fun unescapeSimple(escape: Char): Char = when (escape) {
    'b' -> '\b'
    'f' -> '\u000C'
    'n' -> '\n'
    'r' -> '\r'
    't' -> '\t'
    else -> escape
}
