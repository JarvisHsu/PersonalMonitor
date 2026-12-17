package com.personalmonitor.healthtracker.ui.common

import com.personalmonitor.healthtracker.domain.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * 列表里「今天 / 昨天 / 前天 / 大前天 / N 天前 / 具体日期」的换算规则。
 *
 * 用词已统一到 [com.personalmonitor.healthtracker.domain.RelativeDayLabel]（issue #19 第 5 项），
 * 这里锁住 UI 两个入口的包装函数，1 天与 31 天的分界同样不能错。
 */
class DateTimePickerTest {
    private val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 30))

    private fun millisOf(dateTime: LocalDateTime): Long = TimeUtils.toEpochMillis(dateTime)

    private fun daysAgo(
        days: Long,
        hour: Int = 9,
        minute: Int = 5,
    ): Long = millisOf(LocalDateTime.of(2026, 6, 15, hour, minute).minusDays(days))

    // ---- compactDate：带时刻 ----

    @Test
    fun `今天显示为今天加时刻`() {
        assertEquals("今天 09:05", compactDate(daysAgo(0), now))
    }

    @Test
    fun `昨天显示为昨天加时刻`() {
        assertEquals("昨天 09:05", compactDate(daysAgo(1), now))
    }

    @Test
    fun `前天与大前天用中文词加时刻`() {
        assertEquals("前天 09:05", compactDate(daysAgo(2), now))
        assertEquals("大前天 09:05", compactDate(daysAgo(3), now))
    }

    @Test
    fun `四到三十天显示 N 天前`() {
        assertEquals("4 天前 09:05", compactDate(daysAgo(4), now))
        assertEquals("30 天前 09:05", compactDate(daysAgo(30), now))
    }

    @Test
    fun `超过三十天显示完整日期`() {
        assertEquals("2026-05-15 09:05", compactDate(daysAgo(31), now))
    }

    @Test
    fun `同一天不同时刻都算今天`() {
        assertEquals("今天 00:00", compactDate(daysAgo(0, hour = 0, minute = 0), now))
        assertEquals("今天 23:59", compactDate(daysAgo(0, hour = 23, minute = 59), now))
    }

    // ---- groupDateTitle：只有日期 ----

    @Test
    fun `分组标题今天昨天前天大前天与 N 天前`() {
        assertEquals("今天", groupDateTitle(daysAgo(0), now))
        assertEquals("昨天", groupDateTitle(daysAgo(1), now))
        assertEquals("前天", groupDateTitle(daysAgo(2), now))
        assertEquals("大前天", groupDateTitle(daysAgo(3), now))
        assertEquals("10 天前", groupDateTitle(daysAgo(10), now))
        assertEquals("30 天前", groupDateTitle(daysAgo(30), now))
    }

    @Test
    fun `分组标题超过三十天用日期`() {
        assertEquals("2026-05-15", groupDateTitle(daysAgo(31), now))
    }

    @Test
    fun `分组标题不含时刻`() {
        assertEquals("今天", groupDateTitle(daysAgo(0, hour = 6, minute = 1), now))
        assertEquals("今天", groupDateTitle(daysAgo(0, hour = 22, minute = 58), now))
    }
}
