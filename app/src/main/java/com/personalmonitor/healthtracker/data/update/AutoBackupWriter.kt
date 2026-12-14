package com.personalmonitor.healthtracker.data.update

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

sealed interface AutoBackupResult {
    data class Written(
        val displayPath: String,
    ) : AutoBackupResult

    data class Failed(
        val message: String,
    ) : AutoBackupResult
}

/** 升级前自动备份的文件名规则：`auto-backup-<version>-<yyyyMMdd-HHmmss>.json`。 */
object AutoBackupNames {
    fun fileName(
        versionName: String,
        timestamp: Long,
    ): String = "auto-backup-${sanitizeVersion(versionName)}-${timestampText(timestamp)}.json"

    fun sanitizeVersion(versionName: String): String {
        val stripped = versionName.trim().removePrefix("v").removePrefix("V")
        val cleaned = stripped.replace(Regex("[^0-9A-Za-z._-]"), "_")
        return cleaned.ifBlank { "unknown" }
    }

    fun timestampText(timestamp: Long): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
            .apply { timeZone = TimeZone.getDefault() }
            .format(Date(timestamp))
}

/**
 * 把升级前 JSON 备份写到用户能找到的位置。
 *
 * Android 10+ 通过 MediaStore 写 `Download/PersonalMonitor/`，不需要存储权限；
 * Android 8/9 没有 scoped storage，退到应用专属外部目录（路径会显示在界面上）。
 * 两种方式都不涉及 SAF 交互，用户点「安装」时自动完成。
 */
class AutoBackupWriter(
    private val context: Context,
) {
    fun write(
        text: String,
        versionName: String,
        now: Long,
    ): AutoBackupResult {
        val fileName = AutoBackupNames.fileName(versionName, now)
        val bytes = text.toByteArray(Charsets.UTF_8)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeToDownloads(fileName, bytes)
        } else {
            writeToAppExternal(fileName, bytes)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeToDownloads(
        fileName: String,
        bytes: ByteArray,
    ): AutoBackupResult {
        return try {
            val resolver = context.contentResolver
            val values =
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_DIRECTORY)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
            val uri =
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return AutoBackupResult.Failed("无法在 Download 目录创建备份文件")
            val output =
                resolver.openOutputStream(uri)
                    ?: return AutoBackupResult.Failed("无法写入备份文件")
            output.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            AutoBackupResult.Written("Download/PersonalMonitor/$fileName")
        } catch (e: Exception) {
            AutoBackupResult.Failed(e.message ?: "写入备份文件失败")
        }
    }

    private fun writeToAppExternal(
        fileName: String,
        bytes: ByteArray,
    ): AutoBackupResult {
        return try {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val directory = File(base, "PersonalMonitor")
            if (!directory.exists() && !directory.mkdirs()) {
                return AutoBackupResult.Failed("无法创建备份目录")
            }
            val file = File(directory, fileName)
            FileOutputStream(file).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            AutoBackupResult.Written(file.absolutePath)
        } catch (e: Exception) {
            AutoBackupResult.Failed(e.message ?: "写入备份文件失败")
        }
    }

    private companion object {
        const val RELATIVE_DIRECTORY = "Download/PersonalMonitor"
    }
}
