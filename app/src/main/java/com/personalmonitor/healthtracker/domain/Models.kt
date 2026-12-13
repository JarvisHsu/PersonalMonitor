package com.personalmonitor.healthtracker.domain

enum class Severity {
    NORMAL,
    ATTENTION,
    WARNING,
    DANGER,
}

enum class TrendDirection {
    RISING,
    FALLING,
    STABLE,
    INSUFFICIENT,
}

data class TrendNote(
    val title: String,
    val direction: TrendDirection,
    val delta: Double,
    val sampleCount: Int,
    val message: String,
)

data class VitalInsight(
    val title: String,
    val reading: String,
    val gradeLabel: String,
    val severity: Severity,
    val advices: List<String>,
    val criteria: String = "",
)
