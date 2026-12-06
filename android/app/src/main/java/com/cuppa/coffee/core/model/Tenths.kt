package com.cuppa.coffee.core.model

private const val QUANTUM_TOLERANCE = 1e-7

/**
 * Converts a validated decimal quantity to integer tenths. Quantities carry at
 * most one decimal digit, so the scaled value must sit within `1e-7` of an
 * integer. See `docs/00-ARCHITECTURE.md`.
 *
 * Throws [IllegalArgumentException] rather than rounding: a silently rounded
 * quantity corrupts every scaled figure downstream.
 */
fun toTenths(value: Double): Int {
    require(value.isFinite()) { "toTenths requires a finite number" }
    val scaled = value * 10
    val rounded = Math.round(scaled)
    require(Math.abs(scaled - rounded) <= QUANTUM_TOLERANCE) {
        "quantity has more than one decimal digit"
    }
    require(rounded >= Int.MIN_VALUE.toLong() && rounded <= Int.MAX_VALUE.toLong()) {
        "quantity is outside the tenths range"
    }
    return rounded.toInt()
}

/** True when [value] can be represented in tenths without loss. */
fun hasTenthsQuantum(value: Double): Boolean {
    if (!value.isFinite()) return false
    val scaled = value * 10
    return Math.abs(scaled - Math.round(scaled)) <= QUANTUM_TOLERANCE
}
