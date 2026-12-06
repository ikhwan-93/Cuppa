package com.cuppa.coffee.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Doc 01's space scale. `2` is a permitted hairline adjustment only. */
object CuppaSpace {
    val none = 0.dp
    val hairline = 2.dp
    val s4 = 4.dp
    val s8 = 8.dp
    val s12 = 12.dp
    val s16 = 16.dp
    val s20 = 20.dp
    val s24 = 24.dp
    val s28 = 28.dp
    val s32 = 32.dp
    val s40 = 40.dp
    val s48 = 48.dp
    val s56 = 56.dp
    val s64 = 64.dp
    val s80 = 80.dp
    val s96 = 96.dp
}

/** The minimum control height and tap area, and the gap between distinct targets. */
object CuppaTarget {
    val min = 48.dp
    val gap = 4.dp
    val listRow = 56.dp
    val icon = 18.dp
    val iconBox = 24.dp
    val iconStroke = 1.5.dp
    val iconToLabel = 8.dp
}

@Immutable
data class CuppaSpacing(
    val margin: Dp,
    val cardPadding: Dp,
    val contentGap: Dp,
    val sectionGap: Dp,
    val gridGap: Dp,
)

fun cuppaSpacing(width: CuppaWidth): CuppaSpacing = when (width) {
    CuppaWidth.COMPACT -> CuppaSpacing(
        margin = 16.dp,
        cardPadding = 16.dp,
        contentGap = 24.dp,
        sectionGap = 40.dp,
        gridGap = 16.dp,
    )
    CuppaWidth.MEDIUM -> CuppaSpacing(
        margin = 24.dp,
        cardPadding = 20.dp,
        contentGap = 24.dp,
        sectionGap = 64.dp,
        gridGap = 24.dp,
    )
    CuppaWidth.EXPANDED -> CuppaSpacing(
        margin = 32.dp,
        cardPadding = 24.dp,
        contentGap = 24.dp,
        sectionGap = 64.dp,
        gridGap = 24.dp,
    )
}

val LocalCuppaSpacing = staticCompositionLocalOf { cuppaSpacing(CuppaWidth.COMPACT) }

/** The widest the app ever gets, and the widest a reading column gets. */
object CuppaMeasure {
    const val MAX_APP_WIDTH = 1280
    const val MAX_READING_COLUMN = 720
}
