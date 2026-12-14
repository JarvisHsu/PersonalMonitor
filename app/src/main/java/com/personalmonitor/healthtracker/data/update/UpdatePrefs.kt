package com.personalmonitor.healthtracker.data.update

import android.content.Context
import com.personalmonitor.healthtracker.domain.update.BaselineCodec
import com.personalmonitor.healthtracker.domain.update.DataBaseline
import com.personalmonitor.healthtracker.domain.update.ReleaseInfo
import com.personalmonitor.healthtracker.domain.update.ReleaseInfoCodec
import com.personalmonitor.healthtracker.domain.update.UpdateSchedule

/**
 * 更新相关的本地状态，独立 SharedPreferences（`update_state`），不进 Room、不进备份。
 *
 * 只存：上次检查时间、已发现的版本信息、升级前数据基线与其备份路径。没有任何设备标识。
 */
class UpdatePrefs(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun lastCheckAt(): Long = prefs.getLong(KEY_LAST_CHECK_AT, 0L)

    fun markChecked(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_CHECK_AT, now).apply()
    }

    fun isAutoCheckDue(now: Long = System.currentTimeMillis()): Boolean = UpdateSchedule.isCheckDue(lastCheckAt(), now)

    fun availableRelease(): ReleaseInfo? = ReleaseInfoCodec.decode(prefs.getString(KEY_AVAILABLE_RELEASE, null))

    fun saveAvailable(release: ReleaseInfo) {
        prefs.edit().putString(KEY_AVAILABLE_RELEASE, ReleaseInfoCodec.encode(release)).apply()
    }

    fun clearAvailable() {
        prefs.edit().remove(KEY_AVAILABLE_RELEASE).apply()
    }

    fun baseline(): DataBaseline? = BaselineCodec.decode(prefs.getString(KEY_BASELINE, null))

    fun saveBaseline(baseline: DataBaseline) {
        prefs.edit().putString(KEY_BASELINE, BaselineCodec.encode(baseline)).apply()
    }

    fun clearBaseline() {
        prefs.edit().remove(KEY_BASELINE).apply()
    }

    fun backupPath(): String? = prefs.getString(KEY_BACKUP_PATH, null)

    fun saveBackupPath(path: String) {
        prefs.edit().putString(KEY_BACKUP_PATH, path).apply()
    }

    fun clearBackupPath() {
        prefs.edit().remove(KEY_BACKUP_PATH).apply()
    }

    private companion object {
        const val PREFS_NAME = "update_state"
        const val KEY_LAST_CHECK_AT = "last_check_at"
        const val KEY_AVAILABLE_RELEASE = "available_release"
        const val KEY_BASELINE = "upgrade_baseline"
        const val KEY_BACKUP_PATH = "upgrade_backup_path"
    }
}
