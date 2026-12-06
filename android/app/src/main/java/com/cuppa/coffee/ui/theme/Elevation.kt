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

val LightElevations = CuppaElevation(
    e1 = listOf(
        CuppaShadow(0.dp, 1.dp, 2.dp, 0.09f),
        CuppaShadow(0.dp, 4.dp, 10.dp, 0.10f),
    ),
    e2 = listOf(
        CuppaShadow(0.dp, 2.dp, 4.dp, 0.10f),
        CuppaShadow(0.dp, 8.dp, 20.dp, 0.13f),
    ),
    e3 = listOf(
        CuppaShadow(0.dp, 4.dp, 8.dp, 0.12f),
        CuppaShadow(0.dp, 16.dp, 36.dp, 0.18f),
    ),
)

val DarkElevations = CuppaElevation(
    e1 = listOf(CuppaShadow(0.dp, 2.dp, 6.dp, 0.18f)),
    e2 = listOf(CuppaShadow(0.dp, 4.dp, 12.dp, 0.24f)),
    e3 = listOf(CuppaShadow(0.dp, 8.dp, 24.dp, 0.32f)),
)

/** The paper face's 1-unit top highlight, `#FFFFFF` at doc 01's alpha. */
object CuppaHighlight {
    const val LIGHT_ALPHA = 0.46f
    const val DARK_ALPHA = 0.07f
}

/** Which elevation a surface uses. E0 is the canvas, with no border. */
enum class CuppaElevationLevel { E0, E1, E2, E3 }

val LocalCuppaElevations = staticCompositionLocalOf { LightElevations }
