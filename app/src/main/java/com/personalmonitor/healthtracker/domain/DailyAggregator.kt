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

    fun aggregate(
        records: List<VitalsRecordEntity>,
        grouping: Grouping = Grouping.DAY,
    ): List<VitalsRecordEntity> {
        if (records.isEmpty()) {
            return emptyList()
        }
        val grouped = records.groupBy { groupKey(it.measuredAt, grouping) }
        return grouped.toSortedMap().map { pickRepresentative(it.value) }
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
}
