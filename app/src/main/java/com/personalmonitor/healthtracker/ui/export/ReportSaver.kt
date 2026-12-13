package com.personalmonitor.healthtracker.ui.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

sealed interface SaveResult {
    data class Success(
        val uri: Uri?,
        val displayPath: String,
    ) : SaveResult

    data class Failure(
        val message: String,
    ) : SaveResult
}

object ReportSaver {
    private const val SUB_DIR = "PersonalMonitor"

    fun save(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
    ): SaveResult =
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                saveViaMediaStore(context, bitmap, fileName)
            } else {
                saveViaFile(context, bitmap, fileName)
            }
        } catch (e: SecurityException) {
            SaveResult.Failure("没有写入相册的权限，请在系统设置中授予存储权限后重试")
        } catch (e: Exception) {
            SaveResult.Failure("保存失败：" + (e.message ?: "未知错误"))
        }

    @Throws(IOException::class)
    private fun saveViaMediaStore(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
    ): SaveResult {
        val resolver = context.contentResolver
        val values = ContentValues()
        values.put("_display_name", fileName)
        values.put("mime_type", "image/png")
        values.put("relative_path", Environment.DIRECTORY_PICTURES + "/PersonalMonitor")
        values.put("is_pending", 1)
        val uri =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return SaveResult.Failure("无法创建图片文件，请检查存储空间")
        resolver.openOutputStream(uri).use { output ->
            if (output == null) {
                resolver.delete(uri, null, null)
                return SaveResult.Failure("无法写入图片文件")
            }
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                resolver.delete(uri, null, null)
                return SaveResult.Failure("图片编码失败")
            }
        }
        values.clear()
        values.put("is_pending", 0)
        resolver.update(uri, values, null, null)
        return SaveResult.Success(uri, "相册 / Pictures/PersonalMonitor/" + fileName)
    }

    @Throws(IOException::class)
    private fun saveViaFile(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
    ): SaveResult {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), SUB_DIR)
        if (!dir.exists() && !dir.mkdirs()) {
            return SaveResult.Failure("无法创建保存目录")
        }
        val file = File(dir, fileName)
        FileOutputStream(file).use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                return SaveResult.Failure("图片编码失败")
            }
        }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
        return SaveResult.Success(Uri.fromFile(file), "相册 / Pictures/PersonalMonitor/" + fileName)
    }
}
