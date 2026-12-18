package com.cuppa.coffee.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Branch-review finding 6: brew, settings and editor chrome interpolated
 * English straight into `Text`, so a translated build would still show English
 * controls. This guard fails on any literal in a display position, and on any
 * prose literal sharing a line with a display call, so the failure names the
 * file and line to fix.
 *
 * A literal passed to a non-display helper is not caught: `act("Start")` is a
 * controller action name, not copy, and the SVG path data in `CuppaIcon` is
 * artwork. Only the display call sites above are checked.
 */
class HardcodedCopyTest {

    private val uiDir = File("src/main/java/com/cuppa/coffee/ui")

    private fun sources(): List<File> =
        uiDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /** The call names whose first argument is shown to the reader. */
    private val displayCalls = listOf("Text", "CuppaButton", "Heading", "PreferenceSwitch", "Confirmation")

    /** A literal sitting directly in the display position: `Text("...")`. */
    private val displayLiteral = Regex("\\b(${displayCalls.joinToString("|")})\\s*\\(\\s*\"")

    private val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")

    /** Cut a `//` comment that is not inside a string literal. */
    private fun withoutComment(line: String): String {
        var inString = false
        var escaped = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                escaped -> escaped = false
                inString && char == '\\' -> escaped = true
                char == '"' -> inString = !inString
                !inString && char == '/' && index + 1 < line.length && line[index + 1] == '/' ->
                    return line.substring(0, index)
            }
            index++
        }
        return line
    }

    /** Comment continuation lines carry prose but never code. */
    private fun isComment(raw: String): Boolean {
        val trimmed = raw.trimStart()
        return trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")
    }

    /**
     * True when the literal still holds prose once its template expressions are
     * removed, so a clock or an interpolated value is not mistaken for copy.
     */
    private fun prose(text: String): Boolean {
        val static = text
            .replace(Regex("\\$\\{[^}]*}"), "")
            .replace(Regex("\\$[A-Za-z][A-Za-z0-9_]*"), "")
        return static.any { it in 'a'..'z' || it in 'A'..'Z' } && static.any { it == ' ' }
    }

    private fun offenders(rule: (String) -> Boolean): List<String> =
        sources().flatMap { file ->
            file.readLines().mapIndexedNotNull { index, raw ->
                if (isComment(raw)) return@mapIndexedNotNull null
                val line = withoutComment(raw)
                if (rule(line)) "${file.name}:${index + 1}: ${line.trim()}" else null
            }
        }

    @Test
    fun noLiteralSitsInADisplayPosition() {
        assertEquals(
            "copy must come from stringResource, not a literal argument",
            emptyList<String>(),
            offenders { displayLiteral.containsMatchIn(it) },
        )
    }

    @Test
    fun noProseLiteralSharesALineWithADisplayCall() {
        val failure = offenders { line ->
            displayCalls.any { line.contains("$it(") } &&
                literal.findAll(line).any { prose(it.groupValues[1]) }
        }
        assertEquals("literal prose belongs in strings.xml", emptyList<String>(), failure)
    }
}
