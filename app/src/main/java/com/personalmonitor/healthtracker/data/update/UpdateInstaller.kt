package com.personalmonitor.healthtracker.data.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * 唤起系统安装器。
 *
 * Android 不允许应用静默安装：这里只能发 `ACTION_VIEW`（APK MIME）并把 `cacheDir/update/`
 * 下的文件通过 [FileProvider] 授权给安装器，用户必须在系统弹窗里再确认一次。
 * 未授予「安装未知应用」时先引导到系统设置，不尝试绕过。
 */
object UpdateInstaller {
    const val APK_MIME_TYPE: String = "application/vnd.android.package-archive"

    fun canRequestPackageInstalls(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun fileUri(
        context: Context,
        apkFile: File,
    ): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)

    /**
     * 安装 Intent：必须同时带 `FLAG_GRANT_READ_URI_PERMISSION` 与 ClipData，
     * 否则部分 ROM 的安装器读不到 content:// URI。
     */
    fun buildInstallIntent(
        context: Context,
        apkFile: File,
    ): Intent {
        val uri = fileUri(context, apkFile)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .apply { clipData = ClipData.newRawUri("update-apk", uri) }
    }

    /** 打开本应用的「安装未知应用」开关页；个别 ROM 没有该页时退回系统设置首页。 */
    fun openUnknownSourcesSettings(context: Context) {
        val page =
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .setData(Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(page) }
            .onFailure {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
    }
}
