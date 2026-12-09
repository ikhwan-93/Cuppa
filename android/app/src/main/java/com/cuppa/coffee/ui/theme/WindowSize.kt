package com.cuppa.coffee.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The available width decides the layout, never the device name. Doc 01:
 * compact below 600, medium 600–959, expanded 960 and above.
 */
enum class CuppaWidth { COMPACT, MEDIUM, EXPANDED }

fun cuppaWidthFor(maxWidthDp: Int): CuppaWidth = when {
    maxWidthDp < 600 -> CuppaWidth.COMPACT
    maxWidthDp < 960 -> CuppaWidth.MEDIUM
    else -> CuppaWidth.EXPANDED
}

/**
 * The shell provides the real value from `BoxWithConstraints`; this default
 * only keeps a composable previewable outside the shell.
 */
val LocalCuppaWidth = staticCompositionLocalOf { CuppaWidth.COMPACT }

/**
 * Always true: the app has one navy appearance. Kept as a composition local so
 * components that branch on it need no change while the single scheme lands.
 */
val LocalCuppaIsDark = staticCompositionLocalOf { CUPPA_IS_DARK }
