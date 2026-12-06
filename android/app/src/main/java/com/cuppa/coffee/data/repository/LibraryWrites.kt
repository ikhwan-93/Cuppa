package com.cuppa.coffee.data.repository

import com.cuppa.coffee.core.model.Issue

/**
 * What one write attempt decided, before the revision is settled.
 *
 * A refusal must happen before the first row is written, so the surrounding
 * transaction never has to roll anything back.
 */
internal sealed interface WriteOutcome {

    /** The library already holds exactly this state; the revision does not move. */
    object Unchanged : WriteOutcome

    /** Rows were written; the revision advances by one. */
    object Applied : WriteOutcome

    data class Refused(val issues: List<Issue>) : WriteOutcome
}
