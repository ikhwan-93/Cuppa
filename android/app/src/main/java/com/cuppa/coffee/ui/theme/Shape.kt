package com.cuppa.coffee.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Doc 01's radius tokens. Rectangular faces are the default; pills are reserved
 * for filter chips and the primary nav bar, which are pills by product request.
 */
object CuppaShape {
    val control = RoundedCornerShape(10.dp)
    val card = RoundedCornerShape(16.dp)
    val featured = RoundedCornerShape(24.dp)
    val overlay = RoundedCornerShape(28.dp)

    /** Filter chips and the floating nav bar. */
    val chip = RoundedCornerShape(percent = 50)
    val navBar = RoundedCornerShape(percent = 50)

    /**
     * For a concentric outline inside another shape: `max(4, outerRadius - inset)`.
     * Doc 01's examples: 28 → 20 with an 8 inset, 16 → 8 with an 8 inset.
     */
    fun concentric(outerRadius: Dp, inset: Dp): Dp = maxOf(4.dp, outerRadius - inset)
}
