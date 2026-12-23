package com.personalmonitor.healthtracker.data.update

import android.content.Context
import android.util.Log
import com.personalmonitor.healthtracker.data.diagnostics.Diagnostics
import com.personalmonitor.healthtracker.domain.update.UpdateSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 启动时的静默检查：每天最多一次，失败绝不打扰用户。
 *
 * 只返回「已发现的版本名」用于设置页显示副标题；没有新版本或检查失败都返回 null
 * （失败时保留上一次已发现的版本，避免一次网络抖动把提示抹掉）。
 */
object UpdateAutoCheck {
    private const val TAG = "UpdateAutoCheck"

    suspend fun run(
        context: Context,
        currentVersionName: String,
        currentVersionCode: Int,
        checker: UpdateChecker = UpdateChecker(),
        now: Long = System.currentTimeMillis(),
    ): String? =
        withContext(Dispatchers.IO) {
            val prefs = UpdatePrefs(context)
            if (!UpdateSchedule.isCheckDue(prefs.lastCheckAt(), now)) {
                return@withContext prefs.availableRelease()?.versionName
            }
            // 先记时间：失败也算「今天查过了」，避免离线时每次启动都卡在超时上。
            prefs.markChecked(now)
            val result =
                runCatching { checker.check(currentVersionName, currentVersionCode) }
                    .getOrElse {
                        Log.w(TAG, "自动检查更新失败，静默降级", it)
                        Diagnostics.event("UPDATE_CHECK", "result" to "failed", "error" to it.javaClass.simpleName)
                        return@withContext prefs.availableRelease()?.versionName
                    }
            when (result) {
                is UpdateCheckResult.Available -> {
                    prefs.saveAvailable(result.release)
                    Diagnostics.event("UPDATE_CHECK", "result" to "available", "version" to result.release.versionName)
                    result.release.versionName
                }
                UpdateCheckResult.UpToDate -> {
                    prefs.clearAvailable()
                    Diagnostics.event("UPDATE_CHECK", "result" to "up_to_date")
                    null
                }
                is UpdateCheckResult.Unavailable -> {
                    Log.i(TAG, "自动检查更新不可用：${result.reason}")
                    Diagnostics.event("UPDATE_CHECK", "result" to "unavailable")
                    prefs.availableRelease()?.versionName
                }
            }
        }
}
