package com.personalmonitor.healthtracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 个人档案。全库只保存一行（[SINGLETON_ID]），身高用于计算 BMI。
 */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "height_cm") val heightCm: Double,
) {
    companion object {
        const val SINGLETON_ID: Int = 1
    }
}
