package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity

object DailyAggregator {
    enum class Grouping(
        val label: String,
    ) {
        DAY("按天"),
        WEEK("按周"),
        MONTH("按月"),
    }

    /**
     * 按 [grouping] 分桶，每桶产出一条记录。
     *
     * 代表值的口径：
     * - 收缩压 / 舒张压沿用「桶内收缩压最高的一条」，保持原有的保守展示口径；
     * - 脉搏、体重不再复用那条代表记录，而是分别取桶内**最晚一条有该指标**的记录，
     *   否则「早上量血压、晚上称体重」时体重会被整条丢掉（趋势图里整个体重列消失）。
     */
    fun aggregate(
        records: List<VitalsRecordEntity>,
        grouping: Grouping = Grouping.DAY,
    ): List<VitalsRecordEntity> {
        if (records.isEmpty()) {
            return emptyList()
        }
        val grouped = records.groupBy { groupKey(it.measuredAt, grouping) }
        return grouped.toSortedMap().map { (_, bucket) -> mergeBucket(bucket) }
    }

    fun groupKey(
        epochMillis: Long,
        grouping: Grouping,
    ): String {
        val date = TimeUtils.toLocalDateTime(epochMillis).toLocalDate()
        return when (grouping) {
            Grouping.DAY -> date.toString()
            Grouping.WEEK -> "W" + date.minusDays((date.dayOfWeek.value - 1).toLong())
            Grouping.MONTH -> "${date.year}-${date.monthValue.toString().padStart(2, '0')}"
        }
    }

    /**
     * 聚合桶在横轴上的标签：按天 = 日期（月-日）、按周 = 该周周一的日期（月-日）、按月 = `yyyy-MM`。
     * 只取桶的归属日期，与桶内代表记录实际测在几点无关。
     */
    fun bucketLabel(
        epochMillis: Long,
        grouping: Grouping,
    ): String {
        val date = TimeUtils.toLocalDateTime(epochMillis).toLocalDate()
        return when (grouping) {
            Grouping.DAY -> TimeUtils.formatMonthDay(epochMillis)
            Grouping.WEEK -> {
                val monday = date.minusDays((date.dayOfWeek.value - 1).toLong())
                TimeUtils.formatMonthDay(TimeUtils.toEpochMillis(monday.atStartOfDay()))
            }
            Grouping.MONTH -> "${date.year}-${date.monthValue.toString().padStart(2, '0')}"
        }
    }

    /**
     * 收缩压 / 舒张压的代表记录：优先取收缩压最高（同级再比舒张压与测量时间）的一条；
     * 整桶都没有收缩压时退化为最晚测量的一条。
     */
    fun pickRepresentative(dayRecords: List<VitalsRecordEntity>): VitalsRecordEntity {
        require(dayRecords.isNotEmpty()) { "dayRecords 不能为空" }
        val withSystolic = dayRecords.filter { it.systolic != null }
        if (withSystolic.isNotEmpty()) {
            return withSystolic.maxWithOrNull(
                compareBy<VitalsRecordEntity> { it.systolic }
                    .thenBy { it.diastolic }
                    .thenBy { it.measuredAt },
            )!!
        }
        return dayRecords.maxByOrNull { it.measuredAt }!!
    }

    /**
     * 把同一桶里分散在不同记录上的指标合并到一条记录上：血压取 [pickRepresentative]，
     * 脉搏 / 体重各自取桶内最晚一条有该指标的记录。时间戳与时段标签沿用代表记录。
     */
    private fun mergeBucket(bucket: List<VitalsRecordEntity>): VitalsRecordEntity {
        val representative = pickRepresentative(bucket)
        val latestPulse = bucket.filter { it.pulse != null }.maxByOrNull { it.measuredAt }
        val latestWeight = bucket.filter { it.weightKg != null }.maxByOrNull { it.measuredAt }
        return representative.copy(
            pulse = latestPulse?.pulse ?: representative.pulse,
            weightKg = latestWeight?.weightKg ?: representative.weightKg,
        )
    }
}
