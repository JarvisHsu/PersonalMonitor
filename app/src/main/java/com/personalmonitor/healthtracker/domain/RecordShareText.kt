package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity

object RecordShareText {
    fun single(record: VitalsRecordEntity): String {
        val sb = StringBuilder()
        sb.append(TimeUtils.formatMonthDay(record.measuredAt))
        sb.append(" ")
        sb.append(TimeUtils.formatTime(record.measuredAt))
        val label = MeasurementPeriod.labelOf(record.periodTag)
        if (label != null) {
            sb.append("（")
            sb.append(label)
            sb.append("）")
        }
        return sb.toString() + "\n" + metricsOf(record)
    }

    fun day(
        records: List<VitalsRecordEntity>,
        dateTitle: String,
    ): String {
        if (records.isEmpty()) return ""
        if (records.size == 1) return single(records.first())
        val sorted = records.sortedBy { it.measuredAt }
        val sb = StringBuilder()
        sb.append(dateTitle)
        sb.append(" · 共 ")
        sb.append(sorted.size)
        sb.append(" 次\n")
        sorted.forEachIndexed { index, record ->
            if (index > 0) {
                sb.append('\n')
            }
            sb.append(TimeUtils.formatTime(record.measuredAt))
            val label = MeasurementPeriod.labelOf(record.periodTag)
            if (label != null) {
                sb.append("（")
                sb.append(label)
                sb.append("）")
            }
            sb.append("  ")
            sb.append(metricsOf(record))
        }
        return sb.toString()
    }

    fun metricsOf(record: VitalsRecordEntity): String {
        val parts = ArrayList<String>()
        if (record.systolic != null || record.diastolic != null) {
            val systolic = record.systolic?.toString() ?: ReportBuilder.PLACEHOLDER
            val diastolic = record.diastolic?.toString() ?: ReportBuilder.PLACEHOLDER
            parts.add("血压 $systolic/$diastolic mmHg")
        }
        record.pulse?.let { parts.add("脉搏 $it 次/分") }
        record.weightKg?.let { parts.add("体重 ${HealthRules.formatOneDecimal(it)} kg") }
        return if (parts.isEmpty()) "（无数据）" else parts.joinToString(" · ")
    }
}
