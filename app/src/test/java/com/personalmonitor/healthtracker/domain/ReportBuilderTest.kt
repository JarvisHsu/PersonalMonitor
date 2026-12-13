package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * 报告数据装配的聚合口径测试。
 *
 * 导出报告里的趋势图与「趋势」页共用 [DailyAggregator]：同一天「早上量血压、晚上称体重」
 * 这种拆开记录的数据，图表的按天数据里也必须同时有血压和体重，否则报告里的体重折线会缺天。
 */
class ReportBuilderTest {
    private val profile = ProfileEntity(name = "Tester", heightCm = 170.0)
    private val rangeStart = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 3, 1, 0, 0))
    private val rangeEnd = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 3, 28, 23, 59))

    private fun at(
        day: Int,
        hour: Int,
        minute: Int = 0,
    ): Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 3, day, hour, minute))

    private fun record(
        measuredAt: Long,
        systolic: Int? = null,
        diastolic: Int? = null,
        pulse: Int? = null,
        weightKg: Double? = null,
    ): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            createdAt = measuredAt,
        )

    private fun report(
        start: LocalDateTime,
        end: LocalDateTime,
        records: List<VitalsRecordEntity> = emptyList(),
    ): ReportData =
        ReportBuilder.build(
            profile = profile,
            records = records,
            startMillis = TimeUtils.toEpochMillis(start),
            endMillis = TimeUtils.toEpochMillis(end),
            now = TimeUtils.toEpochMillis(end),
        )

    @Test
    fun `跨月区间按含首尾自然日算 7 天`() {
        val report =
            report(
                start = LocalDateTime.of(2026, 1, 28, 0, 0),
                end = LocalDateTime.of(2026, 2, 3, 23, 59),
            )

        assertEquals(7, report.daySpan)
        assertEquals(0, report.dayCount)
    }

    @Test
    fun `跨年区间按含首尾自然日算 7 天`() {
        val report =
            report(
                start = LocalDateTime.of(2025, 12, 29, 0, 0),
                end = LocalDateTime.of(2026, 1, 4, 23, 59),
            )

        assertEquals(7, report.daySpan)
    }

    @Test
    fun `单日区间包含开始与结束同一天时算 1 天`() {
        val fullDay =
            report(
                start = LocalDateTime.of(2026, 6, 15, 0, 0),
                end = LocalDateTime.of(2026, 6, 15, 23, 59),
            )
        val sameInstant =
            report(
                start = LocalDateTime.of(2026, 6, 15, 12, 0),
                end = LocalDateTime.of(2026, 6, 15, 12, 0),
            )

        assertEquals(1, fullDay.daySpan)
        assertEquals(1, sameInstant.daySpan)
    }

    @Test
    fun `近 7 天里只有 6 天有记录时区间天数仍是 7`() {
        // 12-08 ~ 12-13 每天一条，12-07 空着：区间天数 7，有记录天数 6。
        val records =
            (8..13).map { day ->
                record(
                    TimeUtils.toEpochMillis(LocalDateTime.of(2026, 12, day, 8, 0)),
                    systolic = 120,
                    diastolic = 80,
                    pulse = 70,
                    weightKg = 70.0,
                )
            }
        val report =
            report(
                start = LocalDateTime.of(2026, 12, 7, 0, 0),
                end = LocalDateTime.of(2026, 12, 13, 23, 59),
                records = records,
            )

        assertEquals(6, report.recordCount)
        assertEquals(6, report.dayGroups.size)
        assertEquals(6, report.dayCount)
        assertEquals(7, report.daySpan)
    }

    @Test
    fun `报告图表的按天数据保留只有体重的记录`() {
        val records =
            listOf(
                record(at(10, 8), systolic = 126, diastolic = 84, pulse = 72),
                record(at(10, 20), weightKg = 70.2),
                record(at(11, 20), weightKg = 70.4),
            )

        val report =
            ReportBuilder.build(
                profile = profile,
                records = records,
                startMillis = rangeStart,
                endMillis = rangeEnd,
                now = rangeEnd,
            )

        assertEquals(2, report.chartRows.size)
        assertEquals(listOf(70.2, 70.4), report.chartRows.map { it.weightKg })
        assertEquals(126, report.chartRows.first().systolic)
        // 明细表仍逐条展示原始记录，不受按天聚合影响。
        assertEquals(3, report.rows.size)
    }
}
