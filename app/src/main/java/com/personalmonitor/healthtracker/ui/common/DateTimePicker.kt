@file:OptIn(ExperimentalMaterial3Api::class)

package com.personalmonitor.healthtracker.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.domain.TimeUtils
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Composable
fun MeasurementTimePicker(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var daysAgo by remember {
        mutableStateOf(TimeUtils.daysAgoOf(initialMillis).coerceAtLeast(0).toString())
    }
    var hour by remember {
        mutableStateOf(TimeUtils.hourOf(initialMillis).toString().padStart(2, '0'))
    }
    var minute by remember {
        mutableStateOf(TimeUtils.minuteOf(initialMillis).toString().padStart(2, '0'))
    }
    var showCalendar by remember { mutableStateOf(false) }

    val daysAgoValue = daysAgo.toIntOrNull()?.coerceIn(0, 3650) ?: 0
    val hourValue = hour.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val minuteValue = minute.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val epochMillis = TimeUtils.combineDaysAgo(daysAgoValue, hourValue, minuteValue)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("测量时间") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "今天", 1 to "昨天", 2 to "前天").forEach { (value, label) ->
                        FilterChip(
                            selected = daysAgoValue == value,
                            onClick = { daysAgo = value.toString() },
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = daysAgo,
                        onValueChange = { daysAgo = it.filter { c -> c.isDigit() }.take(4) },
                        modifier = Modifier.weight(1f),
                        label = { Text("几天前") },
                        suffix = { Text("天") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = hour,
                        onValueChange = { hour = it.filter { c -> c.isDigit() }.take(2) },
                        modifier = Modifier.weight(1f),
                        label = { Text("时") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = minute,
                        onValueChange = { minute = it.filter { c -> c.isDigit() }.take(2) },
                        modifier = Modifier.weight(1f),
                        label = { Text("分") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
                Text(
                    "即 " + TimeUtils.formatFull(epochMillis),
                    modifier = Modifier.padding(top = 10.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(
                    onClick = { showCalendar = true },
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text("从日历选择具体日期")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(epochMillis) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )

    if (showCalendar) {
        val datePickerState =
            rememberDatePickerState(
                initialSelectedDateMillis =
                    TimeUtils
                        .toLocalDateTime(epochMillis)
                        .toLocalDate()
                        .atStartOfDay(ZoneOffset.UTC)
                        .toInstant()
                        .toEpochMilli(),
            )
        DatePickerDialog(
            onDismissRequest = { showCalendar = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedDateMillis = datePickerState.selectedDateMillis
                        if (selectedDateMillis != null) {
                            val days =
                                ChronoUnit.DAYS.between(
                                    Instant
                                        .ofEpochMilli(selectedDateMillis)
                                        .atZone(ZoneOffset.UTC)
                                        .toLocalDate(),
                                    TimeUtils.toLocalDateTime(System.currentTimeMillis()).toLocalDate(),
                                )
                            if (days >= 0) {
                                daysAgo = days.toString()
                            }
                        }
                        showCalendar = false
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCalendar = false }) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

fun compactDate(
    epochMillis: Long,
    now: Long = System.currentTimeMillis(),
): String {
    val daysAgo = TimeUtils.daysAgoOf(epochMillis, now)
    val time = TimeUtils.formatTime(epochMillis)
    if (daysAgo == 0) {
        return "今天 $time"
    }
    if (daysAgo == 1) {
        return "昨天 $time"
    }
    if (daysAgo >= 2 && daysAgo < 31) {
        return "$daysAgo 天前 $time"
    }
    return TimeUtils.formatFull(epochMillis)
}

fun groupDateTitle(
    epochMillis: Long,
    now: Long = System.currentTimeMillis(),
): String {
    val daysAgo = TimeUtils.daysAgoOf(epochMillis, now)
    if (daysAgo == 0) {
        return "今天"
    }
    if (daysAgo == 1) {
        return "昨天"
    }
    if (daysAgo >= 2 && daysAgo < 31) {
        return "$daysAgo 天前"
    }
    return TimeUtils.formatDate(epochMillis)
}
