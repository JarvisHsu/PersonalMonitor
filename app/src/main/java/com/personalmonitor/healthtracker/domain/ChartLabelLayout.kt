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

    /** 图表横轴左右留白（dp）：左侧数值轴 46 + 右侧 36。 */
    const val CHART_AXIS_PADS_DP = 82f

    /** 每个数据槽位的最小横向间距（dp）：再密点与标签就会压得不可读。 */
    const val MIN_SLOT_WIDTH_DP = 24f

    /**
     * 聚合视图（按天/按周/按月）的等距横轴：按桶序号返回 0..1 的归一化位置。
     * 只有一个桶时居中；结果只取决于桶序号与桶数，与桶内代表记录的测量时刻无关。
     */
    fun evenXRatio(
        index: Int,
        count: Int,
    ): Float {
        if (count <= 1) return 0.5f
        return (index.toFloat() / (count - 1).toFloat()).coerceIn(0f, 1f)
    }

    /** 把槽位序号等距映射到 `[left, right]` 像素区间（报告图片 Canvas 与 App 图表复用同一口径）。 */
    fun evenXPosition(
        index: Int,
        count: Int,
        left: Float,
        right: Float,
    ): Float = left + (right - left) * evenXRatio(index, count)

    /**
     * 数据点密集时图表内容宽度（dp）：槽位间距不足 [minSlotWidthDp] 时按最小间距撑开，供横向滚动查看；
     * 点数少到一屏放得下（或只有一个点）时返回视口宽度，不产生滚动。
     */
    fun chartContentWidthDp(
        viewportWidthDp: Float,
        slotCount: Int,
        minSlotWidthDp: Float = MIN_SLOT_WIDTH_DP,
        axisPadsDp: Float = CHART_AXIS_PADS_DP,
    ): Float {
        if (slotCount <= 1 || viewportWidthDp <= 0f) return viewportWidthDp
        val needed = axisPadsDp + (slotCount - 1) * minSlotWidthDp
        return maxOf(viewportWidthDp, needed)
    }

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
