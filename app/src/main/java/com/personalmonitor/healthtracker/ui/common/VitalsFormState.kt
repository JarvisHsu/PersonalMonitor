package com.personalmonitor.healthtracker.ui.common

data class VitalsFormState(
    val systolic: String = "",
    val diastolic: String = "",
    val pulse: String = "",
    val weight: String = "",
    val measuredAt: Long = System.currentTimeMillis(),
    val editingId: Long = 0L,
    val period: String? = null,
) {
    val isEditing: Boolean
        get() = editingId != 0L
}
