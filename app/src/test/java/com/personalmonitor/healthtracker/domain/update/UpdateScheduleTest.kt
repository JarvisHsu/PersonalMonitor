package com.personalmonitor.healthtracker.domain.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 启动自动检查的每日节流。 */
class UpdateScheduleTest {
    @Test
    fun `从未检查过时应该检查`() {
        assertTrue(UpdateSchedule.isCheckDue(0L, NOW))
    }

    @Test
    fun `不足 24 小时不检查`() {
        assertFalse(UpdateSchedule.isCheckDue(NOW - UpdateSchedule.CHECK_INTERVAL_MILLIS + 1, NOW))
    }

    @Test
    fun `满 24 小时再次检查`() {
        assertTrue(UpdateSchedule.isCheckDue(NOW - UpdateSchedule.CHECK_INTERVAL_MILLIS, NOW))
    }

    @Test
    fun `设备时间被往回调仍允许检查`() {
        assertTrue(UpdateSchedule.isCheckDue(NOW + 60_000L, NOW))
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
