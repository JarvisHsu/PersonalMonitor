package com.personalmonitor.healthtracker.data.diagnostics

import android.content.Context
import android.os.Build
import android.util.Log
import com.personalmonitor.healthtracker.BuildConfig
import com.personalmonitor.healthtracker.domain.TimeUtils
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * 诊断日志的落盘实现：只保留最近 [maxEntries] 条关键事件，重启后仍能从文件恢复。
 *
 * 隐私红线：只记录事件名、时间、开关、计数等排查所需元数据，
 * **不记录**血压/脉搏/体重数值、档案姓名、API Key、备份正文。
 * 写入失败只退回 logcat，绝不影响正常功能。
 */
class DiagnosticsLog(
    private val file: File,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val lock = Any()
    private val entries = ArrayList<String>()

    init {
        runCatching {
            if (file.exists()) {
                val lines = file.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
                entries.addAll(lines.takeLast(maxEntries))
            }
        }
    }

    fun event(
        name: String,
        vararg fields: Pair<String, Any?>,
    ): Unit =
        synchronized(lock) {
            entries.add(formatLine(clock(), name, fields))
            while (entries.size > maxEntries) {
                entries.removeAt(0)
            }
            persistLocked()
        }

    fun snapshot(): List<String> = synchronized(lock) { entries.toList() }

    fun text(): String = snapshot().joinToString("\n")

    fun clear(): Unit =
        synchronized(lock) {
            entries.clear()
            runCatching {
                if (file.exists()) {
                    file.writeText("", Charsets.UTF_8)
                }
            }
        }

    private fun persistLocked() {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(entries.joinToString("\n"), Charsets.UTF_8)
        }.onFailure {
            Log.w(TAG, "诊断日志写入失败", it)
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 200
        const val MAX_VALUE_CHARS = 160
        private const val TAG = "Diagnostics"
        private val TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        fun formatLine(
            now: Long,
            name: String,
            fields: Array<out Pair<String, Any?>>,
        ): String {
            val stamp = TIMESTAMP_FORMAT.format(TimeUtils.toLocalDateTime(now))
            val suffix =
                fields.joinToString(" ") { (key, value) ->
                    sanitize(key) + "=" + sanitize(value?.toString() ?: "-")
                }
            return if (suffix.isEmpty()) "$stamp ${sanitize(name)}" else "$stamp ${sanitize(name)} $suffix"
        }

        private fun sanitize(value: String): String =
            value
                .replace('\n', ' ')
                .replace('\r', ' ')
                .replace('\t', ' ')
                .take(MAX_VALUE_CHARS)
    }
}

/**
 * 全局诊断日志入口。App 启动时 [init] 一次；未初始化时所有写入安全地空转。
 *
 * 事件命名保持稳定的大写下划线格式（如 `APP_START`、`RECORD_SAVE`、`TIME_ROLLOVER`），
 * 字段用 `key=value`，方便复制后直接检索。
 */
object Diagnostics {
    private const val FILE_NAME = "diagnostics.log"

    @Volatile
    private var logger: DiagnosticsLog? = null

    /** 幂等初始化；第一次调用时记录当前版本、系统与时间环境。 */
    fun init(context: Context) {
        if (logger != null) {
            return
        }
        synchronized(this) {
            if (logger != null) {
                return
            }
            val now = System.currentTimeMillis()
            val log = DiagnosticsLog(File(context.applicationContext.filesDir, FILE_NAME))
            logger = log
            log.event(
                "APP_START",
                "version" to BuildConfig.VERSION_NAME,
                "code" to BuildConfig.VERSION_CODE,
                "api" to Build.VERSION.SDK_INT,
                "model" to Build.MODEL.orEmpty(),
                "locale" to Locale.getDefault().toLanguageTag(),
                "tz" to TimeZone.getDefault().id,
                "now" to TimeUtils.formatFull(now),
                "today" to TimeUtils.formatDate(now),
            )
        }
    }

    fun event(
        name: String,
        vararg fields: Pair<String, Any?>,
    ) {
        logger?.event(name, *fields)
    }

    fun text(): String = logger?.text().orEmpty()

    fun clear() {
        logger?.clear()
    }

    @androidx.annotation.VisibleForTesting
    fun resetForTest() {
        synchronized(this) {
            logger = null
        }
    }
}
