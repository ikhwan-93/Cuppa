package com.cuppa.coffee.core.timer

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.RecipeWire
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

@Serializable
enum class SnapshotState { RUNNING, PAUSED, FINISHED }

/**
 * Identifies the monotonic clock the anchor was taken on. A monotonic reading
 * is only comparable within one boot, so the anchor is trusted only when both
 * the platform and the boot count match the current process.
 */
@Serializable
data class AnchorContext(val platform: String, val bootCount: Int)

/**
 * The persisted brew session. The recipe is stored as the validated
 * [RecipeWire], per doc 02's rule to preserve by encoding the validated DTO —
 * never a projected subclass, which would drop provenance and timestamps.
 */
@Serializable
data class SessionSnapshot(
    val version: Int = 1,
    val sessionId: String,
    val state: SnapshotState,
    val recipe: RecipeWire,
    val doseTenths: Int,
    val elapsedMsAtSave: Long,
    val savedWallEpochMs: Long,
    val runningAnchorMonotonicMs: Long? = null,
    val anchorContext: AnchorContext? = null,
    val lastLogicalCueIndex: Int,
)

data class CreateSnapshotInput(
    val state: TimerState,
    val recipe: RecipeWire,
    val doseTenths: Int,
    val nowMonoMs: Long,
    val nowWallEpochMs: Long,
    val bootCount: Int,
)

/**
 * The clock values restore needs: the monotonic reading from
 * `SystemClock.elapsedRealtime()`, the wall clock, and the boot identifier.
 */
data class RestoreClock(val monoMs: Long, val wallEpochMs: Long, val bootCount: Int)

sealed interface RestoreResult {
    data class Restored(val state: TimerState) : RestoreResult
    data object Invalid : RestoreResult
}

/** Idle sessions are never persisted. */
fun createSessionSnapshot(input: CreateSnapshotInput): SessionSnapshot? {
    val state = input.state
    val sessionId = state.sessionId ?: return null
    val snapshotState = when (state.status) {
        TimerStatus.IDLE -> return null
        TimerStatus.RUNNING -> SnapshotState.RUNNING
        TimerStatus.PAUSED -> SnapshotState.PAUSED
        TimerStatus.FINISHED -> SnapshotState.FINISHED
    }
    val running = state.status == TimerStatus.RUNNING

    return SessionSnapshot(
        sessionId = sessionId,
        state = snapshotState,
        recipe = input.recipe,
        doseTenths = input.doseTenths,
        elapsedMsAtSave = state.elapsedMs,
        savedWallEpochMs = input.nowWallEpochMs,
        // The anchor is the monotonic reading at save time, so recovery adds
        // only the time that passed while the app was closed.
        runningAnchorMonotonicMs = if (running) input.nowMonoMs else null,
        anchorContext = if (running) AnchorContext(platform = "android", bootCount = input.bootCount) else null,
        lastLogicalCueIndex = state.lastCueIndex,
    )
}

/**
 * Restores a snapshot. Crossed boundaries are marked handled: recovery never
 * plays catch-up cues, so this returns no cue list at all.
 *
 * The monotonic anchor is trusted only when the snapshot's platform is `android`
 * and its boot count matches the current boot; otherwise the wall clock is the
 * fallback, because a monotonic reading from another boot is meaningless.
 */
fun restoreSessionSnapshot(
    text: String,
    context: TimerContext,
    clock: RestoreClock,
): RestoreResult {
    val snapshot = try {
        CuppaJson.decodeFromString(SessionSnapshot.serializer(), text)
    } catch (invalid: SerializationException) {
        return RestoreResult.Invalid
    }
    if (snapshot.version != 1) return RestoreResult.Invalid

    val anchorTrusted = snapshot.state == SnapshotState.RUNNING &&
        snapshot.runningAnchorMonotonicMs != null &&
        snapshot.anchorContext?.platform == "android" &&
        snapshot.anchorContext.bootCount == clock.bootCount

    var elapsedMs = snapshot.elapsedMsAtSave
    if (snapshot.state == SnapshotState.RUNNING) {
        val delta = if (anchorTrusted) {
            max(0L, clock.monoMs - (snapshot.runningAnchorMonotonicMs ?: 0L))
        } else {
            max(0L, clock.wallEpochMs - snapshot.savedWallEpochMs)
        }
        elapsedMs += delta
    }
    elapsedMs = min(context.durationMs, max(0L, elapsedMs))

    val boundaryIndex = currentBoundaryIndex(elapsedMs, context)
    val finished = elapsedMs >= context.durationMs || snapshot.state == SnapshotState.FINISHED

    val base = TimerState(
        status = if (finished) TimerStatus.FINISHED else statusOf(snapshot.state),
        sessionId = snapshot.sessionId,
        accumulatedMs = elapsedMs,
        startMonoMs = null,
        elapsedMs = elapsedMs,
        stageIndex = stageIndexFor(boundaryIndex, context),
        lastCueIndex = max(snapshot.lastLogicalCueIndex, boundaryIndex),
    )

    return if (base.status == TimerStatus.RUNNING) {
        RestoreResult.Restored(base.copy(startMonoMs = clock.monoMs))
    } else {
        RestoreResult.Restored(base)
    }
}

private fun statusOf(state: SnapshotState): TimerStatus = when (state) {
    SnapshotState.RUNNING -> TimerStatus.RUNNING
    SnapshotState.PAUSED -> TimerStatus.PAUSED
    SnapshotState.FINISHED -> TimerStatus.FINISHED
}
