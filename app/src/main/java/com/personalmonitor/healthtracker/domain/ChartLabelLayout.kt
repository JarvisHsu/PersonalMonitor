package com.personalmonitor.healthtracker.domain

import kotlin.math.abs

/** 时间轴标签的最终位置：索引对应去重排序后的时间点，left/right 已夹在绘图区内。 */
data class AxisLabelPlacement(
    val index: Int,
    val left: Float,
    val right: Float,
)

/**
 * 单指标大图的标签布局：按可用宽度决定能放多少个，而不是写死 5 个日期。
 *
 * 所有函数都不依赖 Compose，输入画布宽度 / 已测量好的文本宽度即可单测。
 */
object ChartLabelLayout {
    /** 时间轴最多显示 12 个日期（30 天视图也足够读出大致位置）。 */
    const val MAX_TIME_AXIS_LABELS = 12

    /**
     * 时间轴日期标签：按「每格至少 minGap」和实测文本宽度算容量，
     * 在容量内均匀取样，返回互不重叠的标签位置。
     */
    fun planTimeAxis(
        xPositions: List<Float>,
        labelWidths: List<Float>,
        plotLeft: Float,
        plotRight: Float,
        minGap: Float,
        maxLabels: Int = MAX_TIME_AXIS_LABELS,
    ): List<AxisLabelPlacement> {
        if (xPositions.isEmpty() || plotRight <= plotLeft) {
            return emptyList()
        }
        val count = minOf(xPositions.size, labelWidths.size)
        if (count == 0) {
            return emptyList()
        }
        val averageWidth = labelWidths.take(count).average().toFloat()
        if (averageWidth <= 0f) {
            return emptyList()
        }
        val plotWidth = plotRight - plotLeft
        // 一个标签实际占「文本宽 + 间距」；容量就是这一行最多能放几个。
        val capacity = ((plotWidth + minGap) / (averageWidth + minGap)).toInt().coerceAtLeast(1)
        val target = minOf(count, maxLabels.coerceAtLeast(1), capacity)
        if (target == 1) {
            val width = labelWidths[0]
            if (width > plotWidth) {
                return emptyList()
            }
            val left = (xPositions[0] - width / 2f).coerceIn(plotLeft, plotRight - width)
            return listOf(AxisLabelPlacement(0, left, left + width))
        }

        // 按等分位置挑最近的未选点：时间间隔不均匀时也不会全挤在一起。
        val chosen = LinkedHashSet<Int>()
        for (slot in 0 until target) {
            val targetX = plotLeft + plotWidth * slot / (target - 1).toFloat()
            val pick =
                (0 until count)
                    .filter { it !in chosen }
                    .minByOrNull { abs(xPositions[it] - targetX) }
            if (pick == null) {
                break
            }
            chosen.add(pick)
        }

        val placements = ArrayList<AxisLabelPlacement>(target)
        var lastRight = Float.NEGATIVE_INFINITY
        chosen.sorted().forEach { index ->
            val width = labelWidths[index]
            if (width > plotWidth) {
                return@forEach
            }
            val left = (xPositions[index] - width / 2f).coerceIn(plotLeft, plotRight - width)
            if (left >= lastRight + minGap) {
                placements.add(AxisLabelPlacement(index, left, left + width))
                lastRight = left + width
            }
        }
        return placements
    }
}
