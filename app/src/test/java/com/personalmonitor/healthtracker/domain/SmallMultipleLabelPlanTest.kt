package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小多图数值标签抽稀的回归测试。
 *
 * 背景（Issue #15）：约 50 个数据点时，相邻标签相互叠压，小数点被覆盖，
 * 出现无法读出含义的粘连数字串。要求抽稀后的标签矩形两两不重叠，
 * 并优先保留首末与极值点。
 */
class SmallMultipleLabelPlanTest {
    private fun denseSlots(
        count: Int,
        width: Float = 30.0f,
        spacing: Float = 8.0f,
    ): List<LabelCandidate> =
        List(count) { index ->
            LabelCandidate(
                x = index * spacing,
                width = width,
                priority = index == 0 || index == count - 1,
            )
        }

    private fun drawnRects(
        slots: List<LabelCandidate>,
        placements: List<LabelPlacement>,
        canvasWidth: Float,
    ): List<Pair<Float, Float>> =
        slots
            .filterIndexed { index, _ -> placements[index].draw }
            .map { slot ->
                val width = slot.width.coerceAtMost(canvasWidth)
                val left = (slot.x - width / 2.0f).coerceIn(0.0f, canvasWidth - width)
                left to left + width
            }

    @Test
    fun `50 个密集标签抽稀后两两不重叠`() {
        val canvasWidth = 800.0f
        val slots = denseSlots(count = 50)
        val placements = LabelLayout.planThinned(slots, canvasWidth = canvasWidth, minGap = 4.0f, maxLabels = 8)
        val rects = drawnRects(slots, placements, canvasWidth)

        assertTrue("至少应保留 2 个标签，实际 ${rects.size}", rects.size >= 2)
        assertTrue("抽稀后不应超过 8 个，实际 ${rects.size}", rects.size <= 8)
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                val overlap = rects[i].first < rects[j].second && rects[j].first < rects[i].second
                assertTrue("标签 $i 与 $j 重叠：${rects[i]} / ${rects[j]}", !overlap)
            }
        }
    }

    @Test
    fun `首末与极值点优先保留`() {
        val canvasWidth = 800.0f
        val slots =
            List(50) { index ->
                LabelCandidate(
                    x = index * 8.0f + 20.0f,
                    width = 30.0f,
                    priority = index == 0 || index == 49 || index == 10 || index == 20,
                )
            }
        val placements = LabelLayout.planThinned(slots, canvasWidth = canvasWidth, minGap = 4.0f, maxLabels = 8)
        listOf(0, 10, 20, 49).forEach { index ->
            assertTrue("第 $index 个优先点应被绘制", placements[index].draw)
        }
    }

    @Test
    fun `贴边标签被夹到画布内且不重叠`() {
        val canvasWidth = 300.0f
        // 三个点的中心都贴近右边界，夹取后会落在同一 x
        val slots =
            List(3) {
                LabelCandidate(x = 299.0f, width = 40.0f, priority = false)
            }
        val placements = LabelLayout.planThinned(slots, canvasWidth = canvasWidth, minGap = 4.0f, maxLabels = 4)
        val rects = drawnRects(slots, placements, canvasWidth)

        assertEquals("夹取后同一位置的标签只应画一个", 1, rects.size)
        rects.forEach { (left, right) ->
            assertTrue(left >= -0.01f && right <= canvasWidth + 0.01f)
        }
    }

    @Test
    fun `抽稀后的标签沿画布均匀分布`() {
        val canvasWidth = 800.0f
        val slots =
            List(50) { index ->
                LabelCandidate(x = 15.0f + index * (canvasWidth - 30.0f) / 49.0f, width = 30.0f)
            }
        val placements = LabelLayout.planThinned(slots, canvasWidth = canvasWidth, minGap = 4.0f, maxLabels = 8)
        val centers = slots.filterIndexed { index, _ -> placements[index].draw }.map { it.x }.sorted()

        assertTrue("抽稀后至少 6 个标签，实际 ${centers.size}", centers.size >= 6)
        assertTrue("左侧应有标签", centers.first() < 200.0f)
        assertTrue("中部应有标签", centers.any { it in 300.0f..500.0f })
        assertTrue("右侧应有标签", centers.last() > 600.0f)
    }

    @Test
    fun `空列表与零宽度画布安全返回`() {
        assertTrue(LabelLayout.planThinned(emptyList(), canvasWidth = 100.0f).isEmpty())
        val slots = listOf(LabelCandidate(x = 10.0f, width = 10.0f))
        val placements = LabelLayout.planThinned(slots, canvasWidth = 0.0f)
        assertEquals(listOf(LabelPlacement(false, 0)), placements)
    }

    @Test
    fun `宽画布下 30 个点全部标出数值`() {
        val canvasWidth = 2400.0f
        val slots =
            List(30) { index ->
                LabelCandidate(
                    x = 40.0f + index * 80.0f,
                    width = 40.0f,
                    priority = index == 0 || index == 29,
                )
            }
        val placements =
            LabelLayout.planThinned(
                slots,
                canvasWidth = canvasWidth,
                minGap = 12.0f,
                maxLabels = slots.size,
            )

        assertEquals(30, placements.count { it.draw })
    }

    @Test
    fun `窄画布下 30 个点仍抽稀且两两不重叠`() {
        val canvasWidth = 360.0f
        val minGap = 6.0f
        val slots =
            List(30) { index ->
                LabelCandidate(
                    x = 12.0f + index * 12.0f,
                    width = 24.0f,
                    priority = index == 0 || index == 29,
                )
            }
        val placements =
            LabelLayout.planThinned(
                slots,
                canvasWidth = canvasWidth,
                minGap = minGap,
                maxLabels = slots.size,
            )
        val rects = drawnRects(slots, placements, canvasWidth)

        assertTrue("至少保留 2 个标签，实际 ${rects.size}", rects.size >= 2)
        assertTrue("窄画布不应全部标出，实际 ${rects.size}", rects.size < 30)
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                assertTrue("标签重叠：${rects[i]} 与 ${rects[j]}", rects[j].first >= rects[i].second + minGap - 0.01f)
            }
        }
    }
}
