package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 区间统计的边界测试。
 *
 * [StatsCalculator.of] 只负责统计传入的值：空列表没有结果，0.0 是有效测量值；
 * 记录里没填写的指标由调用方（ReportBuilder 的 mapNotNull）剔除，不参与数量与均值。
 */
class StatsCalculatorTest {
    @Test
    fun `空列表没有统计结果`() {
        assertNull(StatsCalculator.of(emptyList()))
    }

    @Test
    fun `单值区间的最值与均值都等于该值`() {
        val stats = StatsCalculator.of(listOf(72.0))!!
        assertEquals(1, stats.count)
        assertEquals(72.0, stats.average, 1.0E-9)
        assertEquals(72.0, stats.min, 1.0E-9)
        assertEquals(72.0, stats.max, 1.0E-9)
    }

    @Test
    fun `数量与极值取自全部值`() {
        val stats = StatsCalculator.of(listOf(120.0, 130.0, 110.0))!!
        assertEquals(3, stats.count)
        assertEquals(110.0, stats.min, 1.0E-9)
        assertEquals(130.0, stats.max, 1.0E-9)
        assertEquals(120.0, stats.average, 1.0E-9)
    }

    @Test
    fun `平均值不做取整`() {
        val stats = StatsCalculator.of(listOf(1.0, 2.0, 2.0))!!
        assertEquals(5.0 / 3.0, stats.average, 1.0E-12)
    }

    @Test
    fun `负数与小数同样参与统计`() {
        val stats = StatsCalculator.of(listOf(-2.5, 0.5, -1.0))!!
        assertEquals(3, stats.count)
        assertEquals(-2.5, stats.min, 1.0E-9)
        assertEquals(0.5, stats.max, 1.0E-9)
        assertEquals(-1.0, stats.average, 1.0E-9)
    }

    @Test
    fun `零是有效测量值而不是缺失`() {
        val stats = StatsCalculator.of(listOf(0.0))!!
        assertEquals(1, stats.count)
        assertEquals(0.0, stats.average, 1.0E-9)
    }

    @Test
    fun `记录里为空的指标不进入统计`() {
        val records =
            listOf(
                VitalsRecordEntity(measuredAt = 0L, systolic = 120, createdAt = 0L),
                VitalsRecordEntity(measuredAt = 1L, createdAt = 0L),
                VitalsRecordEntity(measuredAt = 2L, systolic = 130, createdAt = 0L),
            )
        val stats = StatsCalculator.of(records.mapNotNull { it.systolic?.toDouble() })!!
        assertEquals(2, stats.count)
        assertEquals(125.0, stats.average, 1.0E-9)
    }
}
