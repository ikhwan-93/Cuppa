package com.cuppa.coffee.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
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

    @Test
    fun theLightPaletteMatchesDocOne() {
        assertColor(0xFFF3EDE2, LightCuppaColors.canvas, "canvas")
        assertColor(0xFFFAF5EB, LightCuppaColors.surface, "surface")
        assertColor(0xFFFFFBF4, LightCuppaColors.raised, "raised")
        assertColor(0xFFEAE0D1, LightCuppaColors.recessed, "recessed")
        assertColor(0xFF291C16, LightCuppaColors.ink, "ink")
        assertColor(0xFF55443A, LightCuppaColors.secondaryInk, "secondaryInk")
        assertColor(0xFF68564A, LightCuppaColors.mutedInk, "mutedInk")
        assertColor(0xFF754922, LightCuppaColors.accentInk, "accentInk")
        assertColor(0xFF805026, LightCuppaColors.accentFill, "accentFill")
        assertColor(0xFFFFFBF4, LightCuppaColors.onAccent, "onAccent")
        assertColor(0xFFEFDFCA, LightCuppaColors.selected, "selected")
        assertColor(0xFF8E796A, LightCuppaColors.controlLine, "controlLine")
        assertColor(0xFFD8CABA, LightCuppaColors.hairline, "hairline")
        assertColor(0xFF8A382F, LightCuppaColors.errorInk, "errorInk")
        assertColor(0xFF3E6248, LightCuppaColors.successInk, "successInk")
        assertColor(0xFF291C16, LightCuppaColors.shadowInk, "shadowInk")
    }

    @Test
    fun theDarkPaletteMatchesDocOne() {
        assertColor(0xFF1D1613, DarkCuppaColors.canvas, "canvas")
        assertColor(0xFF2A201B, DarkCuppaColors.surface, "surface")
        assertColor(0xFF352821, DarkCuppaColors.raised, "raised")
        assertColor(0xFF211915, DarkCuppaColors.recessed, "recessed")
        assertColor(0xFFFAEEE0, DarkCuppaColors.ink, "ink")
        assertColor(0xFFD8C2B1, DarkCuppaColors.secondaryInk, "secondaryInk")
        assertColor(0xFFBCA596, DarkCuppaColors.mutedInk, "mutedInk")
        assertColor(0xFFE3B482, DarkCuppaColors.accentInk, "accentInk")
        assertColor(0xFFE3B482, DarkCuppaColors.accentFill, "accentFill")
        assertColor(0xFF2A201B, DarkCuppaColors.onAccent, "onAccent")
        assertColor(0xFF493426, DarkCuppaColors.selected, "selected")
        assertColor(0xFF987D6D, DarkCuppaColors.controlLine, "controlLine")
        assertColor(0xFF514035, DarkCuppaColors.hairline, "hairline")
        assertColor(0xFFF3A99C, DarkCuppaColors.errorInk, "errorInk")
        assertColor(0xFFAFCCA9, DarkCuppaColors.successInk, "successInk")
        assertColor(0xFF080504, DarkCuppaColors.shadowInk, "shadowInk")
    }

    @Test
    fun theModalWashIsTheWashBaseAtTheDocOneAlpha() {
        assertEquals(0.44f, LightCuppaColors.modalWash.alpha, 0.005f)
        assertEquals(0.64f, DarkCuppaColors.modalWash.alpha, 0.005f)
        // #120D0A is the wash base in both themes.
        listOf(LightCuppaColors.modalWash, DarkCuppaColors.modalWash).forEach { wash ->
            assertEquals(0x12 / 255f, wash.red, 0.005f)
            assertEquals(0x0D / 255f, wash.green, 0.005f)
            assertEquals(0x0A / 255f, wash.blue, 0.005f)
        }
    }

    @Test
    fun theTextureOpacitiesStayUnderTheDocOneCaps() {
        assertEquals(0.035f, LightCuppaColors.linenOpacity, 0.0001f)
        assertEquals(0.022f, DarkCuppaColors.linenOpacity, 0.0001f)
        assertEquals(0.018f, LightCuppaColors.fiberOpacity, 0.0001f)
        assertEquals(0.014f, DarkCuppaColors.fiberOpacity, 0.0001f)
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
        assertEquals(16.dp, compact.margin)
        assertEquals(16.dp, compact.cardPadding)
        assertEquals(24.dp, compact.contentGap)
        assertEquals(40.dp, compact.sectionGap)
        assertEquals(16.dp, compact.gridGap)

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
        assertEquals(24.sp, compact.wordmark.fontSize)
        assertEquals(28.sp, compact.wordmark.lineHeight)
        assertEquals(36.sp, compact.display.fontSize)
        assertEquals(44.sp, compact.display.lineHeight)
        assertEquals(32.sp, compact.recipeTitle.fontSize)
        assertEquals(40.sp, compact.recipeTitle.lineHeight)
        assertEquals(24.sp, compact.section.fontSize)
        assertEquals(32.sp, compact.section.lineHeight)
        assertEquals(20.sp, compact.cardTitle.fontSize)
        assertEquals(28.sp, compact.cardTitle.lineHeight)
        assertEquals(16.sp, compact.body.fontSize)
        assertEquals(24.sp, compact.body.lineHeight)
        assertEquals(14.sp, compact.control.fontSize)
        assertEquals(20.sp, compact.control.lineHeight)
        assertEquals(12.sp, compact.meta.fontSize)
        assertEquals(16.sp, compact.meta.lineHeight)
        assertEquals(22.sp, compact.figure.fontSize)
        assertEquals(32.sp, compact.figure.lineHeight)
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
                "figure" to type.figure,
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
        // 0.015 em of a 12 sp meta line at both widths.
        assertEquals(12 * 0.015f, regular.meta.letterSpacing.value, 0.0001f)
        assertEquals(12 * 0.015f, compact.meta.letterSpacing.value, 0.0001f)
        // A zero tracking is a plain zero, not an em zero.
        assertEquals(0f, regular.cardTitle.letterSpacing.value, 0.0001f)
    }

    @Test
    fun theNumericStylesAskForTabularLiningFigures() {
        listOf(CuppaWidth.COMPACT, CuppaWidth.EXPANDED).forEach { width ->
            val type = cuppaType(width)
            assertEquals("'tnum' 1, 'lnum' 1", type.figure.fontFeatureSettings)
            assertEquals("'tnum' 1, 'lnum' 1", type.live.fontFeatureSettings)
            assertEquals("'tnum' 1, 'lnum' 1", type.numericInline.fontFeatureSettings)
        }
    }

    @Test
    fun theShapesAreRectangularAndUseTheDocOneRadii() {
        assertEquals(RoundedCornerShape(8.dp), CuppaShape.control)
        assertEquals(RoundedCornerShape(12.dp), CuppaShape.card)
        assertEquals(RoundedCornerShape(16.dp), CuppaShape.featured)
        assertEquals(RoundedCornerShape(20.dp), CuppaShape.overlay)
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
    fun theElevationsMatchTheDocOneTable() {
        assertEquals(2, LightElevations.e1.size)
        assertEquals(2, LightElevations.e2.size)
        assertEquals(2, LightElevations.e3.size)

        val e1 = LightElevations.e1
        assertEquals(0.dp, e1[0].offsetX)
        assertEquals(1.dp, e1[0].offsetY)
        assertEquals(2.dp, e1[0].blur)
        assertEquals(0.09f, e1[0].alpha, 0.0001f)
        assertEquals(4.dp, e1[1].offsetY)
        assertEquals(10.dp, e1[1].blur)
        assertEquals(0.10f, e1[1].alpha, 0.0001f)

        val e2 = LightElevations.e2
        assertEquals(2.dp, e2[0].offsetY)
        assertEquals(4.dp, e2[0].blur)
        assertEquals(0.10f, e2[0].alpha, 0.0001f)
        assertEquals(8.dp, e2[1].offsetY)
        assertEquals(20.dp, e2[1].blur)
        assertEquals(0.13f, e2[1].alpha, 0.0001f)

        val e3 = LightElevations.e3
        assertEquals(4.dp, e3[0].offsetY)
        assertEquals(8.dp, e3[0].blur)
        assertEquals(0.12f, e3[0].alpha, 0.0001f)
        assertEquals(16.dp, e3[1].offsetY)
        assertEquals(36.dp, e3[1].blur)
        assertEquals(0.18f, e3[1].alpha, 0.0001f)

        assertEquals(1, DarkElevations.e1.size)
        assertEquals(2.dp, DarkElevations.e1[0].offsetY)
        assertEquals(6.dp, DarkElevations.e1[0].blur)
        assertEquals(0.18f, DarkElevations.e1[0].alpha, 0.0001f)
        assertEquals(1, DarkElevations.e2.size)
        assertEquals(4.dp, DarkElevations.e2[0].offsetY)
        assertEquals(12.dp, DarkElevations.e2[0].blur)
        assertEquals(0.24f, DarkElevations.e2[0].alpha, 0.0001f)
        assertEquals(1, DarkElevations.e3.size)
        assertEquals(8.dp, DarkElevations.e3[0].offsetY)
        assertEquals(24.dp, DarkElevations.e3[0].blur)
        assertEquals(0.32f, DarkElevations.e3[0].alpha, 0.0001f)
    }
}
