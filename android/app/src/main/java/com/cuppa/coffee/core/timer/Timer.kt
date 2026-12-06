package com.cuppa.coffee.core.timer

import com.cuppa.coffee.core.model.EspressoRecipe
import com.cuppa.coffee.core.model.PourOverRecipe
import com.cuppa.coffee.core.model.Recipe
import kotlin.math.max
import kotlin.math.min

enum class TimerStatus { IDLE, RUNNING, PAUSED, FINISHED }

data class TimerState(
    val status: TimerStatus,
    val sessionId: String?,
    /** Elapsed materialized before the current running segment. */
    val accumulatedMs: Long,
    /** Monotonic anchor captured at the last start/resume. */
    val startMonoMs: Long?,
    /** Materialized elapsed, used for display when not running. */
    val elapsedMs: Long,
    /** Index of the current stage; idle previews the first stage. */
    val stageIndex: Int,
    /** Highest boundary index already handled; cues are evaluated once. */
    val lastCueIndex: Int,
)

data class TimerContext(
    val durationMs: Long,
    /** Stage start times in milliseconds, ascending. */
    val boundariesMs: List<Long>,
    /** Boundary index that represents completion. */
    val finishIndex: Int,
)

enum class CueKind { STAGE, FINISH }

data class CueEvent(val kind: CueKind, val boundaryIndex: Int)

sealed interface TimerAction {
    data class Start(val sessionId: String, val nowMonoMs: Long) : TimerAction
    data class Pause(val nowMonoMs: Long) : TimerAction
    data class Resume(val nowMonoMs: Long) : TimerAction
    data class Tick(val nowMonoMs: Long) : TimerAction
    data class FinishEarly(val nowMonoMs: Long) : TimerAction
    data object Reset : TimerAction
}

data class ReduceResult(val state: TimerState, val cues: List<CueEvent>)

fun initialTimerState(): TimerState = TimerState(
    status = TimerStatus.IDLE,
    sessionId = null,
    accumulatedMs = 0L,
    startMonoMs = null,
    elapsedMs = 0L,
    stageIndex = 0,
    lastCueIndex = 0,
)

/** Elapsed seconds are the floor of elapsed milliseconds. */
fun displayedSeconds(elapsedMs: Long): Long = max(0L, elapsedMs / 1000)

fun timerBoundaries(recipe: Recipe): TimerContext = when (recipe) {
    is PourOverRecipe -> TimerContext(
        durationMs = recipe.durationSeconds * 1000L,
        boundariesMs = recipe.stages.map { it.atSeconds * 1000L },
        finishIndex = recipe.stages.size,
    )

    is EspressoRecipe -> TimerContext(
        durationMs = recipe.shotTargetSeconds * 1000L,
        boundariesMs = listOf(0L),
        finishIndex = 1,
    )
}

private fun materialize(state: TimerState, nowMonoMs: Long, context: TimerContext): TimerState {
    if (state.status != TimerStatus.RUNNING || state.startMonoMs == null) return state
    // A monotonic reading earlier than the anchor must never subtract time.
    val delta = max(0L, nowMonoMs - state.startMonoMs)
    return state.copy(elapsedMs = min(context.durationMs, state.accumulatedMs + delta))
}

/** A boundary is crossed at exactly its millisecond, not one millisecond before. */
internal fun currentBoundaryIndex(elapsedMs: Long, context: TimerContext): Int {
    if (elapsedMs >= context.durationMs) return context.finishIndex
    var index = 0
    context.boundariesMs.forEachIndexed { i, boundary ->
        if (boundary <= elapsedMs) index = i
    }
    return min(index, context.finishIndex)
}

internal fun stageIndexFor(boundaryIndex: Int, context: TimerContext): Int =
    min(boundaryIndex, max(0, context.boundariesMs.size - 1))

private fun advance(
    state: TimerState,
    nowMonoMs: Long,
    context: TimerContext,
    deliver: Boolean,
): ReduceResult {
    val materialized = materialize(state, nowMonoMs, context)
    if (materialized.status != TimerStatus.RUNNING) return ReduceResult(materialized, emptyList())

    val boundaryIndex = currentBoundaryIndex(materialized.elapsedMs, context)
    val finished = materialized.elapsedMs >= context.durationMs
    val crossed = boundaryIndex > materialized.lastCueIndex

    val next = materialized.copy(
        stageIndex = stageIndexFor(boundaryIndex, context),
        lastCueIndex = max(materialized.lastCueIndex, boundaryIndex),
        status = if (finished) TimerStatus.FINISHED else materialized.status,
        startMonoMs = if (finished) null else materialized.startMonoMs,
        accumulatedMs = if (finished) materialized.elapsedMs else materialized.accumulatedMs,
    )

    if (!deliver || !crossed) return ReduceResult(next, emptyList())
    return ReduceResult(
        next,
        listOf(
            CueEvent(
                kind = if (boundaryIndex >= context.finishIndex) CueKind.FINISH else CueKind.STAGE,
                boundaryIndex = boundaryIndex,
            ),
        ),
    )
}

/**
 * Pure timer reducer. Reconciliation always runs before an action is handled;
 * [TimerAction.Tick] is the only action that may deliver a cue, and it delivers
 * at most the latest newly crossed boundary.
 */
fun reduceTimer(state: TimerState, action: TimerAction, context: TimerContext): ReduceResult =
    when (action) {
        is TimerAction.Start -> {
            if (state.status != TimerStatus.IDLE) {
                ReduceResult(state, emptyList())
            } else {
                ReduceResult(
                    TimerState(
                        status = TimerStatus.RUNNING,
                        sessionId = action.sessionId,
                        accumulatedMs = 0L,
                        startMonoMs = action.nowMonoMs,
                        elapsedMs = 0L,
                        stageIndex = 0,
                        lastCueIndex = 0,
                    ),
                    emptyList(),
                )
            }
        }

        is TimerAction.Tick -> advance(state, action.nowMonoMs, context, deliver = true)

        is TimerAction.Pause -> {
            val reconciled = advance(state, action.nowMonoMs, context, deliver = false).state
            if (reconciled.status != TimerStatus.RUNNING) {
                ReduceResult(reconciled, emptyList())
            } else {
                ReduceResult(
                    reconciled.copy(
                        status = TimerStatus.PAUSED,
                        accumulatedMs = reconciled.elapsedMs,
                        startMonoMs = null,
                    ),
                    emptyList(),
                )
            }
        }

        is TimerAction.Resume -> {
            if (state.status != TimerStatus.PAUSED) {
                ReduceResult(state, emptyList())
            } else {
                val resumed = state.copy(
                    status = TimerStatus.RUNNING,
                    startMonoMs = action.nowMonoMs,
                    accumulatedMs = state.elapsedMs,
                )
                advance(resumed, action.nowMonoMs, context, deliver = false)
            }
        }

        is TimerAction.FinishEarly -> {
            val reconciled = advance(state, action.nowMonoMs, context, deliver = false).state
            if (reconciled.status == TimerStatus.IDLE) {
                ReduceResult(reconciled, emptyList())
            } else {
                ReduceResult(
                    reconciled.copy(
                        status = TimerStatus.FINISHED,
                        startMonoMs = null,
                        accumulatedMs = reconciled.elapsedMs,
                    ),
                    emptyList(),
                )
            }
        }

        TimerAction.Reset -> ReduceResult(initialTimerState(), emptyList())
    }

/** Silent reconciliation for visibility changes and background restores. */
fun reconcileTimer(state: TimerState, nowMonoMs: Long, context: TimerContext): ReduceResult =
    advance(state, nowMonoMs, context, deliver = false)
