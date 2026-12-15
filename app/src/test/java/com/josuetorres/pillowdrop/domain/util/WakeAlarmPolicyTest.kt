package com.josuetorres.pillowdrop.domain.util

import com.josuetorres.pillowdrop.domain.model.ShutdownSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeAlarmPolicyTest {

    @Test
    fun `is off by default`() {
        assertFalse(WakeAlarmPolicy.shouldSchedule(ShutdownSettings(), triggeredByLowBattery = true))
        assertFalse(WakeAlarmPolicy.shouldSchedule(ShutdownSettings(), triggeredByLowBattery = false))
    }

    @Test
    fun `rings after any trigger when enabled`() {
        val settings = ShutdownSettings(wakeAlarmEnabled = true)
        assertTrue(WakeAlarmPolicy.shouldSchedule(settings, triggeredByLowBattery = false))
        assertTrue(WakeAlarmPolicy.shouldSchedule(settings, triggeredByLowBattery = true))
    }

    @Test
    fun `low battery only mode ignores timer triggers`() {
        val settings = ShutdownSettings(wakeAlarmEnabled = true, wakeAlarmOnlyOnLowBattery = true)
        assertFalse(WakeAlarmPolicy.shouldSchedule(settings, triggeredByLowBattery = false))
        assertTrue(WakeAlarmPolicy.shouldSchedule(settings, triggeredByLowBattery = true))
    }

    @Test
    fun `trigger time respects the delay and a minimum lead`() {
        val now = 1_000_000L
        assertEquals(now + WakeAlarmPolicy.MIN_LEAD_MS, WakeAlarmPolicy.triggerAtMillis(now, 0))
        assertEquals(now + WakeAlarmPolicy.MIN_LEAD_MS, WakeAlarmPolicy.triggerAtMillis(now, -5))
        assertEquals(now + 15 * 60_000L, WakeAlarmPolicy.triggerAtMillis(now, 15))
    }
}
