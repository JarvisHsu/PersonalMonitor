package com.personalmonitor.healthtracker.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.MeasurementPeriod
import com.personalmonitor.healthtracker.domain.TimeUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordRow(
    record: VitalsRecordEntity,
    showDate: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val systolic = record.systolic
                if (systolic != null) {
                    MetricValue("高压", systolic.toString())
                }
                val diastolic = record.diastolic
                if (diastolic != null) {
                    MetricValue("低压", diastolic.toString())
                }
                val pulse = record.pulse
                if (pulse != null) {
                    MetricValue("脉搏", pulse.toString())
                }
                val weightKg = record.weightKg
                if (weightKg != null) {
                    MetricValue("体重", HealthRules.formatOneDecimal(weightKg), "kg")
                }
            }
            val periodLabel = MeasurementPeriod.labelOf(record.periodTag)
            val timeLabel =
                if (periodLabel != null) {
                    "$periodLabel ${timeText(record.measuredAt)}"
                } else if (showDate) {
                    compactDate(record.measuredAt)
                } else {
                    timeText(record.measuredAt)
                }
            Text(
                text = "$timeLabel · ${unitSummary(record)}",
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.widthIn(min = 40.dp)) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "编辑该条记录",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.widthIn(min = 40.dp)) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "删除该条记录",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetricValue(
    label: String,
    value: String,
    unit: String? = null,
) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleMedium,
        )
        if (unit != null) {
            Text(
                text = unit,
                modifier = Modifier.padding(start = 1.dp, bottom = 1.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Text(
            text = label,
            modifier = Modifier.padding(start = 3.dp, bottom = 1.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private fun timeText(epochMillis: Long): String = TimeUtils.formatTime(epochMillis)

private fun unitSummary(record: VitalsRecordEntity): String {
    val units = ArrayList<String>()
    if (record.systolic != null || record.diastolic != null) {
        units.add("血压 mmHg")
    }
    if (record.pulse != null) {
        units.add("脉搏 次/分")
    }
    if (record.weightKg != null) {
        units.add("体重 kg")
    }
    val summary = units.joinToString(" / ")
    return if (summary.isEmpty()) "无数据" else summary
}
