package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object ReportBuilder {
    const val PLACEHOLDER = "—"

    private val weekNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun build(
        profile: ProfileEntity,
        records: List<VitalsRecordEntity>,
        startMillis: Long,
        endMillis: Long,
        now: Long = System.currentTimeMillis(),
    ): ReportData {
        val from = minOf(startMillis, endMillis)
        val to = maxOf(startMillis, endMillis)
        val filtered = records.filter { it.measuredAt in from..to }
        val sorted = filtered.sortedWith(compareBy({ it.measuredAt }, { it.id }))

        fun toRow(record: VitalsRecordEntity): ReportRow {
            val weightKg = record.weightKg
            val bmi =
                if (weightKg != null && profile.heightCm > 0.0) {
                    HealthRules.bmi(weightKg, profile.heightCm)
                } else {
                    null
                }
            return ReportRow(
                measuredAt = record.measuredAt,
                systolic = record.systolic,
                diastolic = record.diastolic,
                pulse = record.pulse,
                weightKg = weightKg,
                bmi = bmi,
                periodTag = record.periodTag,
            )
        }

        val rows = sorted.map { toRow(it) }
        val aggregated = DailyAggregator.aggregate(sorted)
        val chartRows = aggregated.map { toRow(it) }
        val dayGroups =
            rows
                .groupBy { TimeUtils.formatDate(it.measuredAt) }
                .toSortedMap()
                .map { (dateKey, dayRows) -> ReportDayGroup(dateKey, groupTitle(dateKey), dayRows) }
        val stats =
            listOf(
                ReportStat("高压", "mmHg", StatsCalculator.of(rows.mapNotNull { it.systolic?.toDouble() })),
                ReportStat("低压", "mmHg", StatsCalculator.of(rows.mapNotNull { it.diastolic?.toDouble() })),
                ReportStat("脉搏", "次/分", StatsCalculator.of(rows.mapNotNull { it.pulse?.toDouble() })),
                ReportStat("体重", "kg", StatsCalculator.of(rows.mapNotNull { it.weightKg })),
            )
        return ReportData(
            name = profile.name,
            heightCm = profile.heightCm,
            startMillis = from,
            endMillis = to,
            generatedAt = now,
            rows = rows,
            chartRows = chartRows,
            dayGroups = dayGroups,
            stats = stats,
        )
    }

    private fun groupTitle(dateKey: String): String =
        runCatching {
            val date = LocalDate.parse(dateKey)
            "$date ${weekNames[date.dayOfWeek.value - 1]}"
        }.getOrDefault(dateKey)

    fun formatValue(value: String?): String = value ?: PLACEHOLDER

    fun systolicText(row: ReportRow): String = row.systolic?.toString() ?: PLACEHOLDER

    fun diastolicText(row: ReportRow): String = row.diastolic?.toString() ?: PLACEHOLDER

    fun pulseText(row: ReportRow): String = row.pulse?.toString() ?: PLACEHOLDER

    fun weightText(row: ReportRow): String = row.weightKg?.let { HealthRules.formatOneDecimal(it) } ?: PLACEHOLDER

    fun bmiText(row: ReportRow): String = row.bmi?.let { HealthRules.formatOneDecimal(it) } ?: PLACEHOLDER

    fun fileName(
        startMillis: Long,
        endMillis: Long,
        now: Long = System.currentTimeMillis(),
    ): String =
        "血压体重记录_" +
            TimeUtils.formatDate(startMillis).replace("-", "") + "-" +
            TimeUtils.formatDate(endMillis).replace("-", "") + "_" +
            TimeUtils.formatTime(now).replace(":", "") + ".png"
}

data class ReportData(
    val name: String,
    val heightCm: Double,
    val startMillis: Long,
    val endMillis: Long,
    val generatedAt: Long,
    val rows: List<ReportRow>,
    val chartRows: List<ReportRow>,
    val dayGroups: List<ReportDayGroup>,
    val stats: List<ReportStat>,
) {
    val isEmpty: Boolean
        get() = rows.isEmpty()

    val recordCount: Int
        get() = rows.size

    /** 有记录的天数（按天聚合后的行数）。与 [daySpan] 不是一回事。 */
    val dayCount: Int
        get() = chartRows.size

    /**
     * 所选区间的自然日数，含首尾两天。
     *
     * 例如 12-07 到 12-13 应为 7 天，开始与结束是同一天时为 1 天。
     * 导出页的「覆盖 N 天」用这个值；[dayCount] 表示其中真正有记录的天数。
     */
    val daySpan: Int
        get() {
            val start = TimeUtils.toLocalDateTime(startMillis).toLocalDate()
            val end = TimeUtils.toLocalDateTime(endMillis).toLocalDate()
            return (ChronoUnit.DAYS.between(start, end).toInt() + 1).coerceAtLeast(1)
        }
}

data class ReportDayGroup(
    val dateKey: String,
    val title: String,
    val rows: List<ReportRow>,
)

data class ReportRow(
    val measuredAt: Long,
    val systolic: Int?,
    val diastolic: Int?,
    val pulse: Int?,
    val weightKg: Double?,
    val bmi: Double?,
    val periodTag: String? = null,
)

data class ReportStat(
    val label: String,
    val unit: String,
    val stats: IntervalStats?,
)

enum class ReportChart(
    val label: String,
    val unit: String,
) {
    ALL("全部", ""),
    BLOOD_PRESSURE("血压", "mmHg"),
    PULSE("脉搏", "次/分"),
    WEIGHT("体重", "kg"),
}
