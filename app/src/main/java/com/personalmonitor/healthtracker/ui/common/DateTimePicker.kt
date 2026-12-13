@file:OptIn(ExperimentalMaterial3Api::class)

package com.personalmonitor.healthtracker.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.personalmonitor.healthtracker.domain.RelativeDayLabel
import com.personalmonitor.healthtracker.domain.TimeUtils
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalLayoutApi::class)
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
                // 快捷档位与列表分组共用 RelativeDayLabel：今天 / 昨天 / 前天 / 大前天。
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (value in 0..3) {
                        FilterChip(
                            selected = daysAgoValue == value,
                            onClick = { daysAgo = value.toString() },
                            label = { Text(RelativeDayLabel.dayLabel(value)) },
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

/**
 * 记录时间标签：今天 / 昨天 / 前天 / 大前天 / N 天前 + 时刻，超过 30 天给完整日期。
 *
 * 用词统一由 [RelativeDayLabel] 决定，时间选择器与本函数不会再出现「2 天前」和「前天」并存。
 */
fun compactDate(
    epochMillis: Long,
    now: Long = System.currentTimeMillis(),
): String = RelativeDayLabel.dateTimeLabel(epochMillis, now)

/**
 * 列表按天分组的标题：今天 / 昨天 / 前天 / 大前天 / N 天前，超过 30 天给具体日期。
 */
fun groupDateTitle(
    epochMillis: Long,
    now: Long = System.currentTimeMillis(),
): String = RelativeDayLabel.dateLabel(epochMillis, now)
