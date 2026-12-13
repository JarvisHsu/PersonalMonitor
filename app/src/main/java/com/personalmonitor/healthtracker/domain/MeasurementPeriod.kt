package com.personalmonitor.healthtracker.domain

enum class MeasurementPeriod(
    val label: String,
) {
    WAKE("睡醒"),
    MORNING("上午"),
    AFTER_LUNCH("午饭后"),
    AFTERNOON("下午"),
    AFTER_DINNER("晚饭后"),
    BEFORE_SLEEP("睡前"),
    ;

    companion object {
        fun fromName(name: String?): MeasurementPeriod? {
            if (name == null) return null
            return MeasurementPeriod.entries.firstOrNull { it.name == name }
        }

        fun labelOf(name: String?): String? = fromName(name)?.label
    }
}
