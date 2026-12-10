package com.cuppa.coffee.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Doc 01 is the design authority, so every token is pinned here. A drift names
 * the token instead of showing up as a subtly wrong screen.
 */
class ThemeTokensTest {

    private fun assertColor(expected: Long, actual: Color, name: String) {
        assertEquals(name, Color(expected), actual)
    }

    private fun assertChannels(
        actual: Color,
        red: Int,
        green: Int,
        blue: Int,
        alpha: Float,
        name: String,
    ) {
        assertEquals("$name.red", red / 255f, actual.red, 0.004f)
        assertEquals("$name.green", green / 255f, actual.green, 0.004f)
        assertEquals("$name.blue", blue / 255f, actual.blue, 0.004f)
        assertEquals("$name.alpha", alpha, actual.alpha, 0.004f)
    }

    @Test
    fun theNavyPaletteMatchesDocOne() {
        assertColor(0xFF0B1538, NavyCuppaColors.canvas, "canvas")
        assertColor(0xFF123167, NavyCuppaColors.canvasTop, "canvasTop")
        assertColor(0xFFFFFFFF, NavyCuppaColors.ink, "ink")
        assertColor(0xFFDFECFC, NavyCuppaColors.secondaryInk, "secondaryInk")
        assertColor(0xFFB6C4DE, NavyCuppaColors.mutedInk, "mutedInk")
        assertColor(0xFF5CBAFF, NavyCuppaColors.accentInk, "accentInk")
        assertColor(0xFF5CBAFF, NavyCuppaColors.accentFill, "accentFill")
        assertColor(0xFF06122E, NavyCuppaColors.onAccent, "onAccent")
        assertColor(0xFFFF8A80, NavyCuppaColors.errorInk, "errorInk")
        assertColor(0xFF8FD6A0, NavyCuppaColors.successInk, "successInk")
        assertColor(0xFF000000, NavyCuppaColors.shadowInk, "shadowInk")
    }

    @Test
    fun theGlassTokensCarryDocOneChannelsAndAlpha() {
        assertChannels(NavyCuppaColors.ambientPoolA, 36, 150, 225, 0.85f, "ambientPoolA")
        assertChannels(NavyCuppaColors.ambientPoolB, 36, 150, 225, 0.28f, "ambientPoolB")
        assertChannels(NavyCuppaColors.ambientPeak, 48, 188, 245, 0.45f, "ambientPeak")
        assertChannels(NavyCuppaColors.surface, 90, 140, 255, 0.20f, "surface")
        assertChannels(NavyCuppaColors.raised, 125, 145, 250, 0.13f, "raised")
        assertChannels(NavyCuppaColors.navPill, 31, 46, 89, 0.92f, "navPill")
        assertChannels(NavyCuppaColors.overlay, 16, 26, 60, 0.72f, "overlay")
        assertChannels(NavyCuppaColors.recessed, 255, 255, 255, 0.08f, "recessed")
        assertChannels(NavyCuppaColors.glassLine, 150, 200, 255, 0.40f, "glassLine")
        assertChannels(NavyCuppaColors.glassSpecTop, 255, 255, 255, 0.22f, "glassSpecTop")
        assertChannels(NavyCuppaColors.selected, 90, 140, 255, 0.38f, "selected")
        assertChannels(NavyCuppaColors.controlLine, 150, 200, 255, 0.55f, "controlLine")
        assertChannels(NavyCuppaColors.hairline, 150, 200, 255, 0.18f, "hairline")
        assertChannels(NavyCuppaColors.modalWash, 3, 6, 18, 0.64f, "modalWash")
    }

    @Test
    fun thePaperTextureIsOff() {
        assertEquals(0f, NavyCuppaColors.linenOpacity, 0.0001f)
        assertEquals(0f, NavyCuppaColors.fiberOpacity, 0.0001f)
    }

    @Test
    fun theAppHasOneDarkScheme() {
        assertTrue("the app has one appearance and never follows the system", CUPPA_IS_DARK)
    }

    @Test
    fun theWidthCutoffsAreSixHundredAndNineSixty() {
        assertEquals(CuppaWidth.COMPACT, cuppaWidthFor(599))
        assertEquals(CuppaWidth.MEDIUM, cuppaWidthFor(600))
        assertEquals(CuppaWidth.MEDIUM, cuppaWidthFor(959))
        assertEquals(CuppaWidth.EXPANDED, cuppaWidthFor(960))
    }

    @Test
    fun theSpacingFollowsTheDocOneBreakpoints() {
        val compact = cuppaSpacing(CuppaWidth.COMPACT)
        assertEquals(18.dp, compact.margin)
        assertEquals(16.dp, compact.cardPadding)
        assertEquals(24.dp, compact.contentGap)
        assertEquals(40.dp, compact.sectionGap)
        assertEquals(12.dp, compact.gridGap)

        val medium = cuppaSpacing(CuppaWidth.MEDIUM)
        assertEquals(24.dp, medium.margin)
        assertEquals(20.dp, medium.cardPadding)
        assertEquals(24.dp, medium.contentGap)
        assertEquals(64.dp, medium.sectionGap)
        assertEquals(24.dp, medium.gridGap)

        val expanded = cuppaSpacing(CuppaWidth.EXPANDED)
        assertEquals(32.dp, expanded.margin)
        assertEquals(24.dp, expanded.cardPadding)
        assertEquals(24.dp, expanded.contentGap)
        assertEquals(64.dp, expanded.sectionGap)
        assertEquals(24.dp, expanded.gridGap)
    }

    @Test
    fun theTypeScaleFollowsTheDocOneTable() {
        val compact = cuppaType(CuppaWidth.COMPACT)
        assertEquals(28.sp, compact.wordmark.fontSize)
        assertEquals(32.sp, compact.wordmark.lineHeight)
        assertEquals(36.sp, compact.display.fontSize)
        assertEquals(44.sp, compact.display.lineHeight)
        assertEquals(24.sp, compact.recipeTitle.fontSize)
        assertEquals(30.sp, compact.recipeTitle.lineHeight)
        assertEquals(20.sp, compact.section.fontSize)
        assertEquals(26.sp, compact.section.lineHeight)
        assertEquals(16.sp, compact.cardTitle.fontSize)
        assertEquals(22.sp, compact.cardTitle.lineHeight)
        assertEquals(16.sp, compact.body.fontSize)
        assertEquals(24.sp, compact.body.lineHeight)
        assertEquals(13.sp, compact.control.fontSize)
        assertEquals(18.sp, compact.control.lineHeight)
        assertEquals(11.sp, compact.meta.fontSize)
        assertEquals(15.sp, compact.meta.lineHeight)
        assertEquals(9.sp, compact.label.fontSize)
        assertEquals(12.sp, compact.label.lineHeight)
        assertEquals(22.sp, compact.figure.fontSize)
        assertEquals(30.sp, compact.figure.lineHeight)
        assertEquals(16.sp, compact.figureSm.fontSize)
        assertEquals(22.sp, compact.figureSm.lineHeight)
        assertEquals(13.sp, compact.figureLine.fontSize)
        assertEquals(18.sp, compact.figureLine.lineHeight)
        assertEquals(48.sp, compact.live.fontSize)
        assertEquals(56.sp, compact.live.lineHeight)

        val regular = cuppaType(CuppaWidth.EXPANDED)
        assertEquals(28.sp, regular.wordmark.fontSize)
        assertEquals(32.sp, regular.wordmark.lineHeight)
        assertEquals(56.sp, regular.display.fontSize)
        assertEquals(64.sp, regular.display.lineHeight)
        assertEquals(44.sp, regular.recipeTitle.fontSize)
        assertEquals(52.sp, regular.recipeTitle.lineHeight)
        assertEquals(28.sp, regular.section.fontSize)
        assertEquals(36.sp, regular.section.lineHeight)
        assertEquals(24.sp, regular.cardTitle.fontSize)
        assertEquals(32.sp, regular.cardTitle.lineHeight)
        assertEquals(24.sp, regular.figure.fontSize)
        assertEquals(32.sp, regular.figure.lineHeight)
        assertEquals(64.sp, regular.live.fontSize)
        assertEquals(72.sp, regular.live.lineHeight)
    }

    /**
     * Doc 01's second amendment: the reference is a two-family design. The five
     * display roles are Playfair Display; body, labels, figures and navigation
     * are Manrope. Figures are sans, so no style may resolve to the old mono.
     */
    @Test
    fun theDisplayRolesUsePlayfairAndTheRestManrope() {
        listOf(CuppaWidth.COMPACT, CuppaWidth.EXPANDED).forEach { width ->
            val type = cuppaType(width)
            listOf("wordmark" to type.wordmark, "display" to type.display,
                   "recipeTitle" to type.recipeTitle, "section" to type.section,
                   "cardTitle" to type.cardTitle).forEach { (name, style) ->
                assertEquals("$name at $width must be Playfair Display", CuppaFonts.Playfair, style.fontFamily)
            }
            listOf("body" to type.body, "control" to type.control, "meta" to type.meta,
                   "label" to type.label, "figure" to type.figure, "figureSm" to type.figureSm,
                   "figureLine" to type.figureLine, "live" to type.live,
                   "numericInline" to type.numericInline).forEach { (name, style) ->
                assertEquals("$name at $width must be Manrope", CuppaFonts.Manrope, style.fontFamily)
            }
        }
    }

    @Test
    fun everyStyleCarriesLetterSpacingInSpSoMaterialCanInterpolateIt() {
        listOf(CuppaWidth.COMPACT, CuppaWidth.MEDIUM, CuppaWidth.EXPANDED).forEach { width ->
            val type = cuppaType(width)
            listOf(
                "wordmark" to type.wordmark,
                "display" to type.display,
                "recipeTitle" to type.recipeTitle,
                "section" to type.section,
                "cardTitle" to type.cardTitle,
                "body" to type.body,
                "control" to type.control,
                "meta" to type.meta,
                "label" to type.label,
                "figure" to type.figure,
                "figureSm" to type.figureSm,
                "figureLine" to type.figureLine,
                "live" to type.live,
                "numericInline" to type.numericInline,
            ).forEach { (name, style) ->
                // `numericInline` inherits its size and line height from the
                // surrounding text, but its spacing is pinned so a Material
                // label lerp never meets an unspecified unit either.
                val spacing = style.letterSpacing
                assertTrue(
                    "$name at $width must carry letter spacing in sp, was $spacing",
                    spacing.isSp && spacing.value.isFinite(),
                )
            }
        }
    }

    @Test
    fun theTrackingKeepsTheDocOneEmValuesExpressedInSp() {
        val regular = cuppaType(CuppaWidth.EXPANDED)
        val compact = cuppaType(CuppaWidth.COMPACT)

        // -0.015 em of a 28 sp wordmark, -0.025 em of a 56 sp display.
        assertEquals(28 * -0.015f, regular.wordmark.letterSpacing.value, 0.0001f)
        assertEquals(56 * -0.025f, regular.display.letterSpacing.value, 0.0001f)
        // 0.015 em of a 12 sp meta line at the regular width, 11 sp at compact.
        assertEquals(12 * 0.015f, regular.meta.letterSpacing.value, 0.0001f)
        assertEquals(11 * 0.015f, compact.meta.letterSpacing.value, 0.0001f)
        // A zero tracking is a plain zero, not an em zero.
        assertEquals(0f, regular.cardTitle.letterSpacing.value, 0.0001f)
    }

    @Test
    fun theNumericStylesAskForTabularLiningFigures() {
        listOf(CuppaWidth.COMPACT, CuppaWidth.EXPANDED).forEach { width ->
            val type = cuppaType(width)
            assertEquals("'tnum' 1, 'lnum' 1", type.figure.fontFeatureSettings)
            assertEquals("'tnum' 1, 'lnum' 1", type.figureSm.fontFeatureSettings)
            assertEquals("'tnum' 1, 'lnum' 1", type.figureLine.fontFeatureSettings)
            assertEquals("'tnum' 1, 'lnum' 1", type.live.fontFeatureSettings)
            assertEquals("'tnum' 1, 'lnum' 1", type.numericInline.fontFeatureSettings)
        }
    }

    @Test
    fun theShapesUseTheDocOneRadiiAndTheRequestedPills() {
        assertEquals(RoundedCornerShape(10.dp), CuppaShape.control)
        assertEquals(RoundedCornerShape(16.dp), CuppaShape.card)
        assertEquals(RoundedCornerShape(24.dp), CuppaShape.featured)
        assertEquals(RoundedCornerShape(28.dp), CuppaShape.overlay)
        assertEquals(RoundedCornerShape(percent = 50), CuppaShape.chip)
        assertEquals(RoundedCornerShape(percent = 50), CuppaShape.navBar)
    }

    @Test
    fun theMotionDurationsAndCurveMatchDocOne() {
        assertEquals(100, CuppaMotion.GESTURE_MS)
        assertEquals(140, CuppaMotion.STATE_MS)
        assertEquals(200, CuppaMotion.MODAL_ENTER_MS)
        assertEquals(140, CuppaMotion.MODAL_EXIT_MS)
        assertTrue(
            "the curve must be the doc 01 cubic bezier",
            CuppaMotion.Easing is androidx.compose.animation.core.CubicBezierEasing,
        )
        assertEquals(0f, CuppaMotion.Easing.transform(0f), 0.0001f)
        assertEquals(1f, CuppaMotion.Easing.transform(1f), 0.0001f)
    }

    @Test
    fun theSingleElevationTableMatchesDocOne() {
        assertEquals(1, NavyElevations.e1.size)
        assertEquals(2.dp, NavyElevations.e1[0].offsetY)
        assertEquals(6.dp, NavyElevations.e1[0].blur)
        assertEquals(0.22f, NavyElevations.e1[0].alpha, 0.0001f)

        assertEquals(1, NavyElevations.e2.size)
        assertEquals(4.dp, NavyElevations.e2[0].offsetY)
        assertEquals(12.dp, NavyElevations.e2[0].blur)
        assertEquals(0.28f, NavyElevations.e2[0].alpha, 0.0001f)

        assertEquals(1, NavyElevations.e3.size)
        assertEquals(8.dp, NavyElevations.e3[0].offsetY)
        assertEquals(24.dp, NavyElevations.e3[0].blur)
        assertEquals(0.36f, NavyElevations.e3[0].alpha, 0.0001f)
    }
}
