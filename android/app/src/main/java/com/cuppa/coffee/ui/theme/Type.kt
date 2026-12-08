package com.cuppa.coffee.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.cuppa.coffee.R

/**
 * The three bundled families, built from the static instances doc 01 asks for.
 * If a face ever fails to load, Compose falls back and the ledger's character
 * disappears — `TypographyTest` pins that every one of these resolves.
 */
object CuppaFonts {

    val Playfair = FontFamily(
        Font(R.font.playfair_display_medium, FontWeight.Medium),
        Font(R.font.playfair_display_semibold, FontWeight.SemiBold),
    )

    val Manrope = FontFamily(
        Font(R.font.manrope_regular, FontWeight.Normal),
        Font(R.font.manrope_medium, FontWeight.Medium),
        Font(R.font.manrope_semibold, FontWeight.SemiBold),
    )

    val Plex = FontFamily(
        Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
    )
}

/** Tabular lining figures: a digit column must never shift as the clock runs. */
const val NUMERIC_FEATURES = "'tnum' 1, 'lnum' 1"

@Immutable
data class CuppaType(
    val wordmark: TextStyle,
    val display: TextStyle,
    val recipeTitle: TextStyle,
    val section: TextStyle,
    val cardTitle: TextStyle,
    val body: TextStyle,
    val control: TextStyle,
    val meta: TextStyle,
    val figure: TextStyle,
    val live: TextStyle,
    val numericInline: TextStyle,
)

/**
 * Doc 01's type table. Compact sizes apply below 960 dp of available width,
 * regular sizes at 960 and above.
 */
fun cuppaType(width: CuppaWidth): CuppaType {
    val regular = width == CuppaWidth.EXPANDED

    // Letter spacing is stored in `sp`, not `em`. Material's decorative box
    // interpolates a label's style against a `TextStyle` built from the theme's
    // typography, and Compose refuses to interpolate an `em` letter spacing —
    // `IllegalArgumentException: Cannot perform operation for Em and Sp`. Doc
    // 01's tracking values are all expressed against a single-line style, so a
    // conversion at build time keeps the same geometry and there is no
    // constraint violation left to interpolate.
    fun playfair(size: Int, line: Int, tracking: Float, weight: FontWeight = FontWeight.Medium) =
        TextStyle(
            fontFamily = CuppaFonts.Playfair,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = (size * tracking).sp,
        )

    fun manrope(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) =
        TextStyle(
            fontFamily = CuppaFonts.Manrope,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = (size * tracking).sp,
        )

    fun plex(size: Int, line: Int) =
        TextStyle(
            fontFamily = CuppaFonts.Plex,
            fontWeight = FontWeight.Medium,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = 0.sp,
            fontFeatureSettings = NUMERIC_FEATURES,
        )

    return CuppaType(
        wordmark = playfair(
            size = if (regular) 28 else 24,
            line = if (regular) 32 else 28,
            tracking = -0.015f,
            weight = FontWeight.SemiBold,
        ),
        display = playfair(if (regular) 56 else 36, if (regular) 64 else 44, -0.025f),
        recipeTitle = playfair(if (regular) 44 else 32, if (regular) 52 else 40, -0.020f),
        section = playfair(if (regular) 28 else 24, if (regular) 36 else 32, -0.010f),
        cardTitle = playfair(if (regular) 24 else 20, if (regular) 32 else 28, 0f),
        body = manrope(16, 24, FontWeight.Normal),
        control = manrope(14, 20, FontWeight.SemiBold),
        meta = manrope(12, 16, FontWeight.Medium, 0.015f),
        figure = plex(if (regular) 24 else 22, 32),
        live = plex(if (regular) 64 else 48, if (regular) 72 else 56),
        // Inherits the surrounding size and line height, so a number inside a
        // sentence keeps the paragraph's rhythm and only changes family.
        numericInline = TextStyle(
            fontFamily = CuppaFonts.Plex,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            fontFeatureSettings = NUMERIC_FEATURES,
        ),
    )
}

val LocalCuppaType = staticCompositionLocalOf { cuppaType(CuppaWidth.COMPACT) }
