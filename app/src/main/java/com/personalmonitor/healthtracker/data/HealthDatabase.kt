package com.personalmonitor.healthtracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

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

        const val DB_NAME: String = "health.db"

        @Volatile
        private var instance: HealthDatabase? = null

        /** 本次进程里「升级前快照」的路径，由 [get] 写入、[consumeUpgradeSnapshot] 取走。 */
        @Volatile
        private var pendingUpgradeSnapshot: File? = null

        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE vitals_record ADD COLUMN period_tag TEXT")
                }
            }

        /** 全部迁移，按版本递增排列；`get()` 与策略测试都以它为准。 */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        /**
         * 打开数据库。
         *
         * **顺序很重要**：先让 [DatabaseSnapshotManager] 检查磁盘上的旧库并做快照，
         * 快照失败就抛 [SnapshotFailedException] 直接终止，绝不继续 `databaseBuilder`。
         * 快照成功后才创建 Room（Room 本身是懒打开，真正迁移发生在第一次查询时）。
         *
         * 快照逻辑在调用线程同步执行（只有几 KB 的文件复制 + 一次只读 PRAGMA），
         * App 启动路径已放到 IO 线程（见 `DatabaseStartup`）；横屏图表页在主线程调用时
         * 通常实例已存在，不会重复做快照。
         */
        fun get(context: Context): HealthDatabase =
            obtain(context) { databaseFile -> DatabaseSnapshotManager(databaseFile) }

        /**
         * 仅测试用：替换快照管理器，验证「快照失败 → 不打开数据库」。
         *
         * 生产路径只走 [get]；这里不暴露给调用方，避免有人顺手传个假的进来。
         */
        internal fun get(
            context: Context,
            snapshotManager: DatabaseSnapshotManager,
        ): HealthDatabase = obtain(context) { snapshotManager }

        /** 取走本次升级前生成的快照路径；没有升级或已被取走时返回 null。 */
        internal fun consumeUpgradeSnapshot(): File? =
            synchronized(this) {
                val snapshot = pendingUpgradeSnapshot
                pendingUpgradeSnapshot = null
                snapshot
            }

        /** 测试用：当前是否已构建过 Room 实例。 */
        internal fun instanceOrNull(): HealthDatabase? = instance

        /** 测试 / 启动失败回滚用：丢掉单例引用（调用方负责先 close）。 */
        internal fun clearInstance() {
            synchronized(this) {
                instance = null
                pendingUpgradeSnapshot = null
            }
        }

        private fun obtain(
            context: Context,
            managerFactory: (File) -> DatabaseSnapshotManager,
        ): HealthDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context, managerFactory).also { instance = it }
            }

        private fun build(
            context: Context,
            managerFactory: (File) -> DatabaseSnapshotManager,
        ): HealthDatabase {
            val appContext = context.applicationContext
            val databaseFile = appContext.getDatabasePath(DB_NAME)
            val snapshot = managerFactory(databaseFile).snapshotBeforeUpgrade(DB_VERSION)
            pendingUpgradeSnapshot = snapshot
            return Room
                .databaseBuilder(
                    appContext,
                    HealthDatabase::class.java,
                    DB_NAME,
                ).addMigrations(*MIGRATIONS)
                .build()
        }
    }
}
