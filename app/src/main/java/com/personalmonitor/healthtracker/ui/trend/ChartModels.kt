package com.personalmonitor.healthtracker.ui.trend

import androidx.compose.ui.graphics.Color
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.DailyAggregator
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.chart.ChartPoint
import com.personalmonitor.healthtracker.ui.chart.ChartSeries
import com.personalmonitor.healthtracker.ui.chart.ReferenceLine
import com.personalmonitor.healthtracker.ui.theme.SeverityDanger
import com.personalmonitor.healthtracker.ui.theme.SeverityNormal

enum class ChartMetric(
    val label: String,
) {
    SYSTOLIC("高压"),
    DIASTOLIC("低压"),
    BLOOD_PRESSURE("血压"),
    PULSE("脉搏"),
    WEIGHT("体重"),
    ALL("全部"),
}

enum class SampleMode(
    val label: String,
    val shortLabel: String,
) {
    DAILY("按天", "天"),
    WEEKLY("按周", "周"),
    MONTHLY("按月", "月"),
    ALL("所有测量", "原始"),
    ;

    val grouping: DailyAggregator.Grouping?
        get() =
            when (this) {
                DAILY -> DailyAggregator.Grouping.DAY
                WEEKLY -> DailyAggregator.Grouping.WEEK
                MONTHLY -> DailyAggregator.Grouping.MONTH
                ALL -> null
            }
}

enum class TimeRange(
    val label: String,
) {
    WEEK("近 7 天"),
    MONTH("近 30 天"),
    ALL("全部"),
    ;

    fun startMillis(now: Long = System.currentTimeMillis()): Long =
        when (this) {
            WEEK -> TimeUtils.daysAgoStart(7L, now)
            MONTH -> TimeUtils.daysAgoStart(30L, now)
            ALL -> Long.MIN_VALUE
        }
}

data class ChartBundle(
    val series: List<ChartSeries>,
    val sharedAxis: Boolean,
    val axisUnit: String,
    val referenceLines: List<ReferenceLine>,
) {
    val totalPoints: Int
        get() = series.sumOf { it.points.size }

    val timePointCount: Int
        get() =
            series
                .flatMap { chartSeries -> chartSeries.points.map { it.time } }
                .distinct()
                .size
}

val ColorSystolic: Color = Color(0xFFC62828)
val ColorDiastolic: Color = Color(0xFFEF6C00)
val ColorPulse: Color = Color(0xFF6A1B9A)
val ColorWeight: Color = Color(0xFF1565C0)
private val DarkColorSystolic: Color = Color(0xFFEF5350)
private val DarkColorDiastolic: Color = Color(0xFFFFA726)
private val DarkColorPulse: Color = Color(0xFFAB47BC)
private val DarkColorWeight: Color = Color(0xFF42A5F5)

fun buildChartBundle(
    metric: ChartMetric,
    records: List<VitalsRecordEntity>,
    dark: Boolean = false,
): ChartBundle {
    fun seriesOf(
        name: String,
        color: Color,
        unit: String,
        value: (VitalsRecordEntity) -> Double?,
    ): ChartSeries {
        val points =
            records.mapNotNull { record ->
                value(record)?.let { ChartPoint(record.measuredAt, it) }
            }
        return ChartSeries(name, color, points, unit)
    }

    val systolic = seriesOf("高压", if (dark) DarkColorSystolic else ColorSystolic, "mmHg") { it.systolic?.toDouble() }
    val diastolic =
        seriesOf("低压", if (dark) DarkColorDiastolic else ColorDiastolic, "mmHg") { it.diastolic?.toDouble() }
    val pulse = seriesOf("脉搏", if (dark) DarkColorPulse else ColorPulse, "次/分") { it.pulse?.toDouble() }
    val weight = seriesOf("体重", if (dark) DarkColorWeight else ColorWeight, "kg") { it.weightKg }
    val systolicReferenceLines =
        listOf(
            ReferenceLine(120.0, "收缩压 120", SeverityNormal),
            ReferenceLine(140.0, "收缩压 140", SeverityDanger),
        )
    return when (metric) {
        ChartMetric.SYSTOLIC ->
            ChartBundle(
                listOf(systolic),
                true,
                "mmHg",
                systolicReferenceLines,
            )

        ChartMetric.DIASTOLIC ->
            ChartBundle(
                listOf(diastolic),
                true,
                "mmHg",
                listOf(
                    ReferenceLine(80.0, "舒张压 80", SeverityNormal),
                    ReferenceLine(90.0, "舒张压 90", SeverityDanger),
                ),
            )

        ChartMetric.BLOOD_PRESSURE ->
            ChartBundle(
                listOf(systolic, diastolic),
                true,
                "mmHg",
                listOf(
                    ReferenceLine(140.0, "收缩压 140", SeverityDanger),
                    ReferenceLine(90.0, "舒张压 90", SeverityDanger),
                    ReferenceLine(120.0, "", SeverityNormal),
                    ReferenceLine(80.0, "", SeverityNormal),
                ),
            )

        ChartMetric.PULSE ->
            ChartBundle(
                listOf(pulse),
                true,
                "次/分",
                listOf(
                    ReferenceLine(60.0, "下限 60", SeverityNormal),
                    ReferenceLine(100.0, "上限 100", SeverityDanger),
                ),
            )

        ChartMetric.WEIGHT ->
            ChartBundle(
                listOf(weight),
                true,
                "kg",
                emptyList(),
            )

        ChartMetric.ALL ->
            ChartBundle(
                listOf(systolic, diastolic, pulse, weight),
                false,
                "",
                emptyList(),
            )
    }
}
