package com.personalmonitor.healthtracker.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.MeasurementPeriod
import com.personalmonitor.healthtracker.domain.NumberInput

private fun value(text: String): Boolean = !text.isBlank()

fun parseOptionalInt(text: String): Int? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    return trimmed.toIntOrNull()
}

fun parseOptionalDouble(text: String): Double? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    return trimmed.toDoubleOrNull()
}

@Composable
fun VitalsForm(
    state: VitalsFormState,
    onChange: (VitalsFormState) -> Unit,
    onPickTime: () -> Unit,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    lastWeight: Double? = null,
    // 时段 chips 超宽时是否换行展示：记录页开启（窄屏 + 大字号下也能全部看到），
    // 修改记录弹窗空间有限，保持原来的单行横向滚动。
    wrapPeriodChips: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        TimeRow(state.measuredAt, onPickTime)
        PeriodRow(state.period, wrapPeriodChips) { onChange(state.copy(period = it)) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NumberField(
                value = state.systolic,
                onValueChange = { onChange(state.copy(systolic = it)) },
                label = "高压",
                suffix = "mmHg",
                modifier = Modifier.weight(1f),
                decimal = false,
            )
            NumberField(
                value = state.diastolic,
                onValueChange = { onChange(state.copy(diastolic = it)) },
                label = "低压",
                suffix = "mmHg",
                modifier = Modifier.weight(1f),
                decimal = false,
            )
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NumberField(
                value = state.pulse,
                onValueChange = { onChange(state.copy(pulse = it)) },
                label = "脉搏",
                suffix = "次/分",
                modifier = Modifier.weight(1f),
                decimal = false,
            )
            NumberField(
                value = state.weight,
                onValueChange = { onChange(state.copy(weight = it)) },
                label = "体重",
                suffix = "kg",
                modifier = Modifier.weight(1f),
                decimal = true,
            )
        }
        if (lastWeight != null && !value(state.weight)) {
            TextButton(
                onClick = { onChange(state.copy(weight = HealthRules.formatOneDecimal(lastWeight))) },
                contentPadding = PaddingValues(4.dp, 4.dp),
            ) {
                Text(
                    "沿用上次体重 " + HealthRules.formatOneDecimal(lastWeight) + " kg",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (errorMessage != null) {
            Text(
                errorMessage,
                modifier = Modifier.padding(top = 10.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun TimeRow(
    measuredAt: Long,
    onPickTime: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "测量时间",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onPickTime) {
            Text(
                compactDate(measuredAt),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            "补录",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        IconButton(onClick = onPickTime) {
            Icon(
                Icons.Filled.DateRange,
                contentDescription = "选择测量时间",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodRow(
    selected: String?,
    wrap: Boolean,
    onSelect: (String?) -> Unit,
) {
    if (wrap) {
        // 320dp 宽 + 系统字号 1.5× 时一行放不下全部时段；换行展示，
        // 避免原来横向滚动只能看到半个 chip（看不见也点不到）。
        FlowRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (period in MeasurementPeriod.entries) {
                PeriodChip(period, selected, onSelect)
            }
        }
    } else {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (period in MeasurementPeriod.entries) {
                PeriodChip(period, selected, onSelect, Modifier.padding(end = 6.dp))
            }
        }
    }
}

@Composable
private fun PeriodChip(
    period: MeasurementPeriod,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSelected = selected == period.name
    FilterChip(
        selected = isSelected,
        onClick = { onSelect(if (isSelected) null else period.name) },
        label = {
            Text(
                period.label,
                style = MaterialTheme.typography.labelSmall,
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    suffix: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
) {
    val keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(NumberInput.sanitize(it, decimal)) },
        modifier = modifier,
        label = { Text(label) },
        suffix = {
            Text(
                suffix,
                style = MaterialTheme.typography.labelSmall,
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
    )
}
