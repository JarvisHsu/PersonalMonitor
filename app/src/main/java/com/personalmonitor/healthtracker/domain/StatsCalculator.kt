package com.personalmonitor.healthtracker.domain

data class IntervalStats(
    val count: Int,
    val average: Double,
    val min: Double,
    val max: Double,
)

object StatsCalculator {
    fun of(values: List<Double>): IntervalStats? {
        if (values.isEmpty()) {
            return null
        }
        var minValue = values.first()
        var maxValue = values.first()
        var sum = 0.0
        for (value in values) {
            sum += value
            if (value < minValue) {
                minValue = value
            }
            if (value > maxValue) {
                maxValue = value
            }
        }
        return IntervalStats(values.size, sum / values.size, minValue, maxValue)
    }
}
