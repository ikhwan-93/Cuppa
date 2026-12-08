package com.cuppa.coffee.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TenthsTest {

    @Test
    fun wholeAndSingleDecimalQuantitiesConvert() {
        assertEquals(180, toTenths(18.0))
        assertEquals(1, toTenths(0.1))
        assertEquals(1999, toTenths(199.9))
    }

    /** Review Focus 1: two decimal digits must be refused, never rounded. */
    @Test
    fun twoDecimalDigitsAreRefused() {
        assertFalse(hasTenthsQuantum(18.55))
        try {
            toTenths(18.55)
            fail("18.55 has more than one decimal digit and must be refused")
        } catch (expected: IllegalArgumentException) {
            // refusing is the contract; rounding would corrupt every scaled figure
        }
    }

    @Test
    fun nonFiniteValuesAreRefused() {
        listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { value ->
            assertFalse("hasTenthsQuantum($value) must be false", hasTenthsQuantum(value))
            try {
                toTenths(value)
                fail("toTenths($value) must be refused")
            } catch (expected: IllegalArgumentException) {
                // non-finite input has no tenths representation
            }
        }
    }

    @Test
    fun singleDecimalValueHasTheQuantum() {
        assertTrue(hasTenthsQuantum(18.5))
        assertTrue(hasTenthsQuantum(18.0))
    }
}
