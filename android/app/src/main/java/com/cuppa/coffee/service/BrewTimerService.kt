package com.cuppa.coffee.service

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cuppa.coffee.CuppaApplication
import com.cuppa.coffee.MainActivity
import com.cuppa.coffee.core.timer.TimerStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class BrewTimerService : Service() {
    private val brew get() = (application as CuppaApplication).container.brew
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var owner: String? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra("session")
        val state = brew.state.value
        if (id == null || state.timer.sessionId != id || !state.active) {
            if (owner == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent.action == "Attach" && owner == null) {
            try {
                check(permitted(this))
                promote(state)
                owner = id
                brew.serviceLive(true)
            } catch (_: RuntimeException) { brew.fallback(); stopSelf(); return START_NOT_STICKY }
            scope.launch {
                brew.state.distinctUntilChangedBy { Triple(it.timer.sessionId, it.timer.status, it.timer.stageIndex) }.collect {
                    if (it.timer.sessionId != id || !it.active) stopSelf()
                    else if (permitted(this@BrewTimerService)) promote(it) else { brew.fallback(); stopSelf() }
                }
            }
        } else if (owner == id) brew.action(intent.action.orEmpty(), id)
        else stopSelf(startId)
        return START_NOT_STICKY
    }
    private fun promote(s: BrewState) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = Intent(this, MainActivity::class.java).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        fun control(action: String): PendingIntent {
            val intent = Intent(this, BrewTimerService::class.java).setAction(action).setData(Uri.parse("cuppa:brew/${s.timer.sessionId}/$action")).putExtra("session", s.timer.sessionId)
            return PendingIntent.getService(this, 0, intent, flags)
        }
        val running = s.timer.status == TimerStatus.RUNNING
        val action = if (running) "Pause" else "Resume"
        val notification = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(s.recipe?.title).setContentText(if (running) s.stage else "Paused · ${s.stage}")
            .setSilent(true).setOnlyAlertOnce(true).setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, flags))
            .setWhen(System.currentTimeMillis() - s.timer.elapsedMs).setUsesChronometer(running)
            .addAction(0, action, control(action)).addAction(0, "Finish", control("Finish")).build()
        ServiceCompat.startForeground(this, 101, notification, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
    }
    override fun onDestroy() {
        scope.cancel()
        if (owner != null) brew.serviceLive(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    companion object {
        const val OPEN = "com.cuppa.coffee.OPEN_BREW"
        private const val CHANNEL = "cuppa_brew_status_v1"
        fun permitted(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= 26) {
                val manager = context.getSystemService(NotificationManager::class.java)
                if (manager.getNotificationChannel(CHANNEL) == null) manager.createNotificationChannel(NotificationChannel(CHANNEL, "Brew status", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false) })
                if (manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE) return false
            }
            return NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        fun start(context: Context, id: String): Boolean = try {
            permitted(context) && ContextCompat.startForegroundService(context, Intent(context, BrewTimerService::class.java).setAction("Attach").putExtra("session", id)) != null
        } catch (_: RuntimeException) { false }
        fun stop(context: Context) { context.stopService(Intent(context, BrewTimerService::class.java)) }
    }
}
