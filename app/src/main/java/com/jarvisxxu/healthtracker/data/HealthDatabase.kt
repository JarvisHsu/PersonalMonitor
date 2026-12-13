package com.jarvisxxu.healthtracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ProfileEntity::class, VitalsRecordEntity::class],
    version = 2,
)
abstract class HealthDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    abstract fun vitalsRecordDao(): VitalsRecordDao

    companion object {
        private const val DB_NAME = "health.db"

        @Volatile
        private var instance: HealthDatabase? = null

        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE vitals_record ADD COLUMN period_tag TEXT")
                }
            }

        fun get(context: Context): HealthDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        HealthDatabase::class.java,
                        DB_NAME,
                    ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
