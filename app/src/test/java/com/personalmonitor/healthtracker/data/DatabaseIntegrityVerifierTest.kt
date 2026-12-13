package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 迁移后逐值校验：[DatabaseIntegrityVerifier] 必须能发现「少一条」「改一个值」，
 * 并且在数据完整时保持安静。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseIntegrityVerifierTest {
    private lateinit var context: Context
    private lateinit var databaseFile: File
    private lateinit var database: HealthDatabase
    private lateinit var snapshot: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        databaseFile = context.getDatabasePath(HealthDatabase.DB_NAME)
        HealthDatabase.instanceOrNull()?.close()
        HealthDatabase.clearInstance()
        V1DatabaseFactory.deleteDatabaseFiles(databaseFile)
        deleteSnapshots()
        V1DatabaseFactory.create(context, databaseFile, recordCount = 2)

        database = HealthDatabase.get(context)
        snapshot = requireNotNull(HealthDatabase.consumeUpgradeSnapshot()) { "应先有升级前快照" }
        // 触发真实迁移，之后的校验对象就是 v2 的 Room。
        runBlocking(Dispatchers.IO) { database.vitalsRecordDao().count() }
    }

    @After
    fun tearDown() {
        database.close()
        HealthDatabase.clearInstance()
        V1DatabaseFactory.deleteDatabaseFiles(databaseFile)
        deleteSnapshots()
    }

    @Test
    fun `数据一致时校验通过`() {
        runBlocking(Dispatchers.IO) {
            DatabaseIntegrityVerifier(snapshot).verify(database)
        }
    }

    @Test
    fun `迁移后少一条记录时校验失败`() {
        val firstId =
            runBlocking(Dispatchers.IO) {
                database
                    .vitalsRecordDao()
                    .getAll()
                    .first()
                    .id
            }
        runBlocking(Dispatchers.IO) { database.vitalsRecordDao().deleteById(firstId) }

        val error =
            assertThrows(IntegrityMismatchException::class.java) {
                runBlocking(Dispatchers.IO) {
                    DatabaseIntegrityVerifier(snapshot).verify(database)
                }
            }

        assertTrue(
            "异常应指出条数不一致，实际=${error.message}",
            error.message.orEmpty().contains("记录条数不一致"),
        )
    }

    @Test
    fun `迁移后某个数值被改动时校验失败`() {
        runBlocking(Dispatchers.IO) {
            val record = database.vitalsRecordDao().getAll().first()
            database.vitalsRecordDao().update(record.copy(systolic = (record.systolic ?: 0) + 10))
        }

        val error =
            assertThrows(IntegrityMismatchException::class.java) {
                runBlocking(Dispatchers.IO) {
                    DatabaseIntegrityVerifier(snapshot).verify(database)
                }
            }

        assertTrue(
            "异常应指出具体字段，实际=${error.message}",
            error.message.orEmpty().contains("systolic"),
        )
    }

    @Test
    fun `迁移后档案被改动时校验失败`() {
        runBlocking(Dispatchers.IO) {
            val profile = requireNotNull(database.profileDao().get())
            database.profileDao().upsert(profile.copy(name = "Tester-Changed"))
        }

        val error =
            assertThrows(IntegrityMismatchException::class.java) {
                runBlocking(Dispatchers.IO) {
                    DatabaseIntegrityVerifier(snapshot).verify(database)
                }
            }

        assertTrue(
            "异常应指出档案字段，实际=${error.message}",
            error.message.orEmpty().contains("profile.name"),
        )
    }

    @Test
    fun `快照文件不存在时抛校验异常而不是误报数据不一致`() {
        val missing = File(databaseFile.parentFile, "health.db.pre-v1-20990101-000000")

        val error =
            assertThrows(IntegrityVerificationException::class.java) {
                runBlocking(Dispatchers.IO) {
                    DatabaseIntegrityVerifier(missing).verify(database)
                }
            }

        assertTrue(
            "应说明快照打不开，实际=${error.message}",
            error.message.orEmpty().contains("快照不存在"),
        )
    }

    private fun deleteSnapshots() {
        (databaseFile.parentFile?.listFiles() ?: emptyArray())
            .filter { it.name.startsWith("health.db.pre-") }
            .forEach { it.delete() }
    }
}
