package com.personalmonitor.healthtracker.data

import kotlinx.coroutines.flow.Flow

/**
 * 数据访问的统一出口：把两个 DAO 的 Flow / suspend 查询收敛成 UI 需要的形状。
 */
class HealthRepository(
    private val profileDao: ProfileDao,
    private val recordDao: VitalsRecordDao,
) {
    val profile: Flow<ProfileEntity?> = profileDao.observe()
    val allRecords: Flow<List<VitalsRecordEntity>> = recordDao.observeAll()
    val latestRecord: Flow<VitalsRecordEntity?> = recordDao.observeLatest()

    fun recordsBetween(
        from: Long,
        to: Long,
    ): Flow<List<VitalsRecordEntity>> = recordDao.observeRange(from, to)

    suspend fun getProfile(): ProfileEntity? = profileDao.get()

    suspend fun saveProfile(
        name: String,
        heightCm: Double,
    ) {
        profileDao.upsert(ProfileEntity(ProfileEntity.SINGLETON_ID, name, heightCm))
    }

    suspend fun addRecord(record: VitalsRecordEntity): Long = recordDao.insert(record)

    suspend fun addRecords(records: List<VitalsRecordEntity>) {
        if (records.isNotEmpty()) recordDao.insertAll(records)
    }

    suspend fun updateRecord(record: VitalsRecordEntity) {
        recordDao.update(record)
    }

    /** 清空后整体写入（备份「覆盖导入」），在 DAO 层是一个事务。 */
    suspend fun replaceRecords(records: List<VitalsRecordEntity>) {
        recordDao.replaceAll(records)
    }

    suspend fun deleteRecord(id: Long) {
        recordDao.deleteById(id)
    }

    suspend fun recordCount(): Int = recordDao.count()
}
