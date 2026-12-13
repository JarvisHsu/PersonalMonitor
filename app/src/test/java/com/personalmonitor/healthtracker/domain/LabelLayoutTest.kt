package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图表数值标签避让的边界测试。
 *
 * 标签按中心 x 升序规划：同层相邻标签必须留出 minGap，放不下就往下一层；
 * 层数达到 [LabelLayout.MAX_LAYERS] 后放弃绘制（draw = false、layer = 0）。
 * 本实现没有画布边界参数，「超出画布」的降级表现为层数用尽。
 */
class LabelLayoutTest {
    @Test
    fun `空列表返回空结果`() {
        assertTrue(LabelLayout.plan(emptyList()).isEmpty())
    }

    @Test
    fun `单个标签放在第 0 层`() {
        val placements = LabelLayout.plan(listOf(LabelSlot(x = 10.0f, seriesIndex = 0, width = 20.0f)))
        assertEquals(listOf(LabelPlacement(true, 0)), placements)
    }

    @Test
    fun `互相重叠的标签依次占用不同层`() {
        val slots = List(3) { LabelSlot(x = 0.0f, seriesIndex = 0, width = 10.0f) }
        assertEquals(
            listOf(LabelPlacement(true, 0), LabelPlacement(true, 1), LabelPlacement(true, 2)),
            LabelLayout.plan(slots),
        )
    }

    @Test
    fun `层数用尽后降级为不绘制`() {
        val slots = List(4) { LabelSlot(x = 0.0f, seriesIndex = 0, width = 10.0f) }
        val placements = LabelLayout.plan(slots)
        assertEquals(4, placements.size)
        assertEquals(listOf(true, true, true, false), placements.map { it.draw })
        assertEquals(LabelPlacement(false, 0), placements[3])
    }

    @Test
    fun `间距恰好等于 minGap 时可以同层`() {
        // 两个宽 4 的标签中心相距 10：边界间距正好 10 - 2 - 2 = 6
        val slots =
            listOf(
                LabelSlot(x = 0.0f, seriesIndex = 0, width = 4.0f),
                LabelSlot(x = 10.0f, seriesIndex = 0, width = 4.0f),
            )
        assertEquals(
            listOf(LabelPlacement(true, 0), LabelPlacement(true, 0)),
            LabelLayout.plan(slots, minGap = 6.0f),
        )
    }

    @Test
    fun `间距小于 minGap 时换到下一层`() {
        val slots =
            listOf(
                LabelSlot(x = 0.0f, seriesIndex = 0, width = 4.0f),
                LabelSlot(x = 10.0f, seriesIndex = 0, width = 4.0f),
            )
        assertEquals(
            listOf(LabelPlacement(true, 0), LabelPlacement(true, 1)),
            LabelLayout.plan(slots, minGap = 6.5f),
        )
    }

    @Test
    fun `规划按 x 升序但结果保持输入顺序`() {
        val slots =
            listOf(
                LabelSlot(x = 5.0f, seriesIndex = 0, width = 4.0f),
                LabelSlot(x = 0.0f, seriesIndex = 0, width = 4.0f),
            )
        val placements = LabelLayout.plan(slots)
        assertEquals(LabelPlacement(true, 1), placements[0])
        assertEquals(LabelPlacement(true, 0), placements[1])
    }

    @Test
    fun `同层标签坐标单调且间距不小于 minGap`() {
        val minGap = 6.0f
        val slots =
            listOf(
                LabelSlot(x = 10.0f, seriesIndex = 0, width = 10.0f),
                LabelSlot(x = 20.0f, seriesIndex = 1, width = 10.0f),
                LabelSlot(x = 30.0f, seriesIndex = 2, width = 10.0f),
                LabelSlot(x = 40.0f, seriesIndex = 3, width = 10.0f),
                LabelSlot(x = 50.0f, seriesIndex = 4, width = 10.0f),
            )
        val placements = LabelLayout.plan(slots, minGap)
        assertEquals(listOf(0, 1, 0, 1, 0), placements.map { it.layer })
        placements.forEachIndexed { index, placement ->
            for (previous in 0 until index) {
                if (!placements[previous].draw || placements[previous].layer != placement.layer) {
                    continue
                }
                val previousRight = slots[previous].x + slots[previous].width / 2.0f
                val left = slots[index].x - slots[index].width / 2.0f
                assertTrue(left >= previousRight + minGap)
                assertTrue(slots[index].x > slots[previous].x)
            }
        }
    }
}
