package com.personalmonitor.healthtracker.data

import android.content.Context

/**
 * 最近一次导出备份的时间戳，落在独立的 SharedPreferences（`backup_stamp`）里，
 * 不进 Room，也不进备份文件。
 *
 * 只用于「我的」页判断要不要提醒备份：0 表示从未备份过。
 */
class BackupStampStore(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): Long = prefs.getLong(KEY_LAST_BACKUP_AT, 0L)

    fun markBackedUp(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_BACKUP_AT, now).apply()
    }

    companion object {
        private const val PREFS_NAME = "backup_stamp"
        private const val KEY_LAST_BACKUP_AT = "last_backup_at"
    }
}
