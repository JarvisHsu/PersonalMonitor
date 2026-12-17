package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 单指标大图的标签密度规划（不依赖 Compose 的纯函数测试）。
 *
 * 背景：30 天视图原来固定只画 5 个日期、5~6 个数值标签，信息密度过低。
 * 现在按画布宽度和实测标签宽度决定数量：30 个点至少要标出 8 个以上，
 * 且同一层的标签矩形必须保持 minGap 间距。
 */
class ChartLabelLayoutTest {
    private fun dateXs(
        count: Int,
        plotWidth: Float,
    ): List<Float> = (0 until count).map { index -> index * plotWidth / (count - 1) }

    private fun assertAxisLabelsSeparated(
        placements: List<AxisLabelPlacement>,
        minGap: Float,
        plotLeft: Float,
        plotRight: Float,
    ) {
        placements.forEach { placement ->
            assertTrue(placement.left >= plotLeft)
            assertTrue(placement.right <= plotRight + 0.01f)
        }
        placements.zipWithNext().forEach { (left, right) ->
            assertTrue(
                "axis labels overlap: ${left.right} -> ${right.left}",
                right.left >= left.right + minGap,
            )
        }
    }

    @Test
    fun `30 天在标准横屏宽度下能放 8 到 12 个日期且互不重叠`() {
        val plotWidth = 1000f
        val minGap = 8f
        val placements =
            ChartLabelLayout.planTimeAxis(
                xPositions = dateXs(30, plotWidth),
                labelWidths = List(30) { 42f },
                plotLeft = 0f,
                plotRight = plotWidth,
                minGap = minGap,
            )

        assertTrue("expected 8..12 labels, got ${placements.size}", placements.size in 8..12)
        assertEquals(12, placements.size)
        assertAxisLabelsSeparated(placements, minGap, 0f, plotWidth)
    }

    @Test
    fun `7 天时全部日期都能显示`() {
        val plotWidth = 1000f
        val placements =
            ChartLabelLayout.planTimeAxis(
                xPositions = dateXs(7, plotWidth),
                labelWidths = List(7) { 42f },
                plotLeft = 0f,
                plotRight = plotWidth,
                minGap = 8f,
            )

        assertEquals(7, placements.size)
    }

    @Test
    fun `窄画布放不下时自动减少标签且仍不重叠`() {
        val narrowWidth = 300f
        val minGap = 8f
        val narrow =
            ChartLabelLayout.planTimeAxis(
                xPositions = dateXs(30, narrowWidth),
                labelWidths = List(30) { 42f },
                plotLeft = 0f,
                plotRight = narrowWidth,
                minGap = minGap,
            )

        assertTrue("narrow width should show fewer labels", narrow.size < 8)
        assertTrue(narrow.size >= 3)
        assertAxisLabelsSeparated(narrow, minGap, 0f, narrowWidth)
    }

    private fun valueSlots(
        count: Int,
        plotWidth: Float,
        width: Float = 40f,
    ): List<LabelSlot> =
        (0 until count).map { index ->
            LabelSlot(
                x = index * plotWidth / (count - 1),
                seriesIndex = 0,
                width = width,
            )
        }

    private fun assertValueLabelsSeparated(
        slots: List<LabelSlot>,
        placements: List<LabelPlacement>,
        minGap: Float,
    ) {
        placements
            .withIndex()
            .filter { it.value.draw }
            .groupBy { it.value.layer }
            .values
            .forEach { layer ->
                val sorted = layer.sortedBy { slots[it.index].x }
                sorted.zipWithNext().forEach { (left, right) ->
                    val leftRight = slots[left.index].x + slots[left.index].width / 2f
                    val rightLeft = slots[right.index].x - slots[right.index].width / 2f
                    assertTrue(
                        "labels on layer ${left.value.layer} overlap",
                        rightLeft >= leftRight + minGap,
                    )
                }
            }
    }

    @Test
    fun `30 个点的数值标签超过 8 个且同层不重叠`() {
        val plotWidth = 1000f
        val minGap = 6f
        val slots = valueSlots(30, plotWidth)
        val placements = LabelLayout.planDense(slots, plotWidth, minGap)
        val drawn = placements.count { it.draw }

        assertTrue("expected >8 labels, got $drawn", drawn > 8)
        assertEquals(21, drawn)
        assertValueLabelsSeparated(slots, placements, minGap)
    }

    @Test
    fun `点数不超过 15 时全部标注`() {
        val plotWidth = 1000f
        val slots = valueSlots(15, plotWidth)

        val placements = LabelLayout.planDense(slots, plotWidth, 6f)

        assertEquals(15, placements.count { it.draw })
        assertValueLabelsSeparated(slots, placements, 6f)
    }

    @Test
    fun `窄画布标出的数值标签少于宽画布`() {
        val wide = LabelLayout.planDense(valueSlots(30, 1000f), 1000f, 6f).count { it.draw }
        val narrow = LabelLayout.planDense(valueSlots(30, 320f), 320f, 6f).count { it.draw }

        assertTrue("narrow=$narrow should be fewer than wide=$wide", narrow < wide)
        assertTrue(narrow >= 8)
    }

    @Test
    fun `evenXRatio 只按桶序号等距排布`() {
        assertEquals(0.0f, ChartLabelLayout.evenXRatio(0, 5), 1.0E-6f)
        assertEquals(1.0f, ChartLabelLayout.evenXRatio(4, 5), 1.0E-6f)
        assertEquals(0.25f, ChartLabelLayout.evenXRatio(1, 5) - ChartLabelLayout.evenXRatio(0, 5), 1.0E-6f)
        // 只有一个桶时居中；越界索引被夹在 0..1
        assertEquals(0.5f, ChartLabelLayout.evenXRatio(0, 1), 0f)
        assertEquals(0.0f, ChartLabelLayout.evenXRatio(-1, 5), 0f)
        assertEquals(1.0f, ChartLabelLayout.evenXRatio(9, 5), 0f)
    }

    @Test
    fun `evenXPosition 把槽位等距映射到绘制区间`() {
        assertEquals(126.0f, ChartLabelLayout.evenXPosition(0, 3, 126.0f, 922.0f), 0.01f)
        assertEquals(524.0f, ChartLabelLayout.evenXPosition(1, 3, 126.0f, 922.0f), 0.01f)
        assertEquals(922.0f, ChartLabelLayout.evenXPosition(2, 3, 126.0f, 922.0f), 0.01f)
    }

    @Test
    fun `点数密集时图表内容宽度按最小槽间距撑开`() {
        // 30 个点：左右留白 82 + 29*24 = 778dp，竖屏 360dp 需要横向滚动
        assertEquals(778.0f, ChartLabelLayout.chartContentWidthDp(360.0f, 30), 0.01f)
        // 横屏全屏约 800dp 放得下，不滚动
        assertEquals(800.0f, ChartLabelLayout.chartContentWidthDp(800.0f, 30), 0.01f)
        // 点数少时取视口宽度
        assertEquals(360.0f, ChartLabelLayout.chartContentWidthDp(360.0f, 7), 0.01f)
        assertEquals(360.0f, ChartLabelLayout.chartContentWidthDp(360.0f, 1), 0.01f)
    }
}
