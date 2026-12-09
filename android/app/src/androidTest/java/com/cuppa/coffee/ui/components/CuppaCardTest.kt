package com.cuppa.coffee.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.NavyCuppaColors
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Doc 01 §Tactile surfaces: the app sits on a gradient canvas and every glass
 * face is translucent. The rendered pixel pass is done against the reference
 * hexes on a device; this test pins the structure the render depends on.
 */
class CuppaCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theCanvasIsAGradientAndTheCardFaceIsTranslucentGlass() {
        compose.setContent {
            CuppaTheme {
                Box(Modifier.size(240.dp)) {
                    CanvasBackdrop(Modifier.fillMaxSize().testTag("canvas"))
                    CuppaCard(Modifier.testTag("card")) { Text("Brew") }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("canvas").assertExists()
        compose.onNodeWithTag("card").assertExists()

        assertNotEquals(
            "the canvas must be a gradient, not one flat colour",
            NavyCuppaColors.canvasTop,
            NavyCuppaColors.canvas,
        )
        assertTrue(
            "an E1 glass face must be translucent",
            NavyCuppaColors.surface.alpha < 1f,
        )
        assertTrue(
            "an E2 glass face must be translucent",
            NavyCuppaColors.raised.alpha < 1f,
        )
    }
}
