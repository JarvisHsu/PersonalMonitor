package com.personalmonitor.healthtracker.domain

data class LabelPlacement(
    val draw: Boolean,
    val layer: Int,
)

data class LabelSlot(
    val x: Float,
    val seriesIndex: Int,
    val width: Float,
)

object LabelLayout {
    const val MAX_LAYERS = 3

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
}
