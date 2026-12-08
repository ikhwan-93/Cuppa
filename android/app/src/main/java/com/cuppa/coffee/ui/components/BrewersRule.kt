package com.cuppa.coffee.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * The brewer's rule: a 1-unit brass rule with three engraved ticks (4/6/4,
 * 4 apart) at its right end. It represents a scale's graduations, never
 * progress, so it is decorative and hidden from assistive technology.
 *
 * Doc 01 places it below a recipe title **or** beside the live target heading,
 * never both on the same screen.
 */
@Composable
fun BrewersRule(modifier: Modifier = Modifier) {
    val color = CuppaTheme.colors.accentInk

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp)
            .clearAndSetSemantics {},
    ) {
        val one = 1.dp.toPx()
        val y = size.height / 2f

        drawLine(
            color = color,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = one,
        )

        // Ticks sit 0, 5 and 10 units in from the right edge, centred on the rule.
        fun tick(fromRight: Float, heightUnits: Float) {
            val x = size.width - fromRight - one / 2f
            val half = heightUnits.dp.toPx() / 2f
            drawLine(
                color = color,
                start = Offset(x, y - half),
                end = Offset(x, y + half),
                strokeWidth = one,
            )
        }

        tick(0f, 4f)
        tick(5f, 6f)
        tick(10f, 4f)
    }
}
