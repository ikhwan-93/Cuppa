package com.cuppa.coffee.core.model

import kotlin.math.abs
import kotlin.math.max

/**
 * Display formatting. At most one decimal, strips `.0`, never groups
 * thousands, ASCII `:` in ratios. See `docs/00-ARCHITECTURE.md`.
 *
 * The absolute value is taken in `Long` so `Int.MIN_VALUE`, which has no
 * positive `Int` counterpart, formats instead of overflowing.
 */
fun formatTenths(tenths: Int): String {
    val sign = if (tenths < 0) "-" else ""
    val absolute = abs(tenths.toLong())
    val whole = absolute / 10
    val fraction = absolute % 10
    return if (fraction == 0L) "$sign$whole" else "$sign$whole.$fraction"
}

fun formatRatio(ratioTenths: Int): String = "1:${formatTenths(ratioTenths)}"

fun formatClock(milliseconds: Long): String {
    val totalSeconds = max(0L, milliseconds / 1000)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}

fun formatPercent(percent: Int): String = "$percent%"
