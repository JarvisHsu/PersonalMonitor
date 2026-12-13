package com.personalmonitor.healthtracker.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class AxisRange(
    val min: Double,
    val max: Double,
    val step: Double,
) {
    val tickCount: Int
        get() = Math.round((max - min) / step).toInt().coerceAtLeast(1)
}

/**
 * 单个子图的独立值域：小多图里每个子图都按**自己**的 min~max 归一化，
 * 不能共用量程，否则脉搏、体重这类小量级序列会被压成一条直线。
 */
data class SubplotScale(
    val min: Double,
    val max: Double,
) {
    val span: Double
        get() = (max - min).takeIf { it > 0.0 } ?: 1.0

    fun ratio(value: Double): Double = ((value - min) / span).coerceIn(0.0, 1.0)
}

object ChartMath {
    fun niceRange(
        values: List<Double>,
        extra: List<Double> = emptyList(),
        desiredTicks: Int = 4,
    ): AxisRange {
        val all = values + extra
        if (all.isEmpty()) {
            return AxisRange(0.0, 1.0, 0.25)
        }
        val minValue = all.min()
        val maxValue = all.max()
        val pad = ((maxValue - minValue).takeIf { it > 0.0 } ?: abs(maxValue).coerceAtLeast(1.0)) * 0.08
        val low = minValue - pad
        val high = maxValue + pad
        val integerOnly = all.all { abs(it - Math.round(it)) < 1.0E-9 }
        val step = niceStep((high - low) / desiredTicks.coerceAtLeast(1), integerOnly)
        return AxisRange(floor(low / step) * step, ceil(high / step) * step, step)
    }

    private fun niceStep(
        rawStep: Double,
        integerOnly: Boolean,
    ): Double {
        if (rawStep <= 0.0) {
            return 1.0
        }
        val magnitude = 10.0.pow(floor(log10(rawStep)))
        val normalized = rawStep / magnitude
        val step = doubleArrayOf(1.0, 1.5, 2.0, 2.5, 5.0, 10.0).firstOrNull { normalized <= it + 1.0E-9 } ?: 10.0
        val scaled = step * magnitude
        if (!integerOnly || (scaled >= 1.0 && abs(scaled - Math.round(scaled)) < 1.0E-9)) {
            return scaled
        }
        val fallback = doubleArrayOf(1.0, 2.0, 5.0, 10.0).firstOrNull { normalized <= it + 1.0E-9 } ?: 10.0
        return max(fallback * magnitude, 1.0)
    }

    fun computeRange(
        values: List<Double>,
        extra: List<Double> = emptyList(),
        padRatio: Double = 0.15,
    ): Pair<Double, Double> {
        val all = values + extra
        var pad = 1.0
        if (all.isEmpty()) {
            return 0.0 to 1.0
        }
        val minValue = all.min()
        val maxValue = all.max()
        val span = maxValue - minValue
        if (span > 0.0) {
            pad = span * padRatio
        } else if (maxValue != 0.0) {
            // 常量序列没有跨度，按量级留白；取绝对值，否则负常量会得到 min > max 的反向区间
            pad = abs(maxValue) * 0.1
        }
        return (minValue - pad) to (maxValue + pad)
    }

    /** 每个子图独立的值域：紧贴序列自身的 min~max，只留 [padRatio] 的留白。 */
    fun subplotScale(
        values: List<Double>,
        padRatio: Double = 0.06,
    ): SubplotScale {
        if (values.isEmpty()) {
            return SubplotScale(0.0, 1.0)
        }
        val minValue = values.min()
        val maxValue = values.max()
        val span = maxValue - minValue
        val pad =
            if (span > 0.0) {
                span * padRatio.coerceIn(0.0, 0.5)
            } else {
                // 常量序列：按量级给一点留白，保证折线画在中间而不是贴边。
                max(abs(maxValue) * 0.02, 0.5)
            }
        return SubplotScale(minValue - pad, maxValue + pad)
    }

    fun valueToRatio(
        value: Double,
        min: Double,
        max: Double,
    ): Double {
        val span = max - min
        if (span <= 0.0) {
            return 0.5
        }
        return ((value - min) / span).coerceIn(0.0, 1.0)
    }

    fun timeToRatio(
        time: Long,
        minTime: Long,
        maxTime: Long,
    ): Double {
        if (maxTime <= minTime) {
            return 0.5
        }
        return ((time - minTime).toDouble() / (maxTime - minTime).toDouble()).coerceIn(0.0, 1.0)
    }
}
