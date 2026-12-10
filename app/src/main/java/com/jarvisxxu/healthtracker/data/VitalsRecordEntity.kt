package com.jarvisxxu.healthtracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一条体征记录。收缩压 / 舒张压 / 脉搏 / 体重允许为空，表示该次没有测这一项。
 */
@Entity(
    tableName = "vitals_record",
    indices = [Index(value = ["measured_at"])],
)
data class VitalsRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "measured_at") val measuredAt: Long,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val pulse: Int? = null,
    @ColumnInfo(name = "weight_kg") val weightKg: Double? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "period_tag") val periodTag: String? = null,
) {
    /** 至少填了血压 / 脉搏 / 体重中的一项才算有效记录。 */
    fun hasAnyValue(): Boolean =
        systolic != null || diastolic != null || pulse != null || weightKg != null
}
