package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * 相对日期用词的唯一口径。
 *
 * issue #19 第 5 项要求历史分组与时间选择器用同一套词；这里锁住 0/1/2/3/10 天与
 * 超过 31 天退化具体日期的边界，UI 两个入口都从 [RelativeDayLabel] 取词。
 */
class RelativeDayLabelTest {
    private val now = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))

    private fun daysAgo(
        days: Long,
        hour: Int = 9,
        minute: Int = 5,
    ): Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, hour, minute).minusDays(days))

    @Test
    fun `零到三天用中文词`() {
        assertEquals("今天", RelativeDayLabel.dayLabel(0))
        assertEquals("昨天", RelativeDayLabel.dayLabel(1))
        assertEquals("前天", RelativeDayLabel.dayLabel(2))
        assertEquals("大前天", RelativeDayLabel.dayLabel(3))
    }

    @Test
    fun `四天及以上用 N 天前`() {
        assertEquals("4 天前", RelativeDayLabel.dayLabel(4))
        assertEquals("10 天前", RelativeDayLabel.dayLabel(10))
        assertEquals("30 天前", RelativeDayLabel.dayLabel(30))
    }

    @Test
    fun `分组标题覆盖零到十天`() {
        assertEquals("今天", RelativeDayLabel.dateLabel(daysAgo(0), now))
        assertEquals("昨天", RelativeDayLabel.dateLabel(daysAgo(1), now))
        assertEquals("前天", RelativeDayLabel.dateLabel(daysAgo(2), now))
        assertEquals("大前天", RelativeDayLabel.dateLabel(daysAgo(3), now))
        assertEquals("10 天前", RelativeDayLabel.dateLabel(daysAgo(10), now))
    }

    @Test
    fun `三十一天及以上退化成具体日期`() {
        assertEquals("30 天前", RelativeDayLabel.dateLabel(daysAgo(30), now))
        assertEquals("2026-05-15", RelativeDayLabel.dateLabel(daysAgo(31), now))
    }

    @Test
    fun `带时刻的标签与分组标题同一套词`() {
        assertEquals("今天 09:05", RelativeDayLabel.dateTimeLabel(daysAgo(0), now))
        assertEquals("昨天 09:05", RelativeDayLabel.dateTimeLabel(daysAgo(1), now))
        assertEquals("前天 09:05", RelativeDayLabel.dateTimeLabel(daysAgo(2), now))
        assertEquals("大前天 09:05", RelativeDayLabel.dateTimeLabel(daysAgo(3), now))
        assertEquals("10 天前 09:05", RelativeDayLabel.dateTimeLabel(daysAgo(10), now))
        assertEquals("2026-05-15 09:05", RelativeDayLabel.dateTimeLabel(daysAgo(31), now))
    }

    @Test
    fun `未来日期不写成今天而显示具体日期`() {
        assertEquals("2026-06-16", RelativeDayLabel.dateLabel(daysAgo(-1), now))
    }
}
