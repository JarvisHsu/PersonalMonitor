package com.personalmonitor.healthtracker.ui.common

import com.personalmonitor.healthtracker.domain.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * 默认测量时间刷新规则（issue #19 第 4 项）。
 *
 * 表单为空时跟随 now；用户填过数值或手动改过时间后固定不动。
 * 这里直接传 now，不依赖 System.currentTimeMillis()。
 */
class MeasurementTimeDefaultsTest {
    private val formTime = 1_000L
    private val now = 2_000L

    @Test
    fun `未编辑时显示当前时间`() {
        assertEquals(now, displayedMeasurementTime(now = now, current = formTime, userEdited = false))
    }

    @Test
    fun `已编辑时保留用户看到的时间`() {
        assertEquals(formTime, displayedMeasurementTime(now = now, current = formTime, userEdited = true))
    }

    @Test
    fun `空表单的默认时间会刷新`() {
        val refreshed = refreshDefaultMeasurementTime(VitalsFormState(measuredAt = formTime), now)

        assertEquals(now, refreshed.measuredAt)
    }

    @Test
    fun `填过数值后默认时间不再刷新`() {
        val edited = VitalsFormState(systolic = "120", measuredAt = formTime)

        assertEquals(formTime, refreshDefaultMeasurementTime(edited, now).measuredAt)
        assertEquals(true, edited.hasUserEdits)
    }

    @Test
    fun `手动改过时间后不再刷新`() {
        val edited = VitalsFormState(measuredAt = formTime, timeManuallySet = true)

        assertEquals(formTime, refreshDefaultMeasurementTime(edited, now).measuredAt)
        assertEquals(true, edited.hasUserEdits)
    }

    @Test
    fun `清空输入后回到未编辑状态`() {
        val cleared = VitalsFormState(measuredAt = formTime)

        assertEquals(false, cleared.hasUserEdits)
        assertEquals(now, refreshDefaultMeasurementTime(cleared, now).measuredAt)
    }

    @Test
    fun `只选了时段不算改过测量时间`() {
        val periodOnly = VitalsFormState(measuredAt = formTime, period = "MORNING")

        assertEquals(false, periodOnly.hasUserEdits)
        assertEquals(now, refreshDefaultMeasurementTime(periodOnly, now).measuredAt)
    }

    @Test
    fun `刷新只改时间不改其他字段`() {
        val blank = VitalsFormState(measuredAt = formTime)
        val refreshed = refreshDefaultMeasurementTime(blank, now)

        assertEquals(blank.copy(measuredAt = now), refreshed)
        assertEquals(TimeUtils.formatFull(now), TimeUtils.formatFull(refreshed.measuredAt))
    }

    @Test
    fun `填过数值后跨天默认时间回到当前时间`() {
        val yesterday = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 12, 22, 23, 50))
        val today = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 12, 23, 8, 35))
        val edited = VitalsFormState(systolic = "120", measuredAt = yesterday)

        assertEquals(today, refreshDefaultMeasurementTime(edited, today).measuredAt)
    }

    @Test
    fun `手动选过的时间跨天保持不变`() {
        val yesterday = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 12, 22, 21, 0))
        val today = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 12, 23, 8, 35))
        val manual = VitalsFormState(measuredAt = yesterday, timeManuallySet = true)

        assertEquals(yesterday, refreshDefaultMeasurementTime(manual, today).measuredAt)
    }
}
