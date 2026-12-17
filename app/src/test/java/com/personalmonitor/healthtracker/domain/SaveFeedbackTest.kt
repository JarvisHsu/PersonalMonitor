package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * 保存提示的日期口径。
 *
 * 当天只写「时:分」，补录到别的日期必须带「月-日」；跨月、跨年都不能丢掉日期，
 * 否则用户看不出记录到底落在哪一天。
 */
class SaveFeedbackTest {
    private fun millisOf(dateTime: LocalDateTime): Long = TimeUtils.toEpochMillis(dateTime)

    @Test
    fun `当天保存只显示时刻`() {
        val now = millisOf(LocalDateTime.of(2026, 12, 13, 22, 0))
        val measuredAt = millisOf(LocalDateTime.of(2026, 12, 13, 21, 0))

        assertEquals(
            "已保存 21:00 · 体重 72.5",
            SaveFeedback.message(measuredAt, now, "体重 72.5"),
        )
    }

    @Test
    fun `补录昨天时提示带月日`() {
        val now = millisOf(LocalDateTime.of(2026, 12, 13, 22, 0))
        val measuredAt = millisOf(LocalDateTime.of(2026, 12, 12, 21, 0))

        assertEquals(
            "已保存 12-12 21:00 · 体重 72.5",
            SaveFeedback.message(measuredAt, now, "体重 72.5"),
        )
    }

    @Test
    fun `补录跨月记录时日期跨月正确`() {
        val now = millisOf(LocalDateTime.of(2026, 7, 1, 9, 0))
        val measuredAt = millisOf(LocalDateTime.of(2026, 6, 30, 21, 0))

        assertEquals(
            "已保存 06-30 21:00 · 高压 120 · 低压 80",
            SaveFeedback.message(measuredAt, now, "高压 120 · 低压 80"),
        )
    }

    @Test
    fun `补录跨年记录时仍显示月日`() {
        val now = millisOf(LocalDateTime.of(2026, 1, 1, 9, 0))
        val measuredAt = millisOf(LocalDateTime.of(2025, 12, 31, 21, 0))

        assertEquals(
            "已保存 12-31 21:00 · 脉搏 70",
            SaveFeedback.message(measuredAt, now, "脉搏 70"),
        )
    }

    @Test
    fun `指标摘要原样拼在提示后面`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 0))
        val measuredAt = millisOf(LocalDateTime.of(2026, 6, 15, 9, 5))

        assertEquals(
            "已保存 09:05 · 高压 120 · 低压 80 · 脉搏 70 · 体重 70 kg",
            SaveFeedback.message(measuredAt, now, "高压 120 · 低压 80 · 脉搏 70 · 体重 70 kg"),
        )
    }

    @Test
    fun `日期判断只看日历日不看时刻`() {
        val measuredAt = millisOf(LocalDateTime.of(2026, 12, 12, 21, 0))
        val sameDay = millisOf(LocalDateTime.of(2026, 12, 12, 23, 59))
        val nextDay = millisOf(LocalDateTime.of(2026, 12, 13, 0, 1))

        assertEquals("已保存 21:00 · 体重 70 kg", SaveFeedback.message(measuredAt, sameDay, "体重 70 kg"))
        assertEquals("已保存 12-12 21:00 · 体重 70 kg", SaveFeedback.message(measuredAt, nextDay, "体重 70 kg"))
    }
}
