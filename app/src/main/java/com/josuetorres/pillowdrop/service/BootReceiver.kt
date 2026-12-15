package com.josuetorres.pillowdrop.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.josuetorres.pillowdrop.data.preferences.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val scheduler = ShutdownScheduler(appContext, repo)
                val now = System.currentTimeMillis()

                val activeTimer = repo.getActiveTimerSnapshot()
                if (activeTimer.isActive) {
                    if (activeTimer.triggerEpochMillis > now + 5_000L) {
                        scheduler.scheduleExactTimestamp(
                            triggerEpochMillis = activeTimer.triggerEpochMillis,
                            autoStartedFromCall = activeTimer.autoStartedFromCall,
                            label = activeTimer.label.ifBlank { "Restaurado tras reinicio" }
                        )
                    } else {
                        repo.clearActiveTimer()
                    }
                }

                // Alarms do not survive a reboot: re-arm a pending wake-up alarm that is still ahead.
                val wakeAlarmAt = repo.getWakeAlarmAtMillis()
                if (wakeAlarmAt > now + 2_000L) {
                    scheduler.armWakeAlarm(wakeAlarmAt)
                } else if (wakeAlarmAt > 0L) {
                    repo.setWakeAlarmAtMillis(0L)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
