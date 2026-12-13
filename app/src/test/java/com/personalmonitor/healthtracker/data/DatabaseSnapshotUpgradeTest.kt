package com.personalmonitor.healthtracker.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 「升级前自动快照」的端到端证明：真实 `health.db` 文件 + 真实 `HealthDatabase.get()` +
 * 真实 Room 迁移（第一次查询时触发）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseSnapshotUpgradeTest {
    private lateinit var context: Context
    private lateinit var databaseFile: File
    private var database: HealthDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        databaseFile = context.getDatabasePath(HealthDatabase.DB_NAME)
        closeDatabase()
        V1DatabaseFactory.deleteDatabaseFiles(databaseFile)
        deleteSnapshots()
    }

    @After
    fun tearDown() {
        closeDatabase()
        V1DatabaseFactory.deleteDatabaseFiles(databaseFile)
        deleteSnapshots()
    }

    @Test
    fun `升级前自动生成快照`() {
        V1DatabaseFactory.create(context, databaseFile, recordCount = 1)

        database = HealthDatabase.get(context)
        val snapshot = HealthDatabase.consumeUpgradeSnapshot()

        assertNotNull("v1 → v2 应先落一份升级前快照", snapshot)
        assertTrue("快照文件应存在", snapshot!!.isFile)
        assertTrue("快照大小应大于 0", snapshot.length() > 0)
        assertTrue(
            "快照命名应为 health.db.pre-v<旧版本>-<yyyyMMdd-HHmmss>，实际=${snapshot.name}",
            Regex("health\\.db\\.pre-v1-\\d{8}-\\d{6}").matches(snapshot.name),
        )
    }

    @Test
    fun `升级后快照里仍能读到原始条数与值`() {
        V1DatabaseFactory.create(context, databaseFile, recordCount = 2)

        database = HealthDatabase.get(context)
        val snapshot = requireNotNull(HealthDatabase.consumeUpgradeSnapshot())
        // 第一次查询会触发 Room 的 v1 → v2 迁移。
        assertEquals(2, runBlocking(Dispatchers.IO) { database!!.vitalsRecordDao().count() })

        SQLiteDatabase
            .openDatabase(snapshot.path, null, SQLiteDatabase.OPEN_READONLY)
            .use { raw ->
                raw
                    .rawQuery(
                        "SELECT measured_at, systolic, diastolic, pulse, weight_kg " +
                            "FROM vitals_record ORDER BY id",
                        null,
                    ).use { cursor ->
                        assertEquals("快照里应保留升级前的 2 条记录", 2, cursor.count)
                        cursor.moveToFirst()
                        assertEquals(1_700_000_000_000L, cursor.getLong(0))
                        assertEquals(126, cursor.getInt(1))
                        assertEquals(84, cursor.getInt(2))
                        assertEquals(71, cursor.getInt(3))
                        assertEquals(68.5, cursor.getDouble(4), 1.0E-9)
                        cursor.moveToNext()
                        assertEquals(118, cursor.getInt(1))
                        assertEquals(76, cursor.getInt(2))
                        assertEquals(64, cursor.getInt(3))
                        assertTrue("第二条没有体重，应为 NULL", cursor.isNull(4))
                    }
            }
    }

    @Test
    fun `快照失败时不打开数据库且不执行迁移`() {
        V1DatabaseFactory.create(context, databaseFile, recordCount = 1)
        val failingManager =
            DatabaseSnapshotManager(
                databaseFile = databaseFile,
                readVersion = { 1 },
                copyFile = { _, _ -> throw java.io.IOException("No space left on device") },
            )

        val error =
            assertThrows(SnapshotFailedException::class.java) {
                HealthDatabase.get(context, failingManager)
            }

        assertEquals(SnapshotFailedException.Reason.COPY_FAILED, error.reason)
        assertEquals("存储空间不足，暂无法升级，请清理后重试", error.userMessage)
        assertNull("快照失败后不应构建 Room 实例", HealthDatabase.instanceOrNull())
        assertEquals(emptyList<String>(), snapshotNames())

        SQLiteDatabase
            .openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY)
            .use { raw ->
                assertEquals("user_version 必须仍为旧值 1", 1, userVersion(raw))
                assertFalse(
                    "没有打开数据库就不应该执行 v1 → v2 迁移",
                    columns(raw, "vitals_record").contains("period_tag"),
                )
            }
    }

    @Test
    fun `首次安装没有旧库时不生成快照`() {
        database = HealthDatabase.get(context)

        assertNull(HealthDatabase.consumeUpgradeSnapshot())
        assertEquals(emptyList<String>(), snapshotNames())
    }

    @Test
    fun `启动守卫完成迁移并校验通过`() {
        V1DatabaseFactory.create(context, databaseFile, recordCount = 2)

        val result = runBlocking { DatabaseStartup.open(context) }

        assertTrue("启动应成功，实际=$result", result is DatabaseStartupResult.Ready)
        val opened = (result as DatabaseStartupResult.Ready).database
        database = opened
        assertEquals(2, runBlocking(Dispatchers.IO) { opened.vitalsRecordDao().count() })
        assertEquals(2, runBlocking(Dispatchers.IO) { opened.vitalsRecordDao().getAll().size })
        assertTrue("校验通过后快照仍应保留，供下一次升级/排障使用", snapshotNames().isNotEmpty())
    }

    private fun closeDatabase() {
        HealthDatabase.instanceOrNull()?.close()
        HealthDatabase.clearInstance()
    }

    private fun snapshotNames(): List<String> =
        (databaseFile.parentFile?.listFiles() ?: emptyArray())
            .map { it.name }
            .filter { it.startsWith("health.db.pre-") && !it.endsWith("-wal") && !it.endsWith("-shm") }

    private fun deleteSnapshots() {
        (databaseFile.parentFile?.listFiles() ?: emptyArray())
            .filter { it.name.startsWith("health.db.pre-") }
            .forEach { it.delete() }
    }

    private fun userVersion(raw: SQLiteDatabase): Int =
        raw.rawQuery("PRAGMA user_version", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    private fun columns(
        raw: SQLiteDatabase,
        table: String,
    ): List<String> =
        raw.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(nameIndex))
            }
        }
}
