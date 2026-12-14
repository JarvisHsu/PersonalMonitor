package com.personalmonitor.healthtracker.data.update

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.update.DataBaseline
import com.personalmonitor.healthtracker.domain.update.UpgradeBaselineCheck
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 新版本首次启动的基线守卫：正常清基线、异常报警、无基线不打扰。
 *
 * 「旧基线存在但当前库为空」在这里用真实 Room 空表验证，确保不是只靠纯函数测试。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpgradeBaselineGuardTest {
    private lateinit var context: Context
    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository
    private lateinit var prefs: UpdatePrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, HealthDatabase::class.java)
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .allowMainThreadQueries()
                .build()
        repository = HealthRepository(database.profileDao(), database.vitalsRecordDao())
        prefs = UpdatePrefs(context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `升级后数据正常时清除基线`() {
        runBlocking {
            repository.addRecords(listOf(record(day = 1), record(day = 2), record(day = 3)))
            val baseline = repository.dataBaseline(versionName = "1.8.3", versionCode = 19)
            prefs.saveBaseline(baseline)
            prefs.saveBackupPath("Download/PersonalMonitor/auto-backup-1.8.3-x.json")

            val alert = UpgradeBaselineGuard.verifyAfterStartup(context, repository, "1.8.4", 20)

            assertNull(alert)
            assertNull(prefs.baseline())
            assertNull(prefs.backupPath())
        }
    }

    @Test
    fun `旧基线存在但当前库为空时报警而不是静默`() {
        prefs.saveBaseline(
            DataBaseline(
                recordCount = 3,
                earliestMeasuredAt = DAY_1,
                latestMeasuredAt = DAY_3,
                systolicCount = 3,
                diastolicCount = 3,
                pulseCount = 3,
                weightCount = 3,
            ),
        )
        prefs.saveBackupPath("Download/PersonalMonitor/auto-backup-1.8.3-x.json")

        val alert = runBlocking { UpgradeBaselineGuard.verifyAfterStartup(context, repository, "1.8.4", 20) }

        assertNotNull(alert)
        assertEquals(UpgradeBaselineCheck.ANOMALY_MESSAGE, alert?.message)
        assertTrue(alert?.detail.orEmpty().contains("现在 0 条"))
        assertEquals("Download/PersonalMonitor/auto-backup-1.8.3-x.json", alert?.backupPath)
        // 异常时保留基线，用户恢复数据后下次启动还能继续校验
        assertNotNull(prefs.baseline())
    }

    @Test
    fun `没有基线时返回 null`() {
        val alert = runBlocking { UpgradeBaselineGuard.verifyAfterStartup(context, repository, "1.8.4", 20) }

        assertNull(alert)
    }

    private fun record(day: Int): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = DAY_1 + (day - 1L) * DAY_MILLIS,
            systolic = 120,
            diastolic = 80,
            pulse = 70,
            weightKg = 70.0,
            createdAt = DAY_1,
        )

    private companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val DAY_1 = 1_700_000_000_000L
        const val DAY_3 = DAY_1 + 2 * DAY_MILLIS
    }
}
