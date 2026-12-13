package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 时间工具的格式化、换算与跨天边界测试。
 *
 * 实现全部基于系统默认时区（`ZoneId.systemDefault()`），所以测试里不写死某个时区下的 epoch 数值，
 * 而是先用 [TimeUtils.toEpochMillis] 把确定的 [LocalDateTime] 转成毫秒，再断言格式化结果；
 * 这样期望值与跑测机器的默认时区无关。构造用的日期都避开夏令时切换点。
 */
class TimeUtilsTest {
    private val fixed = LocalDateTime.of(2026, 6, 15, 9, 5, 47)

    private fun millisOf(dateTime: LocalDateTime): Long = TimeUtils.toEpochMillis(dateTime)

    // ---- 格式化（注意 fixed 带 47 秒，用来验证秒不参与输出）----

    @Test
    fun `formatFull 输出年月日与时分`() {
        assertEquals("2026-06-15 09:05", TimeUtils.formatFull(millisOf(fixed)))
    }

    @Test
    fun `formatDate 只输出日期`() {
        assertEquals("2026-06-15", TimeUtils.formatDate(millisOf(fixed)))
    }

    @Test
    fun `formatTime 只输出时分`() {
        assertEquals("09:05", TimeUtils.formatTime(millisOf(fixed)))
    }

    @Test
    fun `formatMonthDay 输出两位月份与日期`() {
        assertEquals("06-15", TimeUtils.formatMonthDay(millisOf(fixed)))
    }

    @Test
    fun `formatMonthDay 对个位数月日补零`() {
        assertEquals("01-05", TimeUtils.formatMonthDay(millisOf(LocalDateTime.of(2026, 1, 5, 8, 0))))
    }

    // ---- 毫秒与 LocalDateTime 互转 ----

    @Test
    fun `毫秒转 LocalDateTime 再转回毫秒不改变时刻`() {
        assertEquals(fixed, TimeUtils.toLocalDateTime(TimeUtils.toEpochMillis(fixed)))
    }

    @Test
    fun `LocalDateTime 转毫秒再转回不改变数值`() {
        val millis = millisOf(fixed)
        assertEquals(millis, TimeUtils.toEpochMillis(TimeUtils.toLocalDateTime(millis)))
    }

    // ---- 跨天边界 ----

    @Test
    fun `零点属于新的一天`() {
        val start = TimeUtils.startOfDay(LocalDate.of(2026, 6, 15))
        assertEquals("2026-06-15 00:00", TimeUtils.formatFull(start))
    }

    @Test
    fun `零点前一毫秒仍属于前一天`() {
        val start = TimeUtils.startOfDay(LocalDate.of(2026, 6, 15))
        assertEquals("2026-06-14 23:59", TimeUtils.formatFull(start - 1))
    }

    @Test
    fun `当天零点早于当天任意时刻`() {
        val start = TimeUtils.startOfDay(LocalDate.of(2026, 6, 15))
        assertTrue(start < millisOf(fixed))
    }

    // ---- daysAgoStart ----

    @Test
    fun `daysAgoStart 1 是今天零点`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 30))
        assertEquals("2026-06-15 00:00", TimeUtils.formatFull(TimeUtils.daysAgoStart(1, now)))
    }

    @Test
    fun `daysAgoStart 7 覆盖含今天共七天`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 30))
        assertEquals("2026-06-09 00:00", TimeUtils.formatFull(TimeUtils.daysAgoStart(7, now)))
    }

    @Test
    fun `daysAgoStart 不受同一天内时刻影响`() {
        val early = millisOf(LocalDateTime.of(2026, 6, 15, 0, 0, 1))
        val late = millisOf(LocalDateTime.of(2026, 6, 15, 23, 59))
        assertEquals(TimeUtils.daysAgoStart(1, early), TimeUtils.daysAgoStart(1, late))
    }

    @Test
    fun `daysAgoStart 传 0 或负数按今天处理`() {
        // 回归：曾经用 days - 1，传 0 会变成「加一天」，返回未来时间
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 30))
        val today = TimeUtils.daysAgoStart(1, now)
        assertEquals(today, TimeUtils.daysAgoStart(0, now))
        assertEquals(today, TimeUtils.daysAgoStart(-3, now))
    }

    // ---- combineDaysAgo ----

    @Test
    fun `combineDaysAgo 0 使用今天日期`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 30))
        assertEquals("2026-06-15 09:30", TimeUtils.formatFull(TimeUtils.combineDaysAgo(0, 9, 30, now)))
    }

    @Test
    fun `combineDaysAgo 2 回退两天`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 30))
        assertEquals("2026-06-13 09:30", TimeUtils.formatFull(TimeUtils.combineDaysAgo(2, 9, 30, now)))
    }

    // ---- daysAgoOf ----

    @Test
    fun `daysAgoOf 当天为 0`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 0))
        assertEquals(0, TimeUtils.daysAgoOf(millisOf(LocalDateTime.of(2026, 6, 15, 0, 0)), now))
    }

    @Test
    fun `daysAgoOf 跨天按自然日计算`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 0, 0, 1))
        assertEquals(1, TimeUtils.daysAgoOf(millisOf(LocalDateTime.of(2026, 6, 14, 23, 59)), now))
    }

    @Test
    fun `daysAgoOf 七天前为 7`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 0))
        assertEquals(7, TimeUtils.daysAgoOf(millisOf(LocalDateTime.of(2026, 6, 8, 23, 59)), now))
    }

    @Test
    fun `daysAgoOf 未来日期得到负数`() {
        val now = millisOf(LocalDateTime.of(2026, 6, 15, 10, 0))
        assertEquals(-1, TimeUtils.daysAgoOf(millisOf(LocalDateTime.of(2026, 6, 16, 0, 0)), now))
    }

    // ---- 时分拆解与当前时间 ----

    @Test
    fun `hourOf 与 minuteOf 拆出时分`() {
        val millis = millisOf(LocalDateTime.of(2026, 6, 15, 9, 5))
        assertEquals(9, TimeUtils.hourOf(millis))
        assertEquals(5, TimeUtils.minuteOf(millis))
    }

    @Test
    fun `now 返回当前时刻`() {
        val before = System.currentTimeMillis()
        val now = TimeUtils.now()
        val after = System.currentTimeMillis()
        assertTrue(now in before..after)
    }
}
