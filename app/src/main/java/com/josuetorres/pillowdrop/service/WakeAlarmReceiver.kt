package com.josuetorres.pillowdrop.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Receives the wake-up alarm set with AlarmManager.setAlarmClock. Alarm-clock alarms are allowed
 * to start a foreground service from the background, so the ringing lives in [WakeAlarmService].
 */
class WakeAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_RING = "com.josuetorres.pillowdrop.ACTION_WAKE_RING"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_RING) return
        ContextCompat.startForegroundService(
            context,
            Intent(context, WakeAlarmService::class.java).setAction(WakeAlarmService.ACTION_RING)
        )
    }
}
