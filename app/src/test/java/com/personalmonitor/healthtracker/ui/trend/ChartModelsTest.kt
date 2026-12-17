package com.personalmonitor.healthtracker.ui.trend

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.ChartLabelLayout
import com.personalmonitor.healthtracker.domain.DailyAggregator
import com.personalmonitor.healthtracker.domain.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 「全部指标」小多图的数据装配测试。
 *
 * 回归背景：聚合的「代表记录」曾只按收缩压挑选，同一天里另外记录的体重 / 脉搏会整条消失，
 * 于是横屏全屏的趋势图只剩高压、低压、脉搏三列。这里锁住三条语义：
 * 1. 只要某个桶里有体重（哪怕当天也有血压记录），体重序列就必须有对应的点；
 * 2. 脉搏序列的点值来自原始读数，不能被压成同一常量；
 * 3. 每个序列的点数等于「有该指标数据的桶数」。
 */
class ChartModelsTest {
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

    private fun ChartBundle.pointsOf(name: String) = series.first { it.name == name }.points

    @Test
    fun `全部指标下只有体重的日子也生成体重点`() {
        // 3-10 早上量血压、晚上只称体重；3-11 只称体重；3-12 一条记录同时有血压和体重。
        val records =
            listOf(
                record(at(10, 8), systolic = 126, diastolic = 84, pulse = 72),
                record(at(10, 20), weightKg = 70.2),
                record(at(11, 20), weightKg = 70.4),
                record(at(12, 8), systolic = 121, diastolic = 79, pulse = 69, weightKg = 70.0),
            )

        val bundle = buildChartBundle(ChartMetric.ALL, DailyAggregator.aggregate(records))

        val weight = bundle.pointsOf("体重")
        assertEquals(3, weight.size)
        assertEquals(listOf(70.2, 70.4, 70.0), weight.map { it.value })
    }

    @Test
    fun `各序列点数等于有该指标数据的桶数`() {
        val records =
            listOf(
                record(at(10, 8), systolic = 126, diastolic = 84, pulse = 72),
                record(at(10, 20), weightKg = 70.2),
                record(at(11, 20), weightKg = 70.4),
                record(at(12, 8), systolic = 121, diastolic = 79, pulse = 69, weightKg = 70.0),
                record(at(13, 8), pulse = 75),
            )

        val samples = DailyAggregator.aggregate(records)
        val bundle = buildChartBundle(ChartMetric.ALL, samples)

        assertEquals(4, samples.size)
        assertEquals(2, bundle.pointsOf("高压").size)
        assertEquals(2, bundle.pointsOf("低压").size)
        assertEquals(3, bundle.pointsOf("脉搏").size)
        assertEquals(3, bundle.pointsOf("体重").size)
        assertEquals(4, bundle.timePointCount)
    }

    @Test
    fun `脉搏序列保留每天的原始读数而不是同一常量`() {
        val records =
            listOf(
                record(at(10, 8), systolic = 126, diastolic = 84, pulse = 67),
                record(at(11, 8), systolic = 121, diastolic = 79, pulse = 74),
                record(at(12, 8), systolic = 133, diastolic = 88, pulse = 82),
            )

        val pulse = buildChartBundle(ChartMetric.ALL, DailyAggregator.aggregate(records)).pointsOf("脉搏")

        assertEquals(listOf(67.0, 74.0, 82.0), pulse.map { it.value })
        assertNotEquals(1, pulse.map { it.value }.distinct().size)
        assertTrue(pulse.map { it.value }.max() - pulse.map { it.value }.min() > 1.0)
    }

    @Test
    fun `单一指标时只有体重的记录仍能画出趋势`() {
        val records =
            listOf(
                record(at(10, 20), weightKg = 70.2),
                record(at(11, 20), weightKg = 70.4),
            )

        val bundle = buildChartBundle(ChartMetric.WEIGHT, DailyAggregator.aggregate(records))

        assertEquals(2, bundle.pointsOf("体重").size)
        assertEquals(2, bundle.totalPoints)
    }

    @Test
    fun `按周聚合时体重序列不会丢桶`() {
        // 2026-03-09 是周一、3-15 是周日；3-16 进入下一周。
        val records =
            listOf(
                record(at(10, 8), systolic = 126, diastolic = 84),
                record(at(10, 20), weightKg = 70.2),
                record(at(17, 8), weightKg = 70.0),
            )

        val samples = DailyAggregator.aggregate(records, DailyAggregator.Grouping.WEEK)
        val bundle = buildChartBundle(ChartMetric.ALL, samples)

        assertEquals(2, samples.size)
        assertEquals(listOf(70.2, 70.0), bundle.pointsOf("体重").map { it.value })
    }

    @Test
    fun `聚合视图带等距横轴，标签取桶归属日期`() {
        // 相邻两天：一条测在深夜、一条测在零点后十分钟，真实时刻只差 20 分钟
        val late = record(at(10, 23, 50), systolic = 130, diastolic = 85)
        val early = record(at(11, 0, 10), systolic = 120, diastolic = 78)
        val samples = DailyAggregator.aggregate(listOf(late, early), DailyAggregator.Grouping.DAY)

        val bundle =
            buildChartBundle(
                ChartMetric.SYSTOLIC,
                samples,
                bucket = DailyAggregator.Grouping.DAY,
            )

        val axis = bundle.xAxis
        assertTrue("聚合视图应带等距横轴", axis != null)
        assertEquals(samples.map { it.measuredAt }, axis!!.times)
        assertEquals(listOf("03-10", "03-11"), axis.labels)
        // 两个桶固定占横轴两端（0 和 1），与代表时刻只差 20 分钟无关
        assertEquals(0.0f, ChartLabelLayout.evenXRatio(0, axis.times.size), 0f)
        assertEquals(1.0f, ChartLabelLayout.evenXRatio(1, axis.times.size), 0f)
    }

    @Test
    fun `原始视图不带等距横轴`() {
        val records = listOf(record(at(10, 8), systolic = 126), record(at(11, 8), systolic = 120))

        val raw = buildChartBundle(ChartMetric.SYSTOLIC, records)

        assertTrue(raw.xAxis == null)
    }
}
