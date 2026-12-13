package com.personalmonitor.healthtracker.ui.common

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.VitalsValidator

@Composable
fun EditRecordDialog(
    record: VitalsRecordEntity,
    onDismiss: () -> Unit,
    onSave: (VitalsRecordEntity) -> Unit,
) {
    var state by remember(record.id) {
        mutableStateOf(
            VitalsFormState(
                systolic = record.systolic?.toString() ?: "",
                diastolic = record.diastolic?.toString() ?: "",
                pulse = record.pulse?.toString() ?: "",
                weight = record.weightKg?.let { HealthRules.formatOneDecimal(it) } ?: "",
                measuredAt = record.measuredAt,
                editingId = record.id,
                period = record.periodTag,
            ),
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改记录") },
        text = {
            VitalsForm(
                state = state,
                onChange = {
                    state = it
                    error = null
                },
                onPickTime = { showPicker = true },
                errorMessage = error,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val systolic = parseOptionalInt(state.systolic)
                    val diastolic = parseOptionalInt(state.diastolic)
                    val pulse = parseOptionalInt(state.pulse)
                    val weight = parseOptionalDouble(state.weight)
                    when (val result = VitalsValidator.validate(systolic, diastolic, pulse, weight)) {
                        is VitalsValidator.Result.Error -> error = result.message
                        VitalsValidator.Result.Ok ->
                            onSave(
                                record.copy(
                                    measuredAt = state.measuredAt,
                                    systolic = systolic,
                                    diastolic = diastolic,
                                    pulse = pulse,
                                    weightKg = weight,
                                    periodTag = state.period,
                                ),
                            )
                    }
                },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )

    if (showPicker) {
        MeasurementTimePicker(
            initialMillis = state.measuredAt,
            onDismiss = { showPicker = false },
            onConfirm = {
                state = state.copy(measuredAt = it)
                showPicker = false
            },
        )
    }
}
