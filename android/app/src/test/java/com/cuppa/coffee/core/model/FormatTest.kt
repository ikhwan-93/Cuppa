package com.cuppa.coffee.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun tenthsRenderWithAtMostOneDecimal() {
        assertEquals("18", formatTenths(180))
        assertEquals("18.5", formatTenths(185))
        assertEquals("0", formatTenths(0))
        assertEquals("-18.5", formatTenths(-185))
    }

    @Test
    fun tenthsNeverGroupThousands() {
        assertEquals("1234.5", formatTenths(12345))
    }

    @Test
    fun ratiosUseAnAsciiColon() {
        assertEquals("1:16.7", formatRatio(167))
        assertEquals("1:15", formatRatio(150))
    }

    @Test
    fun clockFloorsToSecondsAndPadsBothFields() {
        assertEquals("00:00", formatClock(0))
        assertEquals("03:30", formatClock(210_000))
        assertEquals("00:00", formatClock(-5))
        assertEquals("00:59", formatClock(59_999))
    }

    @Test
    fun percentIsTheIntegerWithASign() {
        assertEquals("40%", formatPercent(40))
    }

    @Test
    fun tenthsDoNotOverflowAtTheIntEdge() {
        // Int.MIN_VALUE has no positive Int counterpart; the formatter must still
        // produce a string rather than throw.
        assertEquals("-214748364.8", formatTenths(Int.MIN_VALUE))
    }
}
