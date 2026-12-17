package com.personalmonitor.healthtracker.domain

import kotlin.math.abs
import kotlin.math.roundToInt

data class LabelPlacement(
    val draw: Boolean,
    val layer: Int,
)

data class LabelSlot(
    val x: Float,
    val seriesIndex: Int,
    val width: Float,
)

/**
 * 小多图的标签候选点。
 *
 * [priority] 标记首末与极值点：抽稀时应优先保留这些「有信息量」的标签。
 */
data class LabelCandidate(
    val x: Float,
    val width: Float,
    val priority: Boolean = false,
)

private data class LabelRect(
    val index: Int,
    val left: Float,
    val right: Float,
    val priority: Boolean,
)

private fun isClear(
    accepted: List<LabelRect>,
    rect: LabelRect,
    minGap: Float,
): Boolean =
    accepted.all { other ->
        rect.left >= other.right + minGap || other.left >= rect.right + minGap
    }

object LabelLayout {
    const val MAX_LAYERS = 3

    /** 点数不超过这个值时全部标注；超过后按画布宽度抽稀。 */
    const val DENSE_ALL_THRESHOLD = 15

    fun plan(
        slots: List<LabelSlot>,
        minGap: Float = 6.0f,
    ): List<LabelPlacement> {
        if (slots.isEmpty()) {
            return emptyList()
        }
        val rightEdges = FloatArray(MAX_LAYERS) { Float.NEGATIVE_INFINITY }
        val placements = MutableList(slots.size) { LabelPlacement(false, 0) }
        for (index in slots.indices.sortedBy { slots[it].x }) {
            val slot = slots[index]
            val left = slot.x - slot.width / 2.0f
            val right = slot.x + slot.width / 2.0f
            var layer = 0
            while (true) {
                if (layer >= MAX_LAYERS) {
                    placements[index] = LabelPlacement(false, 0)
                    break
                }
                if (left >= rightEdges[layer] + minGap) {
                    rightEdges[layer] = right
                    placements[index] = LabelPlacement(true, layer)
                    break
                }
                layer++
            }
        }
        return placements
    }

    /**
     * 单指标大图的数值标签：按画布宽度决定密度，再交给 [plan] 分层避让。
     *
     * 旧实现固定「宽度 >700px 最多 14 个」，30 个点也只剩 10 个候选，再被分层
     * 规则丢掉一部分。这里改成：
     * 1. 用实测标签宽度算一行最多放得下几个（[plotWidth] / (宽 + [minGap])）；
     * 2. 总点数 ≤ [DENSE_ALL_THRESHOLD] 时全部保留，否则按容量抽稀（至少 8 个）；
     * 3. 多个序列平分名额，避免血压高低压两组标签互相挤占；
     * 4. 最后仍用 [plan] 保证同一层的标签矩形互不重叠。
     */
    fun planDense(
        slots: List<LabelSlot>,
        plotWidth: Float,
        minGap: Float = 6.0f,
    ): List<LabelPlacement> {
        val hidden = MutableList(slots.size) { LabelPlacement(false, 0) }
        if (slots.isEmpty() || plotWidth <= 0f) {
            return hidden
        }
        val averageWidth =
            slots
                .map { it.width }
                .average()
                .toFloat()
                .coerceAtLeast(1.0f)
        val capacity = ((plotWidth + minGap) / (averageWidth + minGap)).toInt().coerceAtLeast(1)
        val targetTotal =
            if (slots.size <= DENSE_ALL_THRESHOLD) {
                slots.size
            } else {
                maxOf(8, capacity).coerceAtMost(slots.size)
            }
        val groups = slots.indices.groupBy { slots[it].seriesIndex }
        val perSeries = (targetTotal / groups.size.coerceAtLeast(1)).coerceAtLeast(1)
        val selected = ArrayList<Int>(targetTotal)
        groups.values.forEach { indices ->
            if (indices.size <= perSeries) {
                selected.addAll(indices)
            } else {
                val step = (indices.size - 1).toDouble() / (perSeries - 1).coerceAtLeast(1)
                var lastIndex = -1
                for (slot in 0 until perSeries) {
                    val position = (slot * step).roundToInt().coerceIn(0, indices.lastIndex)
                    val index = indices[position]
                    if (index != lastIndex) {
                        selected.add(index)
                        lastIndex = index
                    }
                }
            }
        }
        val selectedPlacements = plan(selected.map { slots[it] }, minGap)
        selected.forEachIndexed { position, index ->
            hidden[index] = selectedPlacements[position]
        }
        return hidden
    }

    /**
     * 小多图标签抽稀：只保留互不重叠、且数量不超过 [maxLabels] 的标签。
     *
     * 规则：
     * 1. 每个候选先按画布宽度夹取（贴边标签不会再被画到画布外）；
     * 2. 先放 [LabelCandidate.priority]（首末 / 极值），剩余名额按画布等分位置补足；
     * 3. 两个标签的左/右矩形必须至少间隔 [minGap]，放不下就不画。
     *
     * 这样即使有 50 个密集点，也不会再出现相邻标签互相覆盖、小数点被盖住的问题。
     */
    fun planThinned(
        candidates: List<LabelCandidate>,
        canvasWidth: Float,
        minGap: Float = 4.0f,
        maxLabels: Int = 8,
    ): List<LabelPlacement> {
        val placements = MutableList(candidates.size) { LabelPlacement(false, 0) }
        if (candidates.isEmpty() || canvasWidth <= 0.0f || maxLabels <= 0) {
            return placements
        }
        val rects =
            candidates.mapIndexedNotNull { index, candidate ->
                if (candidate.width <= 0.0f || candidate.width > canvasWidth) {
                    null
                } else {
                    val left = (candidate.x - candidate.width / 2.0f).coerceIn(0.0f, canvasWidth - candidate.width)
                    LabelRect(index, left, left + candidate.width, candidate.priority)
                }
            }
        val accepted = ArrayList<LabelRect>(maxLabels)
        // 第一轮只放首末 / 极值标签。
        val priorityOrder =
            rects
                .filter { it.priority }
                .sortedBy { it.left }
        for (rect in priorityOrder) {
            if (accepted.size >= maxLabels) {
                break
            }
            if (isClear(accepted, rect, minGap)) {
                accepted.add(rect)
            }
        }
        // 剩余名额按画布等分位置补足，避免标签全挤在左侧。
        val remaining = maxLabels - accepted.size
        if (remaining > 0) {
            val slotWidth = canvasWidth / (remaining + 1).toFloat()
            for (slot in 1..remaining) {
                val target = slotWidth * slot
                val pick =
                    rects
                        .asSequence()
                        .filter { candidate -> accepted.none { it.index == candidate.index } }
                        .filter { candidate -> isClear(accepted, candidate, minGap) }
                        .minByOrNull { candidate ->
                            kotlin.math.abs((candidate.left + candidate.right) / 2.0f - target)
                        }
                if (pick == null) {
                    break
                }
                accepted.add(pick)
            }
        }
        accepted.forEach { rect -> placements[rect.index] = LabelPlacement(true, 0) }
        return placements
    }
}
