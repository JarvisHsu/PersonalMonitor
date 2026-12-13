package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File

/**
 * 测试专用：手工造一个 v1 的 `health.db`，模拟老用户手机上升级前的状态。
 *
 * v1 = 当前 schema 去掉 `period_tag` 与 Room 的 `room_master_table`；
 * 造库手法与 `HealthDatabaseUpgradeTest` 保持一致。
 *
 * 只用假数据（Tester / 175cm / 120-80 一类的形态），不涉及任何真实用户数据。
 */
internal object V1DatabaseFactory {
    private data class RawRecord(
        val measuredAt: Long,
        val systolic: Int?,
        val diastolic: Int?,
        val pulse: Int?,
        val weightKg: Double?,
    )

    private val RECORDS =
        listOf(
            RawRecord(1_700_000_000_000L, 126, 84, 71, 68.5),
            RawRecord(1_700_086_400_000L, 118, 76, 64, null),
            RawRecord(1_700_172_800_000L, null, null, 62, 67.2),
        )

    fun create(
        context: Context,
        databaseFile: File,
        recordCount: Int = 1,
    ) {
        require(recordCount in 0..RECORDS.size) { "recordCount 超出预置数据范围" }
        databaseFile.parentFile?.mkdirs()
        deleteDatabaseFiles(databaseFile)

        val helper: SupportSQLiteOpenHelper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(databaseFile.absolutePath)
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
                                    "CREATE INDEX IF NOT EXISTS `index_vitals_record_measured_at` " +
                                        "ON `vitals_record` (`measured_at`)",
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
        db.execSQL("INSERT INTO profile (id, name, height_cm) VALUES (1, 'Tester', 175.0)")
        RECORDS.take(recordCount).forEach { record ->
            db.execSQL(
                "INSERT INTO vitals_record " +
                    "(measured_at, systolic, diastolic, pulse, weight_kg, created_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    record.measuredAt,
                    record.systolic,
                    record.diastolic,
                    record.pulse,
                    record.weightKg,
                    record.measuredAt,
                ),
            )
        }
        db.close()
        helper.close()
    }

    fun deleteDatabaseFiles(databaseFile: File) {
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            val file = File(databaseFile.path + suffix)
            if (file.exists()) file.delete()
        }
    }
}
