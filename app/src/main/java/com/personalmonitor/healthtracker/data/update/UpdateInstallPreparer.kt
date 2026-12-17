package com.personalmonitor.healthtracker.data.update

import android.content.Context
import android.util.Log
import com.personalmonitor.healthtracker.data.DatabaseSnapshotManager
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.SnapshotFailedException
import com.personalmonitor.healthtracker.domain.BackupCodec
import com.personalmonitor.healthtracker.domain.update.DataBaseline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstallPreparation(
    val snapshotName: String?,
    val backupPath: String,
    val baseline: DataBaseline,
)

sealed interface InstallPrepareResult {
    data class Ready(
        val preparation: InstallPreparation,
    ) : InstallPrepareResult

    data class Blocked(
        val message: String,
    ) : InstallPrepareResult
}

/**
 * 点「安装」之前的数据保险，顺序固定：
 *
 * 1. 数据库快照（复用 [DatabaseSnapshotManager]，命名 `pre-update`）——失败就不装；
 * 2. 自动导出 JSON 备份到 Download/PersonalMonitor（Android 10+）或应用外部目录；
 * 3. 记录升级前基线（条数 / 历史区间 / 各指标非空计数），供新版本首次启动比对。
 *
 * 任何一步失败都返回 [InstallPrepareResult.Blocked]，**绝不带着没备份的数据去装新包**。
 */
class UpdateInstallPreparer(
    private val context: Context,
    private val repository: HealthRepository,
    private val prefs: UpdatePrefs = UpdatePrefs(context),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun prepare(
        currentVersionName: String,
        currentVersionCode: Int,
    ): InstallPrepareResult =
        withContext(Dispatchers.IO) {
            val now = clock()
            val snapshot =
                try {
                    DatabaseSnapshotManager(context.getDatabasePath(HealthDatabase.DB_NAME))
                        .snapshotBeforeInstall(now)
                } catch (e: SnapshotFailedException) {
                    Log.e(TAG, "安装前数据库快照失败", e)
                    return@withContext InstallPrepareResult.Blocked(e.userMessage)
                }
            val backupText =
                BackupCodec.encode(
                    profile = repository.getProfile(),
                    records = repository.getAllRecords(),
                    now = now,
                )
            val backupPath =
                when (val backup = AutoBackupWriter(context).write(backupText, currentVersionName, now)) {
                    is AutoBackupResult.Failed -> {
                        Log.e(TAG, "安装前 JSON 备份失败：${backup.message}")
                        return@withContext InstallPrepareResult.Blocked("升级前备份失败，暂不安装。请清理存储空间后重试")
                    }
                    is AutoBackupResult.Written -> backup.displayPath
                }
            val baseline = repository.dataBaseline(currentVersionName, currentVersionCode, now)
            prefs.saveBaseline(baseline)
            prefs.saveBackupPath(backupPath)
            InstallPrepareResult.Ready(
                InstallPreparation(
                    snapshotName = snapshot?.name,
                    backupPath = backupPath,
                    baseline = baseline,
                ),
            )
        }

    private companion object {
        const val TAG = "UpdateInstallPreparer"
    }
}
