package com.cuppa.coffee.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Doc 01's rectangular radii. No pills: a round target is only allowed when an
 * icon button genuinely needs one.
 */
object CuppaShape {
    val control = RoundedCornerShape(8.dp)
    val card = RoundedCornerShape(12.dp)
    val featured = RoundedCornerShape(16.dp)
    val overlay = RoundedCornerShape(20.dp)

    /**
     * For a concentric outline inside another shape: `max(4, outerRadius - inset)`.
     * Doc 01's examples: 20 → 12 with an 8 inset, 16 → 8 with an 8 inset.
     */
    fun concentric(outerRadius: Dp, inset: Dp): Dp = maxOf(4.dp, outerRadius - inset)
}
