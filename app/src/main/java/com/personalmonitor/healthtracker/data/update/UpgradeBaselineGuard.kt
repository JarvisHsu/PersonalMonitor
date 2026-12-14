package com.personalmonitor.healthtracker.data.update

import android.content.Context
import android.util.Log
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.domain.update.BaselineCheck
import com.personalmonitor.healthtracker.domain.update.UpgradeBaselineCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 「我的」页顶部横幅的内容；[backupPath] 是升级前自动导出的 JSON 备份位置。 */
data class UpgradeAlert(
    val message: String,
    val detail: String,
    val backupPath: String?,
)

/**
 * 新版本首次启动时（`DatabaseStartup` 成功之后）比对升级前基线。
 *
 * - 正常：清掉基线，之后不再提示；
 * - 异常：保留基线并返回 [UpgradeAlert]，界面顶部展示「可恢复升级前备份」。
 *
 * 数据库本身的迁移校验由 #26 的 [com.personalmonitor.healthtracker.data.DatabaseStartup]
 * 负责；这里补的是「跨 APK 升级后用户数据有没有被清掉 / 改掉」这层。
 */
object UpgradeBaselineGuard {
    private const val TAG = "UpgradeBaselineGuard"

    suspend fun verifyAfterStartup(
        context: Context,
        repository: HealthRepository,
        currentVersionName: String,
        currentVersionCode: Int,
        now: Long = System.currentTimeMillis(),
    ): UpgradeAlert? =
        withContext(Dispatchers.IO) {
            val prefs = UpdatePrefs(context)
            val baseline = prefs.baseline() ?: return@withContext null
            val current = repository.dataBaseline(currentVersionName, currentVersionCode, now)
            when (val check = UpgradeBaselineCheck.compare(baseline, current)) {
                BaselineCheck.Healthy -> {
                    prefs.clearBaseline()
                    prefs.clearBackupPath()
                    null
                }
                is BaselineCheck.Anomaly -> {
                    Log.w(TAG, "升级后数据基线异常：${check.issues}")
                    UpgradeAlert(
                        message = UpgradeBaselineCheck.ANOMALY_MESSAGE,
                        detail = UpgradeBaselineCheck.describe(baseline, current, check.issues),
                        backupPath = prefs.backupPath(),
                    )
                }
            }
        }
}
