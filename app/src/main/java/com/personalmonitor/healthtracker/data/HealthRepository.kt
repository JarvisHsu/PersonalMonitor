package com.personalmonitor.healthtracker.data

import com.personalmonitor.healthtracker.domain.update.DataBaseline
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

    /** 安装前导出 JSON 备份 / 启动校验用：一次性拿全部记录（按主键升序）。 */
    suspend fun getAllRecords(): List<VitalsRecordEntity> = recordDao.getAll()

    /**
     * 当前数据的升级基线：条数、历史区间端点、各指标非空计数。
     *
     * 全部由 SQL 聚合查询得出，不把具体读数带进 SharedPreferences。
     */
    suspend fun dataBaseline(
        versionName: String,
        versionCode: Int,
        now: Long = System.currentTimeMillis(),
    ): DataBaseline =
        DataBaseline(
            recordCount = recordDao.count(),
            earliestMeasuredAt = recordDao.earliestMeasuredAt(),
            latestMeasuredAt = recordDao.latestMeasuredAt(),
            systolicCount = recordDao.systolicCount(),
            diastolicCount = recordDao.diastolicCount(),
            pulseCount = recordDao.pulseCount(),
            weightCount = recordDao.weightCount(),
            capturedAt = now,
            appVersionName = versionName,
            appVersionCode = versionCode,
        )
}
