package com.cuppa.coffee.service

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.*
import android.provider.Settings
import com.cuppa.coffee.R
import com.cuppa.coffee.core.timer.CueKind

internal interface CueOutput {
    fun prepare()
    fun play(kind: CueKind, sound: Boolean, haptics: Boolean)
    fun cancel()
    fun release()
}

internal class CuePlayer(private val context: Context) : CueOutput {
    private var pool: SoundPool? = null
    private var stage = 0
    private var finish = 0
    private var stream = 0
    private val handler = Handler(Looper.getMainLooper())
    private val cleanup = Runnable { release() }
    @Suppress("DEPRECATION")
    private val vibrator by lazy {
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)
    }
    override fun prepare() {
        handler.removeCallbacks(cleanup)
        if (pool != null) return
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()
        pool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attributes).build().also {
            stage = it.load(context, R.raw.brew_stage, 1)
            finish = it.load(context, R.raw.brew_finish, 1)
        }
    }
    @Suppress("DEPRECATION")
    override fun play(kind: CueKind, sound: Boolean, haptics: Boolean) {
        val completed = kind == CueKind.FINISH
        if (sound) stream = pool?.play(if (completed) finish else stage, 1f, 1f, 1, 0, 1f) ?: 0
        if (haptics && vibrator?.hasVibrator() == true && Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0) {
            val pattern = longArrayOf(0, 35, 60, 50)
            if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(if (completed) VibrationEffect.createWaveform(pattern, -1) else VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            else if (completed) vibrator?.vibrate(pattern, -1) else vibrator?.vibrate(35)
        }
        if (completed) handler.postDelayed(cleanup, 250)
    }
    override fun cancel() { pool?.stop(stream); vibrator?.cancel() }
    override fun release() { handler.removeCallbacks(cleanup); cancel(); pool?.release(); pool = null }
}
