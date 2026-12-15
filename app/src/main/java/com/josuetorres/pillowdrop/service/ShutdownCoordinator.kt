package com.josuetorres.pillowdrop.service

import android.content.Context
import com.josuetorres.pillowdrop.data.diagnostics.DiagnosticLogStore
import com.josuetorres.pillowdrop.data.diagnostics.LogLevel
import com.josuetorres.pillowdrop.data.preferences.SettingsRepository
import com.josuetorres.pillowdrop.domain.action.ShutdownStepReport
import com.josuetorres.pillowdrop.domain.model.ShutdownSettings
import com.josuetorres.pillowdrop.domain.util.WakeAlarmPolicy
import kotlinx.coroutines.delay

class ShutdownCoordinator(
    private val context: Context,
    private val settingsRepository: SettingsRepository = SettingsRepository(context),
    private val whatsAppCallHandler: WhatsAppCallHandler = WhatsAppCallHandler(context),
    private val backgroundAppCloser: BackgroundAppCloser = BackgroundAppCloser(context)
) {

    companion object {
        // Quick in-process attempts must fit inside the alarm receiver's short wake lock.
        private const val MAX_QUICK_HANGUP_ATTEMPTS = 3
        private const val QUICK_RETRY_STEP_MS = 1_500L
        private const val DELAYED_RETRY_SECONDS = 300L
        const val RETRY_LABEL_PREFIX = "Reintento"
    }

    suspend fun executeRoutine(
        triggerReason: String,
        triggeredByLowBattery: Boolean = false
    ): List<ShutdownStepReport> {
        val settings = settingsRepository.getSettingsSnapshot()
        val timerBefore = settingsRepository.getActiveTimerSnapshot()
        val reports = mutableListOf<ShutdownStepReport>()

        DiagnosticLogStore.log(
            tag = "Coordinator",
            message = "Iniciando rutina nocturna (motivo: $triggerReason).",
            level = LogLevel.INFO
        )

        var callWasPresent = false
        var hangUpFailed = false
        if (settings.hangUpWhatsAppEnabled) {
            callWasPresent = whatsAppCallHandler.getActiveCall() != null
            val callReport = hangUpWithQuickRetries(settings, triggerReason)
            hangUpFailed = !callReport.success
            reports.add(callReport)
        }

        if (settings.nukeAppsEnabled) {
            // Let WhatsApp exit its foreground call service before cleaning background processes
            if (callWasPresent && !hangUpFailed) {
                delay(700L)
            }
            val appsReport = backgroundAppCloser.execute(settings, triggerReason)
            reports.add(appsReport)
        }

        val summary = if (reports.isEmpty()) {
            "Rutina finalizada sin acciones activas."
        } else {
            reports.joinToString(" · ") { it.summary }
        }

        val retryScheduled = hangUpFailed && scheduleDelayedRetryIfAllowed(timerBefore.label, timerBefore.autoStartedFromCall)

        // Optional wake-up alarm after the routine. When a retry is pending the routine will run
        // again, and that run schedules the alarm instead.
        val wakeAlarmAt: Long? = if (!retryScheduled && WakeAlarmPolicy.shouldSchedule(settings, triggeredByLowBattery)) {
            ShutdownScheduler(context, settingsRepository).scheduleWakeAlarm(settings.wakeAlarmDelayMinutes)
        } else {
            null
        }

        if (hangUpFailed) {
            NotificationHelper.triggerGentleWarningVibration(context)
            val extra = if (retryScheduled) {
                " Reintentando en ${DELAYED_RETRY_SECONDS / 60} min."
            } else {
                " No se reintentará más: revisa la llamada."
            }
            NotificationHelper.showSummaryNotification(context, "⚠ No se pudo colgar. $summary$extra", wakeAlarmAt)
            DiagnosticLogStore.log("Coordinator", "Fallo al colgar. $summary$extra", LogLevel.ERROR)
        } else {
            NotificationHelper.showSummaryNotification(context, summary, wakeAlarmAt)
            DiagnosticLogStore.log("Coordinator", "Resumen: $summary", LogLevel.SUCCESS)
        }

        if (!retryScheduled) {
            settingsRepository.clearActiveTimer()
            NotificationHelper.dismissActiveTimerNotification(context)
        }

        return reports
    }

    private suspend fun hangUpWithQuickRetries(
        settings: ShutdownSettings,
        triggerReason: String
    ): ShutdownStepReport {
        var attempt = 1
        var report = whatsAppCallHandler.execute(settings, triggerReason)
        while (!report.success && attempt < MAX_QUICK_HANGUP_ATTEMPTS) {
            delay(QUICK_RETRY_STEP_MS * attempt)
            attempt++
            report = whatsAppCallHandler.execute(settings, "$triggerReason (intento $attempt)")
        }
        return report
    }

    /**
     * Re-arms a single follow-up timer when hanging up failed and a call is still active.
     * A retry that already failed once (label starts with [RETRY_LABEL_PREFIX]) is never re-armed,
     * so a broken hang-up button cannot loop all night.
     */
    private suspend fun scheduleDelayedRetryIfAllowed(
        previousLabel: String,
        autoStartedFromCall: Boolean
    ): Boolean {
        if (previousLabel.startsWith(RETRY_LABEL_PREFIX)) return false
        if (whatsAppCallHandler.getActiveCall() == null) return false

        ShutdownScheduler(context, settingsRepository).scheduleCountdownSeconds(
            durationSeconds = DELAYED_RETRY_SECONDS,
            autoStartedFromCall = autoStartedFromCall,
            label = "$RETRY_LABEL_PREFIX: no se pudo colgar"
        )
        return true
    }
}
