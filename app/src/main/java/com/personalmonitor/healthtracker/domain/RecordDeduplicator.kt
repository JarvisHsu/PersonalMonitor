package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity

object RecordDeduplicator {
    data class Result(
        val unique: List<VitalsRecordEntity>,
        val duplicatesSkipped: Int,
    )

    fun identityKey(record: VitalsRecordEntity): String =
        keyOf(record.measuredAt, record.systolic, record.diastolic, record.pulse, record.weightKg)

    fun keyOf(
        measuredAt: Long?,
        systolic: Int?,
        diastolic: Int?,
        pulse: Int?,
        weightKg: Double?,
    ): String = "$measuredAt|$systolic|$diastolic|$pulse|$weightKg"

    fun dedupe(
        existing: List<VitalsRecordEntity>,
        incoming: List<VitalsRecordEntity>,
    ): Result {
        val seen = existing.map { identityKey(it) }.toMutableSet()
        val unique = ArrayList<VitalsRecordEntity>()
        var duplicatesSkipped = 0
        for (record in incoming) {
            if (seen.add(identityKey(record))) {
                unique.add(record)
            } else {
                duplicatesSkipped++
            }
        }
        return Result(unique, duplicatesSkipped)
    }
}
