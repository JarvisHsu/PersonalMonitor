package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import kotlin.math.abs

object TrendAnalyzer {
    const val BP_THRESHOLD = 5.0
    const val PULSE_THRESHOLD = 5.0
    const val WEIGHT_THRESHOLD = 1.0
    private const val CONSECUTIVE_LIMIT = 3

    fun analyze(
        title: String,
        values: List<Double>,
        threshold: Double,
        unit: String,
    ): TrendNote {
        val size = values.size
        if (size < 2) {
            return TrendNote(title, TrendDirection.INSUFFICIENT, 0.0, size, "记录不足 2 次，暂不判断趋势")
        }
        val delta = values.last() - values.first()
        var rise = 1
        var fall = 1
        for (i in size - 1 downTo 1) {
            val step = values[i] - values[i - 1]
            if (step > 0.0) {
                if (fall > 1) break
                rise++
            } else {
                if (step >= 0.0 || rise > 1) break
                fall++
            }
        }
        val absDelta = abs(delta)
        val absText = HealthRules.formatOneDecimal(absDelta)
        if (rise >= CONSECUTIVE_LIMIT) {
            return TrendNote(title, TrendDirection.RISING, delta, size, "最近连续 $rise 次上升，累计上升 $absText$unit")
        }
        if (fall >= CONSECUTIVE_LIMIT) {
            return TrendNote(title, TrendDirection.FALLING, delta, size, "最近连续 $fall 次下降，累计下降 $absText$unit")
        }
        if (absDelta >= threshold) {
            return TrendNote(
                title,
                if (delta > 0.0) TrendDirection.RISING else TrendDirection.FALLING,
                delta,
                size,
                "较区间内首次" + (if (delta > 0.0) "上升" else "下降") + " " + absText + unit + "，共 " + size + " 次记录",
            )
        }
        return TrendNote(
            title,
            TrendDirection.STABLE,
            delta,
            size,
            "共 " + size + " 次记录，波动幅度小于 " + HealthRules.formatOneDecimal(threshold) + unit,
        )
    }

    fun analyzeRecords(records: List<VitalsRecordEntity>): List<TrendNote> {
        if (records.isEmpty()) return emptyList()
        val notes = ArrayList<TrendNote>()
        val systolicValues = records.mapNotNull { it.systolic?.toDouble() }
        if (systolicValues.isNotEmpty()) {
            notes.add(analyze("高压", systolicValues, BP_THRESHOLD, " mmHg"))
        }
        val diastolicValues = records.mapNotNull { it.diastolic?.toDouble() }
        if (diastolicValues.isNotEmpty()) {
            notes.add(analyze("低压", diastolicValues, BP_THRESHOLD, " mmHg"))
        }
        val pulseValues = records.mapNotNull { it.pulse?.toDouble() }
        if (pulseValues.isNotEmpty()) {
            notes.add(analyze("脉搏", pulseValues, PULSE_THRESHOLD, " 次/分"))
        }
        val weightValues = records.mapNotNull { it.weightKg }
        if (weightValues.isNotEmpty()) {
            notes.add(analyze("体重", weightValues, WEIGHT_THRESHOLD, " kg"))
        }
        return notes
    }
}
