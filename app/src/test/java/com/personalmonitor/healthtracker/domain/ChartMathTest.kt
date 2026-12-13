package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 坐标轴取整与比例换算的边界测试。
 *
 * nice 取整的结果直接决定图表网格线与刻度标签：区间必须覆盖输入值、步长按十进制数量级取整，
 * 整数数据不能出现小数刻度；比例换算则要处理零跨度并保持浮点精度。
 */
class ChartMathTest {
    // ---- niceRange ----

    @Test
    fun `空数据返回 0 到 1 的默认轴`() {
        assertEquals(AxisRange(0.0, 1.0, 0.25), ChartMath.niceRange(emptyList()))
    }

    @Test
    fun `单点数据展开成以该值为中心的区间`() {
        val range = ChartMath.niceRange(listOf(70.0))
        assertEquals(60.0, range.min, 1.0E-9)
        assertEquals(80.0, range.max, 1.0E-9)
        assertEquals(5.0, range.step, 1.0E-9)
    }

    @Test
    fun `所有值相等时仍有非零跨度`() {
        val range = ChartMath.niceRange(listOf(0.5, 0.5))
        assertEquals(0.4, range.min, 1.0E-9)
        assertEquals(0.6, range.max, 1.0E-9)
        assertEquals(0.05, range.step, 1.0E-9)
        assertTrue(range.max > range.min)
    }

    @Test
    fun `整数数据不产生小数步长`() {
        val range = ChartMath.niceRange(listOf(1.0, 2.0))
        assertEquals(0.0, range.min, 1.0E-9)
        assertEquals(3.0, range.max, 1.0E-9)
        assertEquals(1.0, range.step, 1.0E-9)
    }

    @Test
    fun `小数数据保留小数步长`() {
        val range = ChartMath.niceRange(listOf(0.1, 0.9))
        assertEquals(0.0, range.min, 1.0E-9)
        assertEquals(1.0, range.max, 1.0E-9)
        assertEquals(0.25, range.step, 1.0E-9)
    }

    @Test
    fun `负数序列的区间覆盖全部输入值`() {
        val range = ChartMath.niceRange(listOf(-10.0, -2.0))
        assertEquals(-15.0, range.min, 1.0E-9)
        assertEquals(0.0, range.max, 1.0E-9)
        assertEquals(5.0, range.step, 1.0E-9)
        assertTrue(range.min <= -10.0 && range.max >= -2.0)
    }

    @Test
    fun `desiredTicks 越大步长越小`() {
        val coarse = ChartMath.niceRange(listOf(0.0, 100.0), desiredTicks = 4)
        val fine = ChartMath.niceRange(listOf(0.0, 100.0), desiredTicks = 8)
        assertEquals(50.0, coarse.step, 1.0E-9)
        assertEquals(15.0, fine.step, 1.0E-9)
        assertTrue(fine.tickCount > coarse.tickCount)
    }

    @Test
    fun `desiredTicks 非正数时按 1 处理`() {
        val oneTick = ChartMath.niceRange(listOf(0.0, 100.0), desiredTicks = 1)
        assertEquals(oneTick, ChartMath.niceRange(listOf(0.0, 100.0), desiredTicks = 0))
        assertEquals(oneTick, ChartMath.niceRange(listOf(0.0, 100.0), desiredTicks = -5))
    }

    @Test
    fun `额外数值参与最小值最大值计算`() {
        val without = ChartMath.niceRange(listOf(70.0, 80.0))
        val withReference = ChartMath.niceRange(listOf(70.0, 80.0), extra = listOf(140.0))
        assertEquals(85.0, without.max, 1.0E-9)
        assertEquals(150.0, withReference.max, 1.0E-9)
        assertTrue(withReference.max >= 140.0)
    }

    @Test
    fun `tickCount 是跨度除以步长的间隔数且至少为 1`() {
        assertEquals(4, AxisRange(0.0, 1.0, 0.25).tickCount)
        assertEquals(1, AxisRange(0.0, 0.0, 1.0).tickCount)
    }

    // ---- computeRange ----

    @Test
    fun `computeRange 对空数据返回 0 到 1`() {
        val (min, max) = ChartMath.computeRange(emptyList())
        assertEquals(0.0, min, 1.0E-9)
        assertEquals(1.0, max, 1.0E-9)
    }

    @Test
    fun `computeRange 默认按跨度一成半留白`() {
        val (min, max) = ChartMath.computeRange(listOf(0.0, 10.0))
        assertEquals(-1.5, min, 1.0E-9)
        assertEquals(11.5, max, 1.0E-9)
    }

    @Test
    fun `computeRange 支持自定义留白比例`() {
        val (min, max) = ChartMath.computeRange(listOf(0.0, 10.0), padRatio = 0.5)
        assertEquals(-5.0, min, 1.0E-9)
        assertEquals(15.0, max, 1.0E-9)
    }

    @Test
    fun `computeRange 单点时按数值一成留白`() {
        // 跨度为零时 padRatio 不参与，统一按最大值的 10% 留白
        val (min, max) = ChartMath.computeRange(listOf(5.0), padRatio = 0.5)
        assertEquals(4.5, min, 1.0E-9)
        assertEquals(5.5, max, 1.0E-9)
    }

    @Test
    fun `computeRange 全零时用固定留白`() {
        val (min, max) = ChartMath.computeRange(listOf(0.0, 0.0))
        assertEquals(-1.0, min, 1.0E-9)
        assertEquals(1.0, max, 1.0E-9)
    }

    @Test
    fun `computeRange 负数序列保持上界大于下界`() {
        val (min, max) = ChartMath.computeRange(listOf(-10.0, -2.0))
        assertEquals(-11.2, min, 1.0E-9)
        assertEquals(-0.8, max, 1.0E-9)
        assertTrue(min < max)
    }

    @Test
    fun `computeRange 负常量不会得到反向区间`() {
        // 回归：留白曾直接取 maxValue * 0.1，负常量时 min > max，图表会被压成一条中线
        val (min, max) = ChartMath.computeRange(listOf(-4.0))
        assertEquals(-4.4, min, 1.0E-9)
        assertEquals(-3.6, max, 1.0E-9)
        assertTrue(min < max)
    }

    // ---- valueToRatio ----

    @Test
    fun `valueToRatio 零跨度返回 0 点 5`() {
        assertEquals(0.5, ChartMath.valueToRatio(5.0, 5.0, 5.0), 1.0E-9)
        assertEquals(0.5, ChartMath.valueToRatio(5.0, 10.0, 0.0), 1.0E-9)
    }

    @Test
    fun `valueToRatio 区间中点返回 0 点 5`() {
        assertEquals(0.5, ChartMath.valueToRatio(5.0, 0.0, 10.0), 1.0E-9)
    }

    @Test
    fun `valueToRatio 越界值截断到 0 和 1`() {
        assertEquals(0.0, ChartMath.valueToRatio(-1.0, 0.0, 10.0), 1.0E-9)
        assertEquals(1.0, ChartMath.valueToRatio(11.0, 0.0, 10.0), 1.0E-9)
        assertEquals(0.0, ChartMath.valueToRatio(0.0, 0.0, 10.0), 1.0E-9)
        assertEquals(1.0, ChartMath.valueToRatio(10.0, 0.0, 10.0), 1.0E-9)
    }

    // ---- timeToRatio ----

    @Test
    fun `timeToRatio 时间范围为零返回 0 点 5`() {
        assertEquals(0.5, ChartMath.timeToRatio(1000L, 1000L, 1000L), 1.0E-9)
        assertEquals(0.5, ChartMath.timeToRatio(5L, 10L, 0L), 1.0E-9)
    }

    @Test
    fun `timeToRatio 区间中点返回 0 点 5`() {
        assertEquals(0.5, ChartMath.timeToRatio(1500L, 1000L, 2000L), 1.0E-9)
    }

    @Test
    fun `timeToRatio 使用浮点除法不截断`() {
        // 若用整数除法，1000 / 3000 会被截断成 0
        assertEquals(1.0 / 3.0, ChartMath.timeToRatio(2000L, 1000L, 4000L), 1.0E-12)
    }

    @Test
    fun `timeToRatio 越界时间截断到 0 和 1`() {
        assertEquals(0.0, ChartMath.timeToRatio(500L, 1000L, 2000L), 1.0E-9)
        assertEquals(1.0, ChartMath.timeToRatio(2500L, 1000L, 2000L), 1.0E-9)
    }

    @Test
    fun `timeToRatio 支持毫秒级时间戳`() {
        val start = 1_700_000_000_000L
        assertEquals(0.5, ChartMath.timeToRatio(start + 1_800_000L, start, start + 3_600_000L), 1.0E-9)
        assertEquals(0.25, ChartMath.timeToRatio(start + 900_000L, start, start + 3_600_000L), 1.0E-9)
    }
}
