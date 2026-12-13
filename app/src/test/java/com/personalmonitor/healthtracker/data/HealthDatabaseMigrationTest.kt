package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * `MIGRATION_1_2` 的行为测试。
 *
 * 不用 `MigrationTestHelper`（它要求导出 v1 的 schema JSON），而是直接拿一个内存库建出
 * v1 的表结构与数据，再执行迁移对象——这样测的是**迁移 SQL 本身**，与 Room 的 schema 校验解耦。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HealthDatabaseMigrationTest {
    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var db: SupportSQLiteDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        helper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(null) // 内存库
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(1) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                // v1：没有 period_tag
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `vitals_record` (" +
                                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                        "`measured_at` INTEGER NOT NULL, " +
                                        "`systolic` INTEGER, `diastolic` INTEGER, `pulse` INTEGER, " +
                                        "`weight_kg` REAL, `created_at` INTEGER NOT NULL)",
                                )
                                db.execSQL(
                                    "CREATE TABLE IF NOT EXISTS `profile` (" +
                                        "`id` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                                        "`height_cm` REAL NOT NULL, PRIMARY KEY(`id`))",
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
        db = helper.writableDatabase
        db.execSQL(
            "INSERT INTO vitals_record (measured_at, systolic, diastolic, pulse, weight_kg, created_at) " +
                "VALUES (1000, 120, 80, 70, 65.5, 1000)",
        )
        db.execSQL("INSERT INTO profile (id, name, height_cm) VALUES (1, '张三', 175.0)")
    }

    @After
    fun tearDown() {
        db.close()
        helper.close()
    }

    private fun columnNames(table: String): List<String> =
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            val names = ArrayList<String>()
            while (cursor.moveToNext()) {
                names.add(cursor.getString(nameIndex))
            }
            names
        }

    @Test
    fun `迁移前没有 period_tag 列`() {
        assertTrue("v1 不应有 period_tag", "period_tag" !in columnNames("vitals_record"))
    }

    @Test
    fun `迁移新增 period_tag 列`() {
        HealthDatabase.MIGRATION_1_2.migrate(db)

        assertTrue("迁移后应有 period_tag", "period_tag" in columnNames("vitals_record"))
    }

    @Test
    fun `迁移保留已有记录且新列为 null`() {
        HealthDatabase.MIGRATION_1_2.migrate(db)

        db
            .query(
                "SELECT measured_at, systolic, diastolic, pulse, weight_kg, period_tag FROM vitals_record",
            ).use { cursor ->
                assertEquals(1, cursor.count)
                cursor.moveToFirst()
                assertEquals(1000L, cursor.getLong(0))
                assertEquals(120, cursor.getInt(1))
                assertEquals(80, cursor.getInt(2))
                assertEquals(70, cursor.getInt(3))
                assertEquals(65.5, cursor.getDouble(4), 1.0E-9)
                assertTrue("新列默认应为 NULL", cursor.isNull(5))
            }
    }

    @Test
    fun `迁移不影响档案表`() {
        HealthDatabase.MIGRATION_1_2.migrate(db)

        db.query("SELECT name, height_cm FROM profile WHERE id = 1").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("张三", cursor.getString(0))
            assertEquals(175.0, cursor.getDouble(1), 1.0E-9)
        }
    }

    @Test
    fun `迁移后可以写入带时段标签的记录`() {
        HealthDatabase.MIGRATION_1_2.migrate(db)

        db.execSQL(
            "INSERT INTO vitals_record (measured_at, systolic, diastolic, pulse, weight_kg, created_at, period_tag) " +
                "VALUES (2000, 130, 85, 72, 66.0, 2000, '午饭后')",
        )

        db.query("SELECT period_tag FROM vitals_record WHERE measured_at = 2000").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("午饭后", cursor.getString(0))
        }
    }
}
