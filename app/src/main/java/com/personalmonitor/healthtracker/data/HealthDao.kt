package com.personalmonitor.healthtracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): ProfileEntity?

    @Upsert
    suspend fun upsert(profile: ProfileEntity)
}

@Dao
interface VitalsRecordDao {
    @Query("SELECT * FROM vitals_record ORDER BY measured_at DESC, id DESC")
    fun observeAll(): Flow<List<VitalsRecordEntity>>

    @Query(
        "SELECT * FROM vitals_record WHERE measured_at >= :from AND measured_at <= :to " +
            "ORDER BY measured_at ASC, id ASC",
    )
    fun observeRange(
        from: Long,
        to: Long,
    ): Flow<List<VitalsRecordEntity>>

    @Query("SELECT * FROM vitals_record ORDER BY measured_at DESC, id DESC LIMIT 1")
    fun observeLatest(): Flow<VitalsRecordEntity?>

    @Insert
    suspend fun insert(record: VitalsRecordEntity): Long

    @Insert
    suspend fun insertAll(records: List<VitalsRecordEntity>): List<Long>

    @Update
    suspend fun update(record: VitalsRecordEntity)

    @Query("DELETE FROM vitals_record")
    suspend fun deleteAll()

    /**
     * 清空后整体写入，用于「恢复备份 → 覆盖导入」。
     *
     * 必须是 `@Transaction`：先删后插如果中途失败，用户会丢掉全部记录却拿不到新数据。
     */
    @Transaction
    suspend fun replaceAll(records: List<VitalsRecordEntity>) {
        deleteAll()
        if (records.isNotEmpty()) insertAll(records)
    }

    @Query("DELETE FROM vitals_record WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM vitals_record")
    suspend fun count(): Int

    /** 升级后基线比对用：历史区间端点（空表时返回 null）。 */
    @Query("SELECT MIN(measured_at) FROM vitals_record")
    suspend fun earliestMeasuredAt(): Long?

    @Query("SELECT MAX(measured_at) FROM vitals_record")
    suspend fun latestMeasuredAt(): Long?

    /** `COUNT(column)` 只统计非 NULL，正好是「该指标有值的条数」。 */
    @Query("SELECT COUNT(systolic) FROM vitals_record")
    suspend fun systolicCount(): Int

    @Query("SELECT COUNT(diastolic) FROM vitals_record")
    suspend fun diastolicCount(): Int

    @Query("SELECT COUNT(pulse) FROM vitals_record")
    suspend fun pulseCount(): Int

    @Query("SELECT COUNT(weight_kg) FROM vitals_record")
    suspend fun weightCount(): Int

    /** 升级后完整性校验用：按主键升序拿全部行，避免被 UI 的排序语义影响。 */
    @Query("SELECT * FROM vitals_record ORDER BY id ASC")
    suspend fun getAll(): List<VitalsRecordEntity>
}
