package com.personalmonitor.healthtracker.data

import android.content.Context
import android.util.Log
import com.personalmonitor.healthtracker.data.diagnostics.Diagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 应用启动时数据库的最终状态：要么可用，要么停在一张说明页上。 */
sealed interface DatabaseStartupResult {
    data class Ready(
        val database: HealthDatabase,
    ) : DatabaseStartupResult

    data class Blocked(
        val message: String,
        val detail: String,
    ) : DatabaseStartupResult
}

/**
 * 升级安全闸门：快照 → 迁移 → 校验 → 失败回滚。
 *
 * 顺序：
 * 1. [HealthDatabase.get] 内部先做升级前快照；失败抛 [SnapshotFailedException]，**不打开**数据库；
 * 2. 有快照说明本次确实跨版本，`verify` 的第一次 Room 查询会触发 `MIGRATIONS`；
 * 3. 迁移后逐值校验（[DatabaseIntegrityVerifier]），不一致就关库、用快照覆盖、清空单例；
 * 4. 迁移本身抛异常（磁盘满、SQL 错）也按第 3 步回滚，同样不进入应用。
 *
 * 校验与迁移都跑在 IO 线程；调用方（MainActivity）只负责把 [DatabaseStartupResult] 渲染成界面。
 */
object DatabaseStartup {
    const val INTEGRITY_FAILED_MESSAGE: String = "升级后数据校验未通过，已恢复升级前的数据。请重试"
    const val AUTO_RESTORE_FAILED_MESSAGE: String = "升级后数据校验未通过，自动恢复失败。请勿卸载应用，并反馈问题"
    const val UNKNOWN_FAILURE_MESSAGE: String = "数据库初始化失败，请重试"

    private const val TAG = "DatabaseStartup"

    suspend fun open(context: Context): DatabaseStartupResult =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val database =
                try {
                    HealthDatabase.get(appContext)
                } catch (e: SnapshotFailedException) {
                    Log.e(TAG, "升级前快照失败，拒绝打开数据库", e)
                    Diagnostics.event("DB_INIT", "result" to "snapshot_failed", "error" to e.javaClass.simpleName)
                    return@withContext DatabaseStartupResult.Blocked(e.userMessage, e.describe())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "数据库初始化失败", e)
                    Diagnostics.event("DB_INIT", "result" to "failed", "error" to e.javaClass.simpleName)
                    return@withContext DatabaseStartupResult.Blocked(UNKNOWN_FAILURE_MESSAGE, e.describe())
                }

            val snapshot =
                HealthDatabase.consumeUpgradeSnapshot()
            if (snapshot == null) {
                Diagnostics.event("DB_INIT", "result" to "ready", "snapshot" to false)
                return@withContext DatabaseStartupResult.Ready(database)
            }

            try {
                DatabaseIntegrityVerifier(snapshot).verify(database)
                Diagnostics.event("DB_INIT", "result" to "ready", "snapshot" to true)
                DatabaseStartupResult.Ready(database)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "升级后校验失败，准备用快照 ${snapshot.name} 回滚", e)
                Diagnostics.event("DB_INIT", "result" to "migrate_failed", "error" to e.javaClass.simpleName)
                val restored = restoreSnapshot(appContext, database, snapshot)
                DatabaseStartupResult.Blocked(
                    if (restored) INTEGRITY_FAILED_MESSAGE else AUTO_RESTORE_FAILED_MESSAGE,
                    e.describe(),
                )
            }
        }

    private fun restoreSnapshot(
        context: Context,
        database: HealthDatabase,
        snapshot: File,
    ): Boolean =
        try {
            // 先关库再碰文件；Room 的连接没断时覆盖 db 文件等于制造损坏。
            database.close()
            HealthDatabase.clearInstance()
            DatabaseSnapshotManager(context.getDatabasePath(HealthDatabase.DB_NAME))
                .restoreSnapshot(snapshot)
            true
        } catch (e: Exception) {
            Log.e(TAG, "用快照 ${snapshot.name} 回滚失败", e)
            false
        }

    private fun Throwable.describe(): String =
        buildString {
            append(this@describe::class.java.simpleName)
            message?.let { append(": ").append(it) }
            cause?.let {
                append("（cause=")
                    .append(it::class.java.simpleName)
                    .append(": ")
                    .append(it.message)
                    .append("）")
            }
        }
}
