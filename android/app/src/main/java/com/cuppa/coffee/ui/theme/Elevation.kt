package com.cuppa.coffee.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One directional shadow layer of doc 01's elevation table. Shadows always fall
 * downward, so `offsetX` is zero throughout; there is no tonal overlay.
 */
@Immutable
data class CuppaShadow(
    val offsetX: Dp,
    val offsetY: Dp,
    val blur: Dp,
    val alpha: Float,
)

@Immutable
data class CuppaElevation(
    val e1: List<CuppaShadow>,
    val e2: List<CuppaShadow>,
    val e3: List<CuppaShadow>,
)

/** Doc 01's single elevation table, over the navy canvas. */
val NavyElevations = CuppaElevation(
    e1 = listOf(CuppaShadow(0.dp, 2.dp, 6.dp, 0.22f)),
    e2 = listOf(CuppaShadow(0.dp, 4.dp, 12.dp, 0.28f)),
    e3 = listOf(CuppaShadow(0.dp, 8.dp, 24.dp, 0.36f)),
)

/** The glass face's 1-unit top specular, `#FFFFFF` at doc 01's alpha. */
object CuppaHighlight {
    const val ALPHA = 0.22f
}

/** Which elevation a surface uses. E0 is the canvas, with no border. */
enum class CuppaElevationLevel { E0, E1, E2, E3 }

val LocalCuppaElevations = staticCompositionLocalOf { NavyElevations }
