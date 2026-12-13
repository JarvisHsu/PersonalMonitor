package com.personalmonitor.healthtracker.ui.common

data class VitalsFormState(
    val systolic: String = "",
    val diastolic: String = "",
    val pulse: String = "",
    val weight: String = "",
    val measuredAt: Long = System.currentTimeMillis(),
    val editingId: Long = 0L,
    val period: String? = null,
    // 用户是否手动选过测量时间：选过之后默认时间不再跟随当前时间刷新。
    val timeManuallySet: Boolean = false,
) {
    val isEditing: Boolean
        get() = editingId != 0L

    /** 用户是否已经动过表单：填过任一数值，或手动改过测量时间。 */
    val hasUserEdits: Boolean
        get() =
            timeManuallySet ||
                systolic.isNotBlank() ||
                diastolic.isNotBlank() ||
                pulse.isNotBlank() ||
                weight.isNotBlank()
}
