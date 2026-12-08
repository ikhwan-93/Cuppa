package com.cuppa.coffee.core.timer

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.testing.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSnapshotTest {

    private val context = TimerContext(
        durationMs = 210_000L,
        boundariesMs = listOf(0L, 45_000L, 75_000L, 105_000L),
        finishIndex = 4,
    )

    private val wire = Fixtures.recipe("hoffmann-ultimate-v60")

    private val running = TimerState(
        status = TimerStatus.RUNNING,
        sessionId = "session-1",
        accumulatedMs = 0L,
        startMonoMs = 5_000L,
        elapsedMs = 10_000L,
        stageIndex = 0,
        lastCueIndex = 0,
    )

    private val paused = running.copy(
        status = TimerStatus.PAUSED,
        accumulatedMs = 10_000L,
        startMonoMs = null,
    )

    private fun snapshotOf(state: TimerState, nowMonoMs: Long = 5_000L, bootCount: Int? = 7) =
        requireNotNull(
            createSessionSnapshot(
                CreateSnapshotInput(
                    state = state,
                    recipe = wire,
                    doseTenths = 300,
                    nowMonoMs = nowMonoMs,
                    nowWallEpochMs = 1_000_000L,
                    bootCount = bootCount,
                ),
            ),
        )

    private val clock = RestoreClock(monoMs = 25_000L, wallEpochMs = 9_000_000L, bootCount = 7)

    private fun encode(snapshot: SessionSnapshot) =
        CuppaJson.encodeToString(SessionSnapshot.serializer(), snapshot)

    private fun restore(text: String, at: RestoreClock = clock) =
        restoreSessionSnapshot(text, context, at)

    private fun restoredState(text: String, clock: RestoreClock): TimerState {
        val result = restoreSessionSnapshot(text, context, clock)
        assertTrue("expected a restored snapshot, got $result", result is RestoreResult.Restored)
        return (result as RestoreResult.Restored).state
    }

    @Test
    fun idleSessionsAreNeverPersisted() {
        assertNull(
            createSessionSnapshot(
                CreateSnapshotInput(
                    state = initialTimerState(),
                    recipe = wire,
                    doseTenths = 300,
                    nowMonoMs = 5_000L,
                    nowWallEpochMs = 1_000_000L,
                    bootCount = 7,
                ),
            ),
        )
    }

    @Test
    fun aRunningSnapshotCarriesTheMonotonicAnchorAndItsContext() {
        val snapshot = snapshotOf(running)
        assertEquals(SnapshotState.RUNNING, snapshot.state)
        assertEquals(5_000L, snapshot.runningAnchorMonotonicMs)
        assertEquals(AnchorContext(platform = "android", bootCount = 7), snapshot.anchorContext)
        assertEquals(10_000L, snapshot.elapsedMsAtSave)
        assertEquals(1_000_000L, snapshot.savedWallEpochMs)
    }

    @Test
    fun aPausedSnapshotCarriesNoAnchor() {
        val snapshot = snapshotOf(paused)
        assertEquals(SnapshotState.PAUSED, snapshot.state)
        assertNull(snapshot.runningAnchorMonotonicMs)
        assertNull(snapshot.anchorContext)
    }

    @Test
    fun restoreAddsTheMonotonicDeltaWhenTheBootCountMatches() {
        val clock = RestoreClock(monoMs = 25_000L, wallEpochMs = 9_000_000L, bootCount = 7)
        val state = restoredState(encode(snapshotOf(running)), clock)
        assertEquals(30_000L, state.elapsedMs)
        assertEquals(30_000L, state.accumulatedMs)
        assertEquals(TimerStatus.RUNNING, state.status)
        assertEquals(25_000L, state.startMonoMs)
        assertEquals("session-1", state.sessionId)
    }

    @Test
    fun unavailableBootIdentifierUsesWallTimeEvenIfBothReadsAreUnavailable() {
        val saved = snapshotOf(running, bootCount = null)
        assertNull(saved.anchorContext)
        assertNull(saved.runningAnchorMonotonicMs)
        val restored = restoredState(encode(saved), RestoreClock(25_000L, 1_015_000L, null))
        assertEquals(25_000L, restored.elapsedMs)
    }

    /** Review Focus 5: a foreign boot count must not trust the monotonic anchor. */
    @Test
    fun restoreFallsBackToTheWallClockWhenTheBootCountDiffers() {
        val clock = RestoreClock(monoMs = 25_000L, wallEpochMs = 1_015_000L, bootCount = 8)
        val state = restoredState(encode(snapshotOf(running)), clock)
        assertEquals(25_000L, state.elapsedMs)
        assertEquals(TimerStatus.RUNNING, state.status)
    }

    @Test
    fun restoreFallsBackToTheWallClockForAForeignPlatform() {
        val snapshot = snapshotOf(running)
        val foreign = snapshot.copy(
            anchorContext = requireNotNull(snapshot.anchorContext).copy(platform = "web"),
        )
        val clock = RestoreClock(monoMs = 25_000L, wallEpochMs = 1_015_000L, bootCount = 7)
        val state = restoredState(encode(foreign), clock)
        assertEquals(25_000L, state.elapsedMs)
    }

    @Test
    fun restoreMarksCrossedBoundariesHandledAndDeliversNoCues() {
        val clock = RestoreClock(monoMs = 55_000L, wallEpochMs = 9_000_000L, bootCount = 7)
        val result = restoreSessionSnapshot(encode(snapshotOf(running)), context, clock)
        assertTrue(result is RestoreResult.Restored)
        val state = (result as RestoreResult.Restored).state
        assertEquals(60_000L, state.elapsedMs)
        assertEquals(1, state.lastCueIndex)
        assertEquals(1, state.stageIndex)
    }

    @Test
    fun aFinishedSnapshotRestoresAsFinished() {
        val finished = running.copy(
            status = TimerStatus.FINISHED,
            accumulatedMs = 100_000L,
            startMonoMs = null,
            elapsedMs = 100_000L,
        )
        val clock = RestoreClock(monoMs = 25_000L, wallEpochMs = 9_000_000L, bootCount = 7)
        val state = restoredState(encode(snapshotOf(finished)), clock)
        assertEquals(TimerStatus.FINISHED, state.status)
        assertNull(state.startMonoMs)
    }

    @Test
    fun anUnsupportedVersionRestoresAsInvalid() {
        val text = encode(snapshotOf(running).copy(version = 2))
        val result = restoreSessionSnapshot(
            text,
            context,
            RestoreClock(monoMs = 25_000L, wallEpochMs = 9_000_000L, bootCount = 7),
        )
        assertEquals(RestoreResult.Invalid, result)
    }

    @Test
    fun malformedJsonRestoresAsInvalid() {
        val result = restoreSessionSnapshot(
            "{ not json",
            context,
            RestoreClock(monoMs = 25_000L, wallEpochMs = 9_000_000L, bootCount = 7),
        )
        assertEquals(RestoreResult.Invalid, result)
    }

    @Test
    fun anUnknownKeyRestoresAsInvalid() {
        val text = encode(snapshotOf(running)).replaceFirst("{", "{\"extra\":1,")
        assertNotNull(text)
        val result = restoreSessionSnapshot(
            text,
            context,
            RestoreClock(monoMs = 25_000L, wallEpochMs = 9_000_000L, bootCount = 7),
        )
        assertEquals(RestoreResult.Invalid, result)
    }

    /**
     * Doc 00 fixes the persisted shape: `version: 1` and a lowercase `state`
     * token. `encodeDefaults = false` would otherwise drop the version marker,
     * and the enum's default names would persist `RUNNING`.
     */
    @Test
    fun theEncodedSnapshotCarriesTheVersionAndTheLowercaseStateToken() {
        val text = encode(snapshotOf(running))
        assertTrue("expected a version marker in $text", text.contains("\"version\":1"))
        assertTrue("expected a lowercase state token in $text", text.contains("\"state\":\"running\""))
    }

    @Test
    fun anAbsentVersionRestoresAsInvalid() {
        val text = encode(snapshotOf(running)).replaceFirst("\"version\":1,", "")
        assertEquals(RestoreResult.Invalid, restore(text))
    }

    @Test
    fun anUppercaseStateTokenRestoresAsInvalid() {
        val text = encode(snapshotOf(running)).replace("\"state\":\"running\"", "\"state\":\"RUNNING\"")
        assertEquals(RestoreResult.Invalid, restore(text))
    }

    /** The web guard rejects an empty session id; kotlinx only checks the type. */
    @Test
    fun anEmptySessionIdRestoresAsInvalid() {
        val text = encode(snapshotOf(running).copy(sessionId = ""))
        assertEquals(RestoreResult.Invalid, restore(text))
    }

    /**
     * A negative base is not clamped on its own: the anchor delta is added first,
     * so today this restores as a plausible elapsed time instead of being refused.
     */
    @Test
    fun aNegativeElapsedAtSaveRestoresAsInvalid() {
        val text = encode(snapshotOf(running).copy(elapsedMsAtSave = -5_000L))
        assertEquals(RestoreResult.Invalid, restore(text))
    }

    @Test
    fun aNegativeCueIndexRestoresAsInvalid() {
        val text = encode(snapshotOf(running).copy(lastLogicalCueIndex = -3))
        assertEquals(RestoreResult.Invalid, restore(text))
    }

    /**
     * `createSessionSnapshot` records the last *materialized* elapsed, while the
     * anchor is the save-time monotonic reading. A caller that snapshots without
     * reconciling first therefore drops the time since the last tick, and it can
     * never come back on restore. This mirrors the web store exactly, so the
     * ordering rule belongs to the caller: plan F's controller must call
     * [reconcileTimer] immediately before [createSessionSnapshot].
     */
    @Test
    fun reconcilingBeforeSnapshottingIsRequiredOrTheTimeSinceTheLastTickIsLost() {
        val started = reduceTimer(initialTimerState(), TimerAction.Start("session-1", 0L), context).state
        val ticked = reduceTimer(started, TimerAction.Tick(10_000L), context).state
        assertEquals(10_000L, ticked.elapsedMs)

        val at = RestoreClock(monoMs = 34_000L, wallEpochMs = 9_000_000L, bootCount = 7)

        // Saved at mono 14 000 without reconciling: the 4 000 ms since the last
        // tick never reaches the snapshot.
        val stale = restoredState(encode(snapshotOf(ticked, nowMonoMs = 14_000L)), at)
        assertEquals(30_000L, stale.elapsedMs)

        val fresh = reconcileTimer(ticked, 14_000L, context).state
        val kept = restoredState(encode(snapshotOf(fresh, nowMonoMs = 14_000L)), at)
        assertEquals(34_000L, kept.elapsedMs)
    }
}
