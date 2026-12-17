package com.personalmonitor.healthtracker.ui.trend

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.domain.DailyAggregator
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.IntervalStats
import com.personalmonitor.healthtracker.domain.StatsCalculator
import com.personalmonitor.healthtracker.domain.TrendAnalyzer
import com.personalmonitor.healthtracker.domain.TrendDirection
import com.personalmonitor.healthtracker.domain.TrendNote
import com.personalmonitor.healthtracker.ui.chart.ChartFullscreenActivity
import com.personalmonitor.healthtracker.ui.chart.ChartSeries
import com.personalmonitor.healthtracker.ui.chart.SmallMultiplesChart
import com.personalmonitor.healthtracker.ui.chart.VitalsLineChart
import com.personalmonitor.healthtracker.ui.common.rememberToday
import com.personalmonitor.healthtracker.ui.theme.SeverityAttention
import com.personalmonitor.healthtracker.ui.theme.SeverityDanger
import com.personalmonitor.healthtracker.ui.theme.SeverityNormal

@OptIn(ExperimentalLayoutApi::class)
/** 趋势图高度（dp）。原实现借用 VitalsValidator.SYSTOLIC_MAX 当高度，语义上不成立。 */
private const val CHART_HEIGHT_DP = 260

@Composable
fun TrendScreen(
    repository: HealthRepository,
    modifier: Modifier = Modifier,
    clock: () -> Long = { System.currentTimeMillis() },
) {
    val context = LocalContext.current
    val allRecords by repository.allRecords.collectAsState(emptyList())
    var metric by remember { mutableStateOf(ChartMetric.BLOOD_PRESSURE) }
    var range by remember { mutableStateOf(TimeRange.WEEK) }
    var sampleMode by remember { mutableStateOf(SampleMode.DAILY) }
    val sortedRecords = remember(allRecords) { allRecords.sortedBy { it.measuredAt } }
    // 跨过 0 点后回到页面就按新日期重算「近 7 天 / 近 30 天」的起点
    val today = rememberToday(clock)
    val startMillis = remember(range, today) { range.startMillis(clock()) }
    val rangeRecords =
        remember(sortedRecords, startMillis) {
            sortedRecords.filter { it.measuredAt >= startMillis }
        }
    val samples =
        remember(sampleMode, rangeRecords) {
            sampleMode.grouping?.let { DailyAggregator.aggregate(rangeRecords, it) } ?: rangeRecords
        }
    val dark = isSystemInDarkTheme()
    val chartBundle =
        remember(metric, samples, dark, sampleMode) {
            buildChartBundle(metric, samples, dark, sampleMode.grouping)
        }
    val notes = remember(samples) { TrendAnalyzer.analyzeRecords(samples) }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "趋势",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "点开记录看单条解读",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(
                onClick = {
                    context.startActivity(
                        ChartFullscreenActivity.intent(context, metric, range),
                    )
                },
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(" 横屏全屏")
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ChartMetric.entries.forEach { item ->
                FilterChip(
                    selected = metric == item,
                    onClick = { metric = item },
                    label = { ChipLabel(item.label) },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TimeRange.entries.forEach { item ->
                FilterChip(
                    selected = range == item,
                    onClick = { range = item },
                    label = { ChipLabel(item.label) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SampleMode.entries.forEach { item ->
                        FilterChip(
                            selected = sampleMode == item,
                            onClick = { sampleMode = item },
                            label = {
                                ChipLabel(item.label, MaterialTheme.typography.labelSmall.fontSize)
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = samples.size.toString() + " 天 / " + rangeRecords.size + " 次",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (metric == ChartMetric.ALL && chartBundle.totalPoints > 0) {
                    SmallMultiplesChart(series = chartBundle.series, xAxis = chartBundle.xAxis)
                } else if (chartBundle.totalPoints < 2) {
                    val emptyText =
                        if (allRecords.isEmpty()) {
                            "去「记录」页填一条"
                        } else if (chartBundle.totalPoints == 0) {
                            "所选范围内没有" + metric.label + "数据"
                        } else {
                            "数据不足 2 条，无法绘制趋势"
                        }
                    VitalsLineChart(
                        series = emptyList(),
                        referenceLines = emptyList(),
                        sharedAxis = true,
                        axisUnit = "",
                        height = CHART_HEIGHT_DP,
                        emptyText = emptyText,
                    )
                } else {
                    VitalsLineChart(
                        series = chartBundle.series,
                        referenceLines = chartBundle.referenceLines,
                        sharedAxis = chartBundle.sharedAxis,
                        axisUnit = chartBundle.axisUnit,
                        height = CHART_HEIGHT_DP,
                        showValues = true,
                        fillBetweenSeries = metric == ChartMetric.BLOOD_PRESSURE,
                        xAxis = chartBundle.xAxis,
                    )
                }
                val timePointCount = chartBundle.timePointCount
                val missingDays = samples.size - timePointCount
                if (metric != ChartMetric.ALL && timePointCount > 0) {
                    val builder = StringBuilder()
                    builder.append(timePointCount.toString() + " 个时间点")
                    if (missingDays > 0) {
                        builder.append(" · " + missingDays + " 天没有" + metric.label + "数据")
                    }
                    Text(
                        text = builder.toString(),
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        StatsSection(chartBundle)
        Spacer(Modifier.height(14.dp))
        TrendSection(notes)
        Spacer(Modifier.height(10.dp))
        Text(
            text = HealthRules.DISCLAIMER,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun StatsSection(bundle: ChartBundle) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "区间统计",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(8.dp))
            val rows =
                bundle.series.mapNotNull { series ->
                    StatsCalculator.of(series.points.map { it.value })?.let { series to it }
                }
            if (rows.isEmpty()) {
                Text(
                    text = "当前范围内没有该指标数据",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                rows.forEachIndexed { index, pair ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                    StatsRow(pair.first, pair.second)
                }
            }
        }
    }
}

@Composable
private fun StatsRow(
    series: ChartSeries,
    stats: IntervalStats,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .background(series.color, CircleShape),
            )
            Text(
                text = series.name,
                modifier = Modifier.padding(start = 6.dp),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stats.count.toString() + " 次",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        // 窄屏 + 大字号下三列统计会横向溢出（最右列的数值与单位被拆行甚至裁掉），
        // 改用 FlowRow：放不下时整列换行，数字与单位保持完整。
        FlowRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StatItem("平均", HealthRules.formatOneDecimal(stats.average), series.unit)
            StatItem("最高", HealthRules.formatOneDecimal(stats.max), series.unit)
            StatItem("最低", HealthRules.formatOneDecimal(stats.min), series.unit)
        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String,
    unit: String,
) {
    Column {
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
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = unit,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun TrendSection(notes: List<TrendNote>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "近期变化",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(8.dp))
            if (notes.isEmpty()) {
                Text(
                    text = "所选范围内暂无数据",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                notes.forEach { note ->
                    val (color, marker) =
                        when (note.direction) {
                            TrendDirection.RISING -> SeverityDanger to "↑"
                            TrendDirection.FALLING -> SeverityAttention to "↓"
                            TrendDirection.STABLE -> SeverityNormal to "→"
                            TrendDirection.INSUFFICIENT ->
                                MaterialTheme.colorScheme.onSurfaceVariant to "·"
                        }
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = marker,
                            modifier = Modifier.padding(end = 6.dp),
                            color = color,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = note.title + "：" + note.message,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipLabel(
    text: String,
    fontSize: TextUnit = TextUnit.Unspecified,
) {
    Text(text = text, fontSize = fontSize)
}
