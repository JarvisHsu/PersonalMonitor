package com.personalmonitor.healthtracker.ui.chart

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.domain.DailyAggregator
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import com.personalmonitor.healthtracker.ui.trend.ChartMetric
import com.personalmonitor.healthtracker.ui.trend.SampleMode
import com.personalmonitor.healthtracker.ui.trend.TimeRange
import com.personalmonitor.healthtracker.ui.trend.buildChartBundle

/**
 * 横屏全屏小多图每行的绘图带高度（dp）。
 *
 * 120dp 扣掉 Canvas 内顶部数值标签（约 12dp）与上下留白后仍有约 104dp，
 * 满足「横屏每个子图绘图带 ≥ 100dp」；测试直接锁住这个常量与实测高度。
 */
internal const val FULLSCREEN_CHART_ROW_HEIGHT_DP = 120

class ChartFullscreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = HealthDatabase.get(applicationContext)
        val repository = HealthRepository(database.profileDao(), database.vitalsRecordDao())
        val extraMetric = this.intent.getStringExtra(EXTRA_METRIC)
        val metric =
            extraMetric?.let { name -> ChartMetric.entries.firstOrNull { it.name == name } }
                ?: ChartMetric.BLOOD_PRESSURE
        val extraRange = this.intent.getStringExtra(EXTRA_RANGE)
        val range =
            extraRange?.let { name -> TimeRange.entries.firstOrNull { it.name == name } }
                ?: TimeRange.WEEK
        setContent {
            PersonalMonitorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    FullscreenChart(repository, metric, range) { finish() }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_METRIC = "metric"
        private const val EXTRA_RANGE = "range"

        fun intent(
            context: Context,
            metric: ChartMetric,
            range: TimeRange,
        ): Intent {
            val intent = Intent(context, ChartFullscreenActivity::class.java)
            intent.putExtra(EXTRA_METRIC, metric.name)
            intent.putExtra(EXTRA_RANGE, range.name)
            return intent
        }
    }
}

@Composable
private fun FullscreenChart(
    repository: HealthRepository,
    initialMetric: ChartMetric,
    initialRange: TimeRange,
    onClose: () -> Unit,
) {
    val allRecords by repository.allRecords.collectAsState(emptyList())
    var metric by remember { mutableStateOf(initialMetric) }
    var range by remember { mutableStateOf(initialRange) }
    var sampleMode by remember { mutableStateOf(SampleMode.DAILY) }
    val sortedRecords = remember(allRecords) { allRecords.sortedBy { it.measuredAt } }
    val rangeStart = remember(range) { range.startMillis() }
    val filteredRecords =
        remember(sortedRecords, rangeStart) {
            sortedRecords.filter { it.measuredAt >= rangeStart }
        }
    val aggregatedRecords =
        remember(sampleMode, filteredRecords) {
            val grouping = sampleMode.grouping
            if (grouping != null) DailyAggregator.aggregate(filteredRecords, grouping) else filteredRecords
        }
    val dark = isSystemInDarkTheme()
    val chartBundle =
        remember(metric, aggregatedRecords, dark, sampleMode) {
            buildChartBundle(metric, aggregatedRecords, dark, sampleMode.grouping)
        }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChartMetric.entries.forEach { item ->
                FilterChip(
                    selected = metric == item,
                    onClick = { metric = item },
                    label = {
                        Text(
                            text = item.label,
                            softWrap = false,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            Spacer(Modifier.weight(1.0f))
            TimeRange.entries.forEach { item ->
                FilterChip(
                    selected = range == item,
                    onClick = { range = item },
                    label = {
                        Text(
                            text = item.label,
                            softWrap = false,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            SampleMode.entries.forEach { item ->
                FilterChip(
                    selected = sampleMode == item,
                    onClick = { sampleMode = item },
                    label = {
                        Text(
                            text = item.shortLabel,
                            softWrap = false,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (metric == ChartMetric.ALL && chartBundle.totalPoints > 0) {
            SmallMultiplesChart(
                series = chartBundle.series,
                modifier = Modifier.fillMaxWidth().weight(1.0f),
                // 每个子图固定 120dp 绘图带：4 行约 600dp，横屏一屏放不下，
                // 正好用纵向滚动查看，不再把 4 行压进一屏。
                rowHeight = FULLSCREEN_CHART_ROW_HEIGHT_DP,
                xAxis = chartBundle.xAxis,
            )
        } else if (chartBundle.totalPoints < 2) {
            VitalsLineChart(
                series = emptyList(),
                referenceLines = emptyList(),
                sharedAxis = true,
                axisUnit = "",
                modifier = Modifier.fillMaxWidth().weight(1.0f),
                emptyText =
                    if (allRecords.isEmpty()) {
                        "去「记录」页填一条"
                    } else {
                        "所选范围内" + metric.label + "数据不足 2 条"
                    },
                fillHeight = true,
            )
        } else {
            VitalsLineChart(
                series = chartBundle.series,
                referenceLines = chartBundle.referenceLines,
                sharedAxis = chartBundle.sharedAxis,
                axisUnit = chartBundle.axisUnit,
                modifier = Modifier.fillMaxWidth().weight(1.0f),
                showValues = true,
                fillHeight = true,
                xAxis = chartBundle.xAxis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text =
                    metric.label + " · " + range.label + " · " + sampleMode.label + " · " +
                        chartBundle.timePointCount + " 个时间点",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}
