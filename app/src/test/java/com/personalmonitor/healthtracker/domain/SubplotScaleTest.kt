package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小多图「各子图独立 y 轴归一化」的回归测试。
 *
 * 背景（Issue #15）：横屏全屏「全部」指标下，每个子图标题右侧的 min~max 都是各自算的，
 * 但折线在有限高度里被压平。真正的缺陷是：子图绘图带只有约 9dp（固定上下留白吃掉了大半），
 * 且 niceRange 会把 68~76 的脉搏量级撑到 65~80。两个因素叠加后，读数波动
 * 只剩十几个像素，看起来就是一条水平线。
 *
 * 这里锁住两条语义：
 * 1. 每个子图用**自己序列**的 min~max 做映射，量级差很大的两个序列都必须在画布上铺开；
 * 2. 不能退回「共用一条血压量程」的实现——共用时脉搏会被挤在 0 像素带里。
 */
class SubplotScaleTest {
    // 只用构造的假数据：血压量级 ~120、脉搏量级 ~70、体重 ~70kg。
    private val systolic = listOf(118.0, 120.0, 130.0, 118.0, 130.0)
    private val pulse = listOf(68.0, 70.0, 72.0, 76.0, 68.0)

    private val canvasHeight = 200.0f

    private fun spreadPx(
        scale: SubplotScale,
        values: List<Double>,
    ): Float {
        val y = values.map { value -> (1.0 - scale.ratio(value)) * canvasHeight }
        return (y.max() - y.min()).toFloat()
    }

    @Test
    fun `量级不同的两个序列各自归一化后都铺满画布`() {
        val systolicSpread = spreadPx(ChartMath.subplotScale(systolic), systolic)
        val pulseSpread = spreadPx(ChartMath.subplotScale(pulse), pulse)

        assertTrue("高压应当铺开，实际 $systolicSpread", systolicSpread >= canvasHeight * 0.8f)
        assertTrue("脉搏应当铺开，实际 $pulseSpread", pulseSpread >= canvasHeight * 0.8f)
        // 两者铺开的比例接近，不能一个挤成一条线
        assertTrue(
            "两个子图的占比差异过大：$systolicSpread vs $pulseSpread",
            kotlin.math.abs(systolicSpread - pulseSpread) <= canvasHeight * 0.2f,
        )
    }

    @Test
    fun `共用血压量程会把脉搏压成一条线`() {
        val shared = ChartMath.subplotScale(systolic)
        assertEquals("共用血压量程时脉搏被挤到 0 像素带", 0.0f, spreadPx(shared, pulse), 0.5f)

        val own = spreadPx(ChartMath.subplotScale(pulse), pulse)
        assertTrue("独立量程后脉搏必须铺开，实际 $own", own >= canvasHeight * 0.8f)
    }

    @Test
    fun `值域紧贴序列的 min 与 max 并留少量留白`() {
        val scale = ChartMath.subplotScale(pulse)
        val rawSpan = pulse.max() - pulse.min()
        assertTrue("下界应低于最小值", scale.min < pulse.min())
        assertTrue("上界应高于最大值", scale.max > pulse.max())
        assertEquals("留白不应超过跨度的 12%", rawSpan, scale.max - scale.min - 2 * rawSpan * 0.06, 0.01)
    }

    @Test
    fun `常量序列仍得到非零高度且数值居中`() {
        val scale = ChartMath.subplotScale(listOf(70.0, 70.0, 70.0))
        assertTrue(scale.max > scale.min)
        assertEquals(0.5, scale.ratio(70.0), 1.0E-9)
    }

    @Test
    fun `空序列返回保守值域`() {
        val scale = ChartMath.subplotScale(emptyList())
        assertEquals(0.0, scale.min, 1.0E-9)
        assertEquals(1.0, scale.max, 1.0E-9)
    }
}
