package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「升级不丢数据」的端到端证明。
 *
 * 先手工造一个 **v1 的数据库文件**（老版本用户手机上的样子：没有 `period_tag`、没有
 * Room 的 identity_hash），再让**当前版本的 Room** 带着 `MIGRATION_1_2` 去打开它，
 * 最后用 DAO 把数据读出来比对。
 *
 * 这条链路和用户真实升级时走的路径一致：SQLite 文件在，Room 发现 version 从 1 变 2，
 * 执行迁移，然后校验 schema。只要这里绿了，就说明「老用户升级后数据和档案都还在」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HealthDatabaseUpgradeTest {
    private lateinit var context: Context
    private lateinit var dbFile: java.io.File
    private var room: HealthDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("upgrade-path-test.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()
    }

    @After
    fun tearDown() {
        room?.close()
        if (dbFile.exists()) dbFile.delete()
    }

    /** 造一个 v1 库：表结构和老版本一致，带一条档案 + 一条记录。 */
    private fun createV1DatabaseWithData() {
        val helper: SupportSQLiteOpenHelper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(dbFile.absolutePath)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(1) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `profile` (" +
                                        "`id` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                                        "`height_cm` REAL NOT NULL, PRIMARY KEY(`id`))",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `vitals_record` (" +
                                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                        "`measured_at` INTEGER NOT NULL, `systolic` INTEGER, " +
                                        "`diastolic` INTEGER, `pulse` INTEGER, `weight_kg` REAL, " +
                                        "`created_at` INTEGER NOT NULL)",
                                )
                                db.execSQL(
                                    "CREATE INDEX IF NOT EXISTS `index_vitals_record_measured_at` ON `vitals_record` (`measured_at`)",
                                )
                            }

                            override fun onUpgrade(
                                db: SupportSQLiteDatabase,
                                oldVersion: Int,
                                newVersion: Int,
                            ) = Unit
                        },
                    ).build(),
            )
        val db = helper.writableDatabase
        db.execSQL("INSERT INTO profile (id, name, height_cm) VALUES (1, '张三', 175.0)")
        db.execSQL(
            "INSERT INTO vitals_record (measured_at, systolic, diastolic, pulse, weight_kg, created_at) " +
                "VALUES (1700000000000, 126, 84, 71, 68.5, 1700000000000)",
        )
        db.close()
        helper.close()
    }

    private fun openCurrentVersion(): HealthDatabase =
        Room
            .databaseBuilder(context, HealthDatabase::class.java, dbFile.absolutePath)
            .addMigrations(HealthDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
            .also { room = it }

    @Test
    fun `v1 数据库被当前版本打开后记录仍在`() {
        createV1DatabaseWithData()
        val db = openCurrentVersion()

        val records = runBlocking { db.vitalsRecordDao().observeAll().first() }

        assertEquals(1, records.size)
        val saved = records.single()
        assertEquals(126, saved.systolic)
        assertEquals(84, saved.diastolic)
        assertEquals(71, saved.pulse)
        assertEquals(68.5, saved.weightKg!!, 1.0E-9)
        assertEquals(1_700_000_000_000L, saved.measuredAt)
        assertEquals("老数据升级后 periodTag 应为 null", null, saved.periodTag)
    }

    @Test
    fun `v1 数据库被当前版本打开后档案仍在`() {
        createV1DatabaseWithData()
        val db = openCurrentVersion()

        val profile = runBlocking { db.profileDao().get() }

        assertEquals("张三", profile?.name)
        assertEquals(175.0, profile!!.heightCm, 1.0E-9)
    }

    @Test
    fun `升级后能继续写入带时段标签的新记录`() {
        createV1DatabaseWithData()
        val db = openCurrentVersion()

        runBlocking {
            db.vitalsRecordDao().insert(
                VitalsRecordEntity(
                    measuredAt = 1_800_000_000_000L,
                    systolic = 118,
                    diastolic = 76,
                    createdAt = 1_800_000_000_000L,
                    periodTag = "睡前",
                ),
            )
        }

        val all = runBlocking { db.vitalsRecordDao().observeAll().first() }
        assertEquals(2, all.size)
        assertEquals("睡前", all.first().periodTag)
        assertEquals(126, all.last().systolic)
    }

    @Test
    fun `升级后记录总数正确`() {
        createV1DatabaseWithData()
        val db = openCurrentVersion()

        assertEquals(1, runBlocking { db.vitalsRecordDao().count() })
    }
}
