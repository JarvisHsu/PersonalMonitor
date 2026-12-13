package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.domain.llm.LlmResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

/**
 * [LlmResponseParser.parseDateTime] 的细粒度用例：提示词规则 3（缺时刻补 08:00）、
 * 规则 9（今天/昨天/前天）、规则 10（时段映射）、纯时刻，以及非法输入兜底。
 *
 * now 固定为 2026-03-05 10:30；期望值都用 [TimeUtils.toEpochMillis] 由 [LocalDateTime] 构造，
 * 不写死某个时区下的 epoch，跑测机器的默认时区不影响结果。
 */
class LlmDateTimeParsingTest {
    // ---- 绝对格式不回退 ----

    @Test
    fun `带时区偏移的 ISO 时间按绝对时刻解析`() {
        assertEquals(
            Instant.parse("2026-03-04T00:00:00Z").toEpochMilli(),
            parse("2026-03-04T08:00:00+08:00"),
        )
        assertEquals(
            Instant.parse("2026-03-04T08:00:00Z").toEpochMilli(),
            parse("2026-03-04T08:00:00Z"),
        )
    }

    @Test
    fun `本地绝对格式保持不变`() {
        assertEquals(at(2026, 3, 4, 8, 5), parse("2026-03-04T08:05"))
        assertEquals(at(2026, 3, 4, 8, 5), parse("2026-03-04 08:05"))
        assertEquals(at(2026, 3, 4, 8, 5), parse("2026/03/04 08:05"))
        assertEquals(at(2026, 3, 4, 8, 5), parse("2026.03.04 08:05"))
        assertEquals(at(2026, 3, 4, 8, 5, 30), parse("2026-03-04 08:05:30"))
    }

    @Test
    fun `绝对日期只有日期时补 08 点`() {
        assertEquals(at(2026, 3, 4, 8, 0), parse("2026-03-04"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("2026/03/04"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("20260304"))
    }

    // ---- 规则 9：相对日期 ----

    @Test
    fun `今天 昨天 前天 大前天按固定 now 换算`() {
        assertEquals(at(2026, 3, 5, 8, 0), parse("今天"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("昨天"))
        assertEquals(at(2026, 3, 3, 8, 0), parse("前天"))
        assertEquals(at(2026, 3, 2, 8, 0), parse("大前天"))
    }

    @Test
    fun `相对日期带时刻时保留时刻`() {
        assertEquals(at(2026, 3, 5, 8, 30), parse("今天 08:30"))
        assertEquals(at(2026, 3, 4, 21, 0), parse("昨天 21:00"))
        assertEquals(at(2026, 3, 3, 8, 0), parse("前天 08:00"))
    }

    // ---- 规则 10：时段映射 ----

    @Test
    fun `规则 10 的时段词映射到固定时刻`() {
        assertEquals(at(2026, 3, 5, 7, 0), parse("睡醒"))
        assertEquals(at(2026, 3, 5, 8, 0), parse("早上"))
        assertEquals(at(2026, 3, 5, 10, 0), parse("上午"))
        assertEquals(at(2026, 3, 5, 13, 0), parse("午饭后"))
        assertEquals(at(2026, 3, 5, 15, 0), parse("下午"))
        assertEquals(at(2026, 3, 5, 19, 0), parse("晚饭后"))
        assertEquals(at(2026, 3, 5, 22, 0), parse("睡前"))
    }

    @Test
    fun `相对日期叠加时段词`() {
        assertEquals(at(2026, 3, 5, 8, 0), parse("今天早上"))
        assertEquals(at(2026, 3, 4, 20, 0), parse("昨天晚上"))
    }

    @Test
    fun `显式小时按下午或晚上换算成 24 小时制`() {
        assertEquals(at(2026, 3, 5, 15, 0), parse("今天下午 3 点"))
        assertEquals(at(2026, 3, 4, 21, 0), parse("昨天晚上 9 点"))
        assertEquals(at(2026, 3, 5, 7, 30), parse("今天早上 7 点半"))
        assertEquals(at(2026, 3, 5, 15, 15), parse("今天下午 3 点 15 分"))
        // 已经是 24 小时制的小时不重复加 12
        assertEquals(at(2026, 3, 5, 15, 0), parse("今天下午 15 点"))
    }

    // ---- 纯时刻 ----

    @Test
    fun `纯时刻使用 now 当天`() {
        assertEquals(at(2026, 3, 5, 8, 30), parse("08:30"))
        assertEquals(at(2026, 3, 5, 8, 30), parse("8点30分"))
        assertEquals(at(2026, 3, 5, 8, 0), parse("8点"))
        assertEquals(at(2026, 3, 5, 8, 30), parse("8点半"))
        assertEquals(at(2026, 3, 5, 15, 30), parse("下午 3:30"))
    }

    // ---- 中文与短日期 ----

    @Test
    fun `中文与短日期只有日期时补 08 点`() {
        assertEquals(at(2026, 3, 4, 8, 0), parse("3月4日"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("3月4"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("03-04"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("3/4"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("2026年3月4日"))
    }

    @Test
    fun `中文日期带时刻时保留时刻`() {
        assertEquals(at(2026, 3, 4, 8, 0), parse("3月4日 08:00"))
        assertEquals(at(2025, 12, 31, 22, 30), parse("2025年12月31日 22:30"))
        assertEquals(at(2026, 3, 4, 8, 0), parse("3/4 08:00"))
        assertEquals(at(2026, 3, 4, 15, 0), parse("3月4日下午3点"))
    }

    // ---- 非法输入 ----

    @Test
    fun `非法日期返回 null 不抛异常`() {
        assertNull(parse("2月30日"))
        assertNull(parse("2月0日"))
        assertNull(parse("13月4日"))
        assertNull(parse("2026-02-30"))
        assertNull(parse("2026-02-30T08:00"))
        assertNull(parse("2026-13-04"))
        // 日期非法时不能退化成「今天 + 时刻」
        assertNull(parse("2月30日 08:00"))
    }

    @Test
    fun `非法时刻返回 null 不抛异常`() {
        assertNull(parse("25:99"))
        assertNull(parse("24:00"))
        assertNull(parse("8点70分"))
        assertNull(parse("今天 25:99"))
    }

    @Test
    fun `空白输入与无时间信息返回 null`() {
        assertNull(parse(null))
        assertNull(parse(""))
        assertNull(parse("   "))
        assertNull(parse("下周"))
        assertNull(parse("共 3 条"))
    }

    // ---- 工具 ----

    private fun parse(raw: String?): Long? = LlmResponseParser.parseDateTime(raw, fixedNow)

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
    ): Long {
        val dateTime = LocalDateTime.of(year, month, day, hour, minute, second)
        return TimeUtils.toEpochMillis(dateTime)
    }

    private companion object {
        /** 固定「现在」：2026-03-05 10:30 本地时间。 */
        val fixedNow: Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 3, 5, 10, 30))
    }
}
