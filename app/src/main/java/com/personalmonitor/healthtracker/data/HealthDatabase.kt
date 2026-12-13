package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ProfileEntity::class, VitalsRecordEntity::class],
    version = HealthDatabase.DB_VERSION,
)
abstract class HealthDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    abstract fun vitalsRecordDao(): VitalsRecordDao

    companion object {
        /**
         * 数据库版本号。**改这个数字必须同时往 [MIGRATIONS] 里加一条迁移**，
         * 否则 `HealthDatabaseMigrationPolicyTest` 会红——这是防止「某次更新忘了写迁移」
         * 导致老用户升级崩溃或丢数据的最后一道闸门。
         */
        const val DB_VERSION: Int = 2

        private const val DB_NAME = "health.db"

        @Volatile
        private var instance: HealthDatabase? = null

        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE vitals_record ADD COLUMN period_tag TEXT")
                }
            }

        /** 全部迁移，按版本递增排列；`get()` 与策略测试都以它为准。 */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        fun get(context: Context): HealthDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        HealthDatabase::class.java,
                        DB_NAME,
                    ).addMigrations(*MIGRATIONS)
                    .build()
                    .also { instance = it }
            }
    }
}
