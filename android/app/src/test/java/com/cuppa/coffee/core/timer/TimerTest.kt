package com.cuppa.coffee.core.timer

import com.cuppa.coffee.core.model.EspressoRecipe
import com.cuppa.coffee.core.model.PourOverRecipe
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.testing.Fixtures
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@Serializable
private data class TimerVector(
    val durationMs: Long,
    val boundariesMs: List<Long>,
    val finishIndex: Int,
)

@Serializable
private data class Crossing(
    val nowMonoMs: Long,
    val crossed: Boolean,
)

@Serializable
private data class BoundaryVector(
    val boundariesMs: List<Long>,
    val durationMs: Long,
    val finishIndex: Int,
    val before: Crossing,
    val at: Crossing,
)

@Serializable
private data class TimerFixture(
    val pourOver: TimerVector,
    val espresso: TimerVector,
    val boundary: BoundaryVector,
)

class TimerTest {

    private val fixture: TimerFixture =
        Fixtures.FixtureJson.decodeFromString(TimerFixture.serializer(), Fixtures.text("timer.json"))

    private fun contextOf(vector: TimerVector) =
        TimerContext(vector.durationMs, vector.boundariesMs, vector.finishIndex)

    private fun start(context: TimerContext, nowMonoMs: Long = 0L): TimerState =
        reduceTimer(initialTimerState(), TimerAction.Start("session-1", nowMonoMs), context).state

    @Test
    fun pourOverBoundariesDeliverOneCueEachAndFinishAtTheFinishIndex() {
        val context = contextOf(fixture.pourOver)
        var state = start(context)

        // Boundary 0 is already handled: lastCueIndex starts at 0.
        val atZero = reduceTimer(state, TimerAction.Tick(0L), context)
        assertTrue("boundary 0 must not re-deliver a cue", atZero.cues.isEmpty())

        fixture.pourOver.boundariesMs.drop(1).forEachIndexed { offset, boundary ->
            val result = reduceTimer(state, TimerAction.Tick(boundary), context)
            assertEquals("one cue at $boundary", 1, result.cues.size)
            assertEquals(CueKind.STAGE, result.cues[0].kind)
            assertEquals(offset + 1, result.cues[0].boundaryIndex)
            assertTrue(result.state.elapsedMs <= context.durationMs)
            state = result.state
        }

        val finish = reduceTimer(state, TimerAction.Tick(fixture.pourOver.durationMs), context)
        assertEquals(1, finish.cues.size)
        assertEquals(CueKind.FINISH, finish.cues[0].kind)
        assertEquals(fixture.pourOver.finishIndex, finish.cues[0].boundaryIndex)
        assertEquals(TimerStatus.FINISHED, finish.state.status)
        assertEquals(fixture.pourOver.durationMs, finish.state.elapsedMs)
        assertEquals(fixture.pourOver.durationMs, finish.state.accumulatedMs)
        assertNull(finish.state.startMonoMs)
    }

    @Test
    fun espressoDeliversOneFinishCueAtItsTarget() {
        val context = contextOf(fixture.espresso)
        val result = reduceTimer(start(context), TimerAction.Tick(28_000L), context)
        assertEquals(1, result.cues.size)
        assertEquals(CueKind.FINISH, result.cues[0].kind)
        assertEquals(fixture.espresso.finishIndex, result.cues[0].boundaryIndex)
        assertEquals(TimerStatus.FINISHED, result.state.status)
    }

    @Test
    fun aBoundaryIsCrossedAtItsExactMillisecond() {
        val context = TimerContext(
            fixture.boundary.durationMs,
            fixture.boundary.boundariesMs,
            fixture.boundary.finishIndex,
        )
        val started = start(context)

        val before = reduceTimer(started, TimerAction.Tick(fixture.boundary.before.nowMonoMs), context)
        assertEquals(fixture.boundary.before.crossed, before.cues.isNotEmpty())
        assertEquals(0, before.state.lastCueIndex)

        val at = reduceTimer(started, TimerAction.Tick(fixture.boundary.at.nowMonoMs), context)
        assertEquals(fixture.boundary.at.crossed, at.cues.isNotEmpty())
        assertEquals(1, at.cues.size)
        assertEquals(CueKind.STAGE, at.cues[0].kind)
        assertEquals(1, at.cues[0].boundaryIndex)
    }

    @Test
    fun timerBoundariesComeFromTheRecipe() {
        val pourOver = Fixtures.recipe("hoffmann-ultimate-v60").toDomain() as PourOverRecipe
        val pourOverContext = timerBoundaries(pourOver)
        assertEquals(pourOver.stages.map { it.atSeconds * 1000L }, pourOverContext.boundariesMs)
        assertEquals(pourOver.stages.size, pourOverContext.finishIndex)
        assertEquals(pourOver.durationSeconds * 1000L, pourOverContext.durationMs)

        val espresso = Fixtures.recipe("iced-spanish-latte").toDomain() as EspressoRecipe
        val espressoContext = timerBoundaries(espresso)
        assertEquals(listOf(0L), espressoContext.boundariesMs)
        assertEquals(1, espressoContext.finishIndex)
        assertEquals(espresso.shotTargetSeconds * 1000L, espressoContext.durationMs)
    }

    /** Review Focus 4: a monotonic reading before the anchor must not go negative. */
    @Test
    fun aTickBeforeTheAnchorProducesNoNegativeElapsedAndNoCue() {
        val context = contextOf(fixture.pourOver)
        val started = start(context, nowMonoMs = 10_000L)
        val result = reduceTimer(started, TimerAction.Tick(5_000L), context)
        assertEquals(0L, result.state.elapsedMs)
        assertTrue(result.cues.isEmpty())
        assertEquals(TimerStatus.RUNNING, result.state.status)
        assertEquals(10_000L, result.state.startMonoMs)
    }

    @Test
    fun displayedSecondsFloorsAndNeverGoesNegative() {
        assertEquals(59L, displayedSeconds(59_999L))
        assertEquals(0L, displayedSeconds(-1L))
        assertEquals(0L, displayedSeconds(0L))
        assertEquals(210L, displayedSeconds(210_000L))
    }

    @Test
    fun resetReturnsTheInitialStateFromEveryStatus() {
        val context = contextOf(fixture.pourOver)
        val running = start(context)
        val paused = reduceTimer(running, TimerAction.Pause(1_000L), context).state
        val finished = reduceTimer(running, TimerAction.FinishEarly(1_000L), context).state

        listOf(initialTimerState(), running, paused, finished).forEach { state ->
            val result = reduceTimer(state, TimerAction.Reset, context)
            assertEquals(initialTimerState(), result.state)
            assertTrue(result.cues.isEmpty())
        }
    }

    @Test
    fun pauseAndResumeDoNotCountTheTimeSpentPaused() {
        val context = contextOf(fixture.pourOver)
        val running = start(context)

        val paused = reduceTimer(running, TimerAction.Pause(20_000L), context)
        assertTrue(paused.cues.isEmpty())
        assertEquals(TimerStatus.PAUSED, paused.state.status)
        assertEquals(20_000L, paused.state.elapsedMs)
        assertEquals(20_000L, paused.state.accumulatedMs)
        assertNull(paused.state.startMonoMs)

        // 80 s pass while paused; the 45 s boundary must not be crossed on resume.
        val resumed = reduceTimer(paused.state, TimerAction.Resume(100_000L), context)
        assertTrue(resumed.cues.isEmpty())
        assertEquals(TimerStatus.RUNNING, resumed.state.status)
        assertEquals(20_000L, resumed.state.elapsedMs)
        assertEquals(100_000L, resumed.state.startMonoMs)

        val ticked = reduceTimer(resumed.state, TimerAction.Tick(130_000L), context)
        assertEquals(50_000L, ticked.state.elapsedMs)
        assertEquals(1, ticked.cues.size)
        assertEquals(CueKind.STAGE, ticked.cues[0].kind)
        assertEquals(1, ticked.cues[0].boundaryIndex)
    }

    @Test
    fun reconciliationAdvancesWithoutDeliveringCues() {
        val context = contextOf(fixture.pourOver)
        val started = start(context)
        val reconciled = reconcileTimer(started, 45_000L, context)
        assertTrue(reconciled.cues.isEmpty())
        assertEquals(45_000L, reconciled.state.elapsedMs)
        assertEquals(1, reconciled.state.lastCueIndex)
        assertEquals(TimerStatus.RUNNING, reconciled.state.status)
    }

    @Test
    fun startIsIgnoredUnlessTheTimerIsIdle() {
        val context = contextOf(fixture.pourOver)
        val running = start(context)
        val again = reduceTimer(running, TimerAction.Start("session-2", 500L), context)
        assertEquals(running, again.state)
        assertTrue(again.cues.isEmpty())
    }

    @Test
    fun resumeIsIgnoredUnlessTheTimerIsPaused() {
        val context = contextOf(fixture.pourOver)
        val running = start(context)
        val result = reduceTimer(running, TimerAction.Resume(500L), context)
        assertEquals(running, result.state)
        assertTrue(result.cues.isEmpty())
    }

    /** Doc 00 requires a late wake: only the latest newly crossed boundary cues. */
    @Test
    fun aLateWakeDeliversOnlyTheLatestNewlyCrossedBoundary() {
        val context = contextOf(fixture.pourOver)
        val result = reduceTimer(start(context), TimerAction.Tick(105_000L), context)
        assertEquals(1, result.cues.size)
        assertEquals(CueKind.STAGE, result.cues[0].kind)
        assertEquals(3, result.cues[0].boundaryIndex)
        assertEquals(105_000L, result.state.elapsedMs)
        assertEquals(3, result.state.lastCueIndex)
        assertEquals(3, result.state.stageIndex)
    }

    /** Doc 00 requires duplicate ticks to be silent. */
    @Test
    fun aSecondTickAtTheSameMillisecondDeliversNothing() {
        val context = contextOf(fixture.pourOver)
        val first = reduceTimer(start(context), TimerAction.Tick(45_000L), context)
        assertEquals(1, first.cues.size)

        val second = reduceTimer(first.state, TimerAction.Tick(45_000L), context)
        assertTrue("a duplicate tick must not re-deliver a cue", second.cues.isEmpty())
        assertEquals(first.state, second.state)
    }

    /** Doc 00 requires the finish cue to fire once. */
    @Test
    fun aFinishedTimerDeliversNoFurtherCues() {
        val context = contextOf(fixture.pourOver)
        val finished = reduceTimer(start(context), TimerAction.Tick(fixture.pourOver.durationMs), context)
        assertEquals(TimerStatus.FINISHED, finished.state.status)
        assertEquals(1, finished.cues.size)

        val later = reduceTimer(
            finished.state,
            TimerAction.Tick(fixture.pourOver.durationMs + 5_000L),
            context,
        )
        assertTrue(later.cues.isEmpty())
        assertEquals(finished.state, later.state)
    }

    @Test
    fun finishEarlyEndsTheSessionFromEveryLiveStatus() {
        val context = contextOf(fixture.pourOver)

        val fromIdle = reduceTimer(initialTimerState(), TimerAction.FinishEarly(1_000L), context)
        assertEquals(initialTimerState(), fromIdle.state)
        assertTrue(fromIdle.cues.isEmpty())

        val fromRunning = reduceTimer(start(context), TimerAction.FinishEarly(20_000L), context)
        assertEquals(TimerStatus.FINISHED, fromRunning.state.status)
        assertEquals(20_000L, fromRunning.state.elapsedMs)
        assertEquals(20_000L, fromRunning.state.accumulatedMs)
        assertNull(fromRunning.state.startMonoMs)
        assertTrue(fromRunning.cues.isEmpty())

        // Time spent paused must not be added by the finish.
        val paused = reduceTimer(start(context), TimerAction.Pause(20_000L), context).state
        val fromPaused = reduceTimer(paused, TimerAction.FinishEarly(90_000L), context)
        assertEquals(TimerStatus.FINISHED, fromPaused.state.status)
        assertEquals(20_000L, fromPaused.state.elapsedMs)
        assertEquals(20_000L, fromPaused.state.accumulatedMs)
        assertNull(fromPaused.state.startMonoMs)
    }
}
