package com.personalmonitor.healthtracker.ui.common

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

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

    companion object {
        /**
         * 屏幕旋转 / Activity 重建时保存尚未提交的表单。
         *
         * 此前表单用 `remember` 持有，旋转后输入全部丢失；改为 `rememberSaveable` 后
         * 用这个 Saver 原样存取。字段顺序必须与构造参数一一对应。
         */
        val Saver: Saver<VitalsFormState, Any> =
            listSaver(
                save = {
                    listOf(
                        it.systolic,
                        it.diastolic,
                        it.pulse,
                        it.weight,
                        it.measuredAt,
                        it.editingId,
                        it.period,
                        it.timeManuallySet,
                    )
                },
                restore = {
                    VitalsFormState(
                        systolic = it[0] as String,
                        diastolic = it[1] as String,
                        pulse = it[2] as String,
                        weight = it[3] as String,
                        measuredAt = it[4] as Long,
                        editingId = it[5] as Long,
                        period = it[6] as String?,
                        timeManuallySet = it[7] as Boolean,
                    )
                },
            )
    }
}
