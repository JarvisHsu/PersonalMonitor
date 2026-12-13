package com.personalmonitor.healthtracker.domain

object CsvExporter {
    private const val BOM = "\ufeff"

    fun build(data: ReportData): String {
        val sb =
            StringBuilder(
                "${BOM}日期,时间,时段,高压(mmHg),低压(mmHg),脉搏(次/分),体重(kg),BMI\n",
            )
        for (row in data.rows) {
            sb.append(TimeUtils.formatDate(row.measuredAt)).append(',')
            sb.append(TimeUtils.formatTime(row.measuredAt)).append(',')
            sb.append(escape(MeasurementPeriod.labelOf(row.periodTag) ?: "")).append(',')
            sb.append(row.systolic?.toString() ?: "").append(',')
            sb.append(row.diastolic?.toString() ?: "").append(',')
            sb.append(row.pulse?.toString() ?: "").append(',')
            sb.append(row.weightKg?.let { HealthRules.formatOneDecimal(it) } ?: "").append(',')
            sb.append(row.bmi?.let { HealthRules.formatOneDecimal(it) } ?: "")
            sb.append('\n')
        }
        return sb.toString()
    }

    fun fileName(
        startMillis: Long,
        endMillis: Long,
        now: Long = System.currentTimeMillis(),
    ): String =
        "血压体重记录_" +
            TimeUtils.formatDate(startMillis).replace("-", "") + "-" +
            TimeUtils.formatDate(endMillis).replace("-", "") + "_" +
            TimeUtils.formatTime(now).replace(":", "") + ".csv"

    private fun escape(value: String): String {
        if (value.isEmpty()) return ""
        if (!value.contains(',') && !value.contains('"') && !value.contains('\n')) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }
}
