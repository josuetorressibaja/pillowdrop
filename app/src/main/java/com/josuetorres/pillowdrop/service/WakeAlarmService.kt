package com.josuetorres.pillowdrop.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import com.josuetorres.pillowdrop.data.diagnostics.DiagnosticLogStore
import com.josuetorres.pillowdrop.data.diagnostics.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Rings the optional wake-up alarm after the shutdown routine: the default alarm sound on the
 * alarm audio stream (audible in silent mode, allowed through Do Not Disturb), rising volume,
 * repeating vibration, and a notification with Stop / Snooze. It stops by itself after
 * [MAX_RING_MS] so it can never ring forever.
 */
class WakeAlarmService : Service() {

    companion object {
        const val ACTION_RING = "com.josuetorres.pillowdrop.ACTION_WAKE_SERVICE_RING"
        const val ACTION_STOP = "com.josuetorres.pillowdrop.ACTION_WAKE_STOP"
        const val ACTION_SNOOZE = "com.josuetorres.pillowdrop.ACTION_WAKE_SNOOZE"
        const val ACTION_CANCEL_PENDING = "com.josuetorres.pillowdrop.ACTION_WAKE_CANCEL_PENDING"

        const val SNOOZE_MINUTES = 10
        private const val MAX_RING_MS = 10 * 60_000L
        private const val RAMP_STEP_MS = 3_000L
        private const val START_VOLUME = 0.2f
        private const val RAMP_STEP_VOLUME = 0.08f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ringtone: Ringtone? = null
    private var rampJob: Job? = null
    private var autoStopJob: Job? = null

    private val alarmAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                silence()
                finish()
            }
            ACTION_SNOOZE -> snooze()
            ACTION_CANCEL_PENDING -> cancelPending()
            else -> startRinging()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        silence()
        scope.cancel()
        super.onDestroy()
    }

    private fun startRinging() {
        // Must be called promptly after startForegroundService().
        ServiceCompat.startForeground(
            this,
            NotificationHelper.NOTIFICATION_ID_WAKE,
            NotificationHelper.buildWakeAlarmNotification(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        if (ringtone?.isPlaying == true) return

        scope.launch {
            // The alarm has fired: it is no longer "pending" for the boot receiver.
            ShutdownScheduler(applicationContext).cancelWakeAlarm("disparada")
        }

        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
            audioAttributes = alarmAudioAttributes
            isLooping = true
            volume = START_VOLUME
            play()
        }
        startVibration()

        rampJob = scope.launch {
            var volume = START_VOLUME
            while (volume < 1f) {
                delay(RAMP_STEP_MS)
                volume = (volume + RAMP_STEP_VOLUME).coerceAtMost(1f)
                ringtone?.volume = volume
            }
        }
        autoStopJob = scope.launch {
            delay(MAX_RING_MS)
            DiagnosticLogStore.log("WakeAlarm", "Alarma detenida automáticamente tras 10 min.", LogLevel.WARN)
            silence()
            finish()
        }
        DiagnosticLogStore.log("WakeAlarm", "Alarma de despertar sonando.", LogLevel.SUCCESS)
    }

    private fun snooze() {
        silence()
        scope.launch {
            ShutdownScheduler(applicationContext).scheduleWakeAlarm(SNOOZE_MINUTES)
            finish()
        }
    }

    /** Cancels a wake-up alarm that has not rung yet (and stops one that is ringing). */
    private fun cancelPending() {
        silence()
        scope.launch {
            ShutdownScheduler(applicationContext).cancelWakeAlarm("cancelada por el usuario")
            finish()
        }
    }

    private fun silence() {
        rampJob?.cancel()
        autoStopJob?.cancel()
        rampJob = null
        autoStopJob = null
        runCatching { ringtone?.stop() }
        ringtone = null
        vibrator()?.cancel()
    }

    private fun finish() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startVibration() {
        val vibrator = vibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(longArrayOf(0L, 600L, 400L, 600L, 1200L), 0)
        @Suppress("DEPRECATION")
        vibrator.vibrate(effect, alarmAudioAttributes)
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}
