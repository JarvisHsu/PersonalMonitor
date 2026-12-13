package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.llm.ParsedRecord

object RecordBatchImporter {
    fun partition(records: List<VitalsRecordEntity>): BatchPartition {
        val accepted = ArrayList<VitalsRecordEntity>()
        val rejected = ArrayList<String>()
        for (record in records) {
            val validation =
                VitalsValidator.validate(
                    record.systolic,
                    record.diastolic,
                    record.pulse,
                    record.weightKg,
                )
            when (validation) {
                is VitalsValidator.Result.Error ->
                    rejected.add(
                        TimeUtils.formatFull(record.measuredAt) + "：" + validation.message,
                    )

                VitalsValidator.Result.Ok -> accepted.add(record)
            }
        }
        return BatchPartition(accepted, rejected)
    }

    fun fromParsed(
        records: List<ParsedRecord>,
        now: Long = System.currentTimeMillis(),
    ): List<VitalsRecordEntity> {
        val valid = records.filter { it.isValid && it.measuredAt != null }
        return valid.map {
            VitalsRecordEntity(
                measuredAt = it.measuredAt!!,
                systolic = it.systolic,
                diastolic = it.diastolic,
                pulse = it.pulse,
                weightKg = it.weightKg,
                createdAt = now,
            )
        }
    }
}

data class BatchPartition(
    val accepted: List<VitalsRecordEntity>,
    val rejected: List<String>,
)
