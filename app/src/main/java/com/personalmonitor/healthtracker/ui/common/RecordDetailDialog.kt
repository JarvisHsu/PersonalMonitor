package com.personalmonitor.healthtracker.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.MeasurementPeriod
import com.personalmonitor.healthtracker.domain.RecordShareText
import com.personalmonitor.healthtracker.domain.TimeUtils

@Composable
fun RecordDetailDialog(
    record: VitalsRecordEntity,
    heightCm: Double,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val insights = remember(record, heightCm) { HealthRules.analyze(record, heightCm) }
    val periodLabel = MeasurementPeriod.labelOf(record.periodTag)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("这次记录")
                Text(
                    text = TimeUtils.formatFull(record.measuredAt),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                // 与列表、分享文案保持一致：有设置时段才显示，没有就不占位。
                if (periodLabel != null) {
                    Text(
                        text = periodLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                MetricGrid(record)
                if (insights.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Text(
                        text = "解读与建议",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    insights.forEach { insight ->
                        InsightBlock(insight)
                    }
                    Text(
                        text = HealthRules.DISCLAIMER,
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
        confirmButton = {
            val clipboardManager = LocalClipboardManager.current
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Top,
            ) {
                TextButton(onClick = onDelete) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onEdit) {
                    Text("修改")
                }
                val copyAction =
                    remember(clipboardManager, record) {
                        {
                            clipboardManager.setText(AnnotatedString(RecordShareText.single(record)))
                        }
                    }
                TextButton(onClick = copyAction) {
                    Text("复制")
                }
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        },
    )
}

@Composable
private fun MetricGrid(record: VitalsRecordEntity) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            record.systolic?.let { systolic ->
                MetricItem("高压", systolic.toString(), "mmHg")
            }
            record.diastolic?.let { diastolic ->
                MetricItem("低压", diastolic.toString(), "mmHg")
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            record.pulse?.let { pulse ->
                MetricItem("脉搏", pulse.toString(), "次/分")
            }
            record.weightKg?.let { weightKg ->
                MetricItem("体重", HealthRules.formatOneDecimal(weightKg), "kg")
            }
        }
    }
}

@Composable
private fun MetricItem(
    label: String,
    value: String,
    unit: String,
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = unit,
                modifier = Modifier.padding(start = 2.dp, bottom = 3.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
