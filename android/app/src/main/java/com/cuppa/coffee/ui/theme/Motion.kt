package com.cuppa.coffee.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

/**
 * Doc 01's motion table. Gesture feedback 100 ms, colour/state 140 ms, modal
 * enter 200 ms / exit 140 ms, all on the same curve.
 */
object CuppaMotion {
    const val GESTURE_MS = 100
    const val STATE_MS = 140
    const val MODAL_ENTER_MS = 200
    const val MODAL_EXIT_MS = 140

    /** The curve every transition uses: cubic Bézier (0.2, 0, 0, 1). */
    val Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** The overlay entrance rises 4 units; a pressed button may scale to 0.98. */
    const val OVERLAY_RISE_DP = 4
    const val PRESS_SCALE = 0.98f
}
