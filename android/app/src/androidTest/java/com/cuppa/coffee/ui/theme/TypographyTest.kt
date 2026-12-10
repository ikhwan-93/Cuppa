package com.cuppa.coffee.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TypographyTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** Review Focus 1: every bundled font must actually resolve at runtime. */
    @Test
    fun everyBundledFontResolves() {
        val ids = listOf(
            R.font.playfair_display_medium,
            R.font.playfair_display_semibold,
            R.font.manrope_regular,
            R.font.manrope_medium,
            R.font.manrope_semibold,
        )
        ids.forEach { id ->
            assertNotNull("font resource $id did not resolve", ResourcesCompat.getFont(context, id))
        }

        val medium = ResourcesCompat.getFont(context, R.font.playfair_display_medium)
        val semibold = ResourcesCompat.getFont(context, R.font.playfair_display_semibold)
        assertNotEquals("the two Playfair weights must be different faces", medium, semibold)
    }

    /**
     * Doc 01: figures never shift a digit column as the clock runs. Measured on
     * the rendered text, not read off the style, so a font that failed to load
     * and fell back to a proportional face cannot pass.
     */
    @Test
    fun figureDigitsAllShareOneWidth() {
        var digitDelta = -1
        var narrowWideDelta = -1
        var bodyNarrowWideDelta = -1
        var measured = false

        compose.setContent {
            val measurer = rememberTextMeasurer()
            val type = cuppaType(CuppaWidth.COMPACT)
            val figure: TextStyle = type.figure
            val body: TextStyle = type.body

            digitDelta =
                measurer.measure(AnnotatedString("0123456789"), style = figure).size.width -
                    measurer.measure(AnnotatedString("1111111111"), style = figure).size.width
            narrowWideDelta =
                measurer.measure(AnnotatedString("MMMMMMMMMM"), style = figure).size.width -
                    measurer.measure(AnnotatedString("iiiiiiiiii"), style = figure).size.width
            bodyNarrowWideDelta =
                measurer.measure(AnnotatedString("MMMMMMMMMM"), style = body).size.width -
                    measurer.measure(AnnotatedString("iiiiiiiiii"), style = body).size.width
            measured = true

            Text("18.5", style = figure)
        }
        compose.waitForIdle()

        assertTrue("the measurement never ran", measured)
        assertEquals(
            "every figure digit must be the same width, difference was $digitDelta",
            0,
            digitDelta,
        )
        assertTrue(
            "the figure style is a sans face, so letters stay proportional; difference was $narrowWideDelta",
            narrowWideDelta > 0,
        )
        assertTrue(
            "the body style is expected to be proportional, difference was $bodyNarrowWideDelta",
            bodyNarrowWideDelta > 0,
        )
    }

    /** The three numeric styles must actually request tabular lining figures. */
    @Test
    fun theNumericStylesRequestTabularLiningFigures() {
        val type = cuppaType(CuppaWidth.COMPACT)
        assertEquals(NUMERIC_FEATURES, type.figure.fontFeatureSettings)
        assertEquals(NUMERIC_FEATURES, type.figureSm.fontFeatureSettings)
        assertEquals(NUMERIC_FEATURES, type.figureLine.fontFeatureSettings)
        assertEquals(NUMERIC_FEATURES, type.live.fontFeatureSettings)
        assertEquals(NUMERIC_FEATURES, type.numericInline.fontFeatureSettings)
        assertEquals(null, type.body.fontFeatureSettings)
    }
}
