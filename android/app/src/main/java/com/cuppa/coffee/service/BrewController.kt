package com.cuppa.coffee.service

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.cuppa.coffee.core.model.*
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.scaling.scaleRecipe
import com.cuppa.coffee.core.timer.*
import com.cuppa.coffee.data.preferences.SessionStore
import com.cuppa.coffee.data.preferences.SettingsStore
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.io.IOException
import java.util.UUID

data class BrewState(val recipe: Recipe? = null, val dose: Int = 0, val timer: TimerState = initialTimerState(), val message: String? = null) {
    val active get() = timer.status == TimerStatus.RUNNING || timer.status == TimerStatus.PAUSED
    val stage get() = (recipe as? PourOverRecipe)?.stages?.getOrNull(timer.stageIndex)?.label ?: "Shot"
}

/** All mutations, including restoration and disk writes, run in mailbox order. */
class BrewController internal constructor(private val app: Context, private val store: SessionStore, preferences: SettingsStore,
    private val cues: CueOutput = CuePlayer(app), private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) {
    private val events = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val current = MutableStateFlow(BrewState())
    val state = current.asStateFlow()
    private var settings: com.cuppa.coffee.data.preferences.Settings? = null
    private var visible = false
    private var service = false
    private var tick: Job? = null
    private val boot get() = runCatching { Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT) }.getOrNull()

    init {
        scope.launch {
            restore()
            for (event in events) try { event() } catch (_: IOException) { notice("Session could not be saved on this device.") }
        }
        scope.launch { preferences.settings.collect { next -> post {
            settings = next
            if (!next.sound || !next.haptics) cues.cancel()
            if (!next.backgroundCues && service) BrewTimerService.stop(app)
        } } }
    }

    private suspend fun restore() {
        val result = store.read()
        val snapshot = (result as? Result.Ok)?.value ?: run {
            if (result is Result.Fail) {
                if (result.issues.any { it.code == IssueCode.STORAGE_FAILED }) notice("Saved session could not be read.")
                else discardInvalidSnapshot()
            }
            return
        }
        val restored = runCatching {
            val recipe = snapshot.recipe.toDomain()
            val clock = RestoreClock(SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot)
            val restored = restoreSessionSnapshot(CuppaJson.encodeToString(SessionSnapshot.serializer(), snapshot), timerBoundaries(recipe), clock) as RestoreResult.Restored
            require(!scaleRecipe(recipe, snapshot.doseTenths).tooSmall)
            BrewState(recipe, snapshot.doseTenths, restored.state)
        }
        restored.onSuccess { current.value = it }.onFailure { discardInvalidSnapshot() }
    }

    private suspend fun discardInvalidSnapshot() {
        try {
            store.clear()
            notice("Invalid saved session was discarded.")
        } catch (_: IOException) {
            notice("Invalid saved session could not be removed.")
        }
    }

    private fun post(event: suspend () -> Unit) { events.trySend(event) }
    private fun notice(message: String) { current.value = current.value.copy(message = message) }
    fun prepare(recipe: Recipe, dose: Int) = post {
        if (!current.value.active && !scaleRecipe(recipe, dose).tooSmall) {
            current.value = BrewState(recipe, dose)
            store.clear()
        }
    }
    fun visibility(value: Boolean) = post { val owned = visible || service; visible = value; ownership(owned) }
    fun serviceLive(value: Boolean) = post { val owned = visible || service; service = value; ownership(owned) }
    private suspend fun ownership(wasOwned: Boolean) {
        if (wasOwned != (visible || service)) {
            val s = current.value
            if (s.recipe != null && s.timer.status == TimerStatus.RUNNING) {
                val now = SystemClock.elapsedRealtime()
                current.value = s.copy(timer = reconcileTimer(s.timer, now, timerBoundaries(s.recipe)).state)
                if ((visible || service) && current.value.active) cues.prepare()
                schedule()
                save(now)
            }
        }
    }

    fun action(name: String, id: String?, userGesture: Boolean = false) = post {
        val s = current.value
        val recipe = s.recipe ?: return@post
        if (id != s.timer.sessionId) return@post
        val now = SystemClock.elapsedRealtime()
        val action = when (name) {
            "Start" -> TimerAction.Start(UUID.randomUUID().toString(), now)
            "Resume" -> TimerAction.Resume(now)
            "Pause" -> TimerAction.Pause(now)
            "Finish" -> TimerAction.FinishEarly(now)
            "Reset" -> TimerAction.Reset
            else -> return@post
        }
        val next = reduceTimer(s.timer, action, timerBoundaries(recipe)).state
        if (next == s.timer) return@post
        current.value = s.copy(timer = next)
        if (next.status == TimerStatus.RUNNING) cues.prepare() else cues.release()
        if (userGesture && visible && next.status == TimerStatus.RUNNING && settings?.backgroundCues == true && !service) {
            if (!BrewTimerService.start(app, next.sessionId!!)) fallback()
        }
        schedule()
        save(now)
    }
    fun fallback() = post { notice("Background cues are off. Elapsed time will recover when you return.") }

    private fun schedule() {
        tick?.cancel()
        val s = current.value
        if ((!visible && !service) || s.timer.status != TimerStatus.RUNNING) return
        tick = scope.launch {
            delay(1000 - s.timer.elapsedMs % 1000)
            post {
                if (current.value.timer.sessionId != s.timer.sessionId || current.value.timer.status != TimerStatus.RUNNING || (!visible && !service)) return@post
                val now = SystemClock.elapsedRealtime()
                val result = reduceTimer(current.value.timer, TimerAction.Tick(now), timerBoundaries(s.recipe!!))
                current.value = current.value.copy(timer = result.state)
                val allowed = visible || (service && settings?.backgroundCues == true && BrewTimerService.permitted(app))
                if (allowed) result.cues.forEach { cue -> cues.play(cue.kind, settings?.sound == true, settings?.haptics == true) }
                if (service && !BrewTimerService.permitted(app)) { BrewTimerService.stop(app); fallback() }
                schedule()
                if (result.cues.isNotEmpty()) save(now)
            }
        }
    }
    private suspend fun save(now: Long) {
        val s = current.value
        val snapshot = createSessionSnapshot(CreateSnapshotInput(s.timer, s.recipe!!.toWire(), s.dose, now, System.currentTimeMillis(), boot))
        if (snapshot == null) store.clear() else store.write(snapshot)
    }
}
