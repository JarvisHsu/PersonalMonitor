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
