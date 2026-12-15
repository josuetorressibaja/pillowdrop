package com.josuetorres.pillowdrop.domain.util

import com.josuetorres.pillowdrop.domain.model.ShutdownSettings

/**
 * Pure decision logic for the optional wake-up alarm that rings after the shutdown routine.
 */
object WakeAlarmPolicy {

    /** Even with "right after the routine", the alarm is armed a moment in the future. */
    const val MIN_LEAD_MS = 2_000L

    fun shouldSchedule(settings: ShutdownSettings, triggeredByLowBattery: Boolean): Boolean =
        settings.wakeAlarmEnabled &&
            (!settings.wakeAlarmOnlyOnLowBattery || triggeredByLowBattery)

    fun triggerAtMillis(nowMillis: Long, delayMinutes: Int): Long {
        val delayMs = delayMinutes.coerceAtLeast(0) * 60_000L
        return nowMillis + maxOf(delayMs, MIN_LEAD_MS)
    }
}
