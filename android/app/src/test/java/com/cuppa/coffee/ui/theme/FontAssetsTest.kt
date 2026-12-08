package com.cuppa.coffee.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Review Focus 1: a font that silently fails to load would erase the whole
 * character of the app with no error anywhere, so the six files and their
 * licences are pinned here.
 */
class FontAssetsTest {

    private val fontDir = File("src/main/res/font")
    private val licenseDir = File("../licenses")

    private val fonts = listOf(
        "playfair_display_medium.ttf",
        "playfair_display_semibold.ttf",
        "manrope_regular.ttf",
        "manrope_medium.ttf",
        "manrope_semibold.ttf",
        "ibm_plex_mono_medium.ttf",
    )

    private val licenses = listOf(
        "OFL-PlayfairDisplay.txt",
        "OFL-Manrope.txt",
        "OFL-IBMPlexMono.txt",
    )

    private fun signature(file: File): String {
        val head = file.inputStream().use { stream ->
            ByteArray(4).also { stream.read(it) }
        }
        return head.joinToString("") { byte -> "%02X".format(byte) }
    }

    @Test
    fun everyDocFourFontFileExistsAndIsARealFont() {
        assertTrue("expected ${fontDir.absolutePath} to exist", fontDir.isDirectory)
        fonts.forEach { name ->
            val file = fontDir.resolve(name)
            assertTrue("missing font file $name", file.isFile)
            assertTrue("$name is too small to be a font: ${file.length()} bytes", file.length() > 20_000)
            val signature = signature(file)
            assertTrue(
                "$name does not start with a TrueType or OpenType signature: $signature",
                signature == "00010000" || signature == "74727565" || signature == "4F54544F",
            )
        }
    }

    @Test
    fun noOtherFileSitsInTheFontDirectory() {
        val extra = fontDir.listFiles().orEmpty().map { it.name }.filterNot { fonts.contains(it) }
        assertEquals("res/font must hold only the six doc 04 fonts", emptyList<String>(), extra)
    }

    @Test
    fun everyFontFamilyShipsItsOpenFontLicence() {
        assertTrue("expected ${licenseDir.absolutePath} to exist", licenseDir.isDirectory)
        licenses.forEach { name ->
            val file = licenseDir.resolve(name)
            assertTrue("missing licence file $name", file.isFile)
            val text = file.readText()
            assertTrue(
                "$name must carry the SIL Open Font License",
                text.contains("SIL Open Font License", ignoreCase = true),
            )
            assertTrue("$name must name the copyright holder", text.contains("Copyright"))
        }
    }
}
