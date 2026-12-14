package com.personalmonitor.healthtracker.ui.update

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.update.ApkSigning
import com.personalmonitor.healthtracker.data.update.DownloadResult
import com.personalmonitor.healthtracker.data.update.InstallPrepareResult
import com.personalmonitor.healthtracker.data.update.SignatureCheck
import com.personalmonitor.healthtracker.data.update.UpdateCheckResult
import com.personalmonitor.healthtracker.data.update.UpdateChecker
import com.personalmonitor.healthtracker.data.update.UpdateDownloader
import com.personalmonitor.healthtracker.data.update.UpdateInstallPreparer
import com.personalmonitor.healthtracker.data.update.UpdateInstaller
import com.personalmonitor.healthtracker.data.update.UpdatePrefs
import com.personalmonitor.healthtracker.domain.update.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * 「检查更新」页：检查 → 下载 → 双校验 → 准备安装 → 唤起系统安装器。
 *
 * 界面明确写出「Android 不允许静默安装」：点击安装后仍要在系统弹窗里确认。
 * 下载 / 校验失败只显示「更新包校验失败」，不会发起任何安装 Intent。
 */
@Composable
fun UpdateScreen(
    repository: HealthRepository,
    currentVersionName: String,
    currentVersionCode: Int,
    onBack: () -> Unit,
    checker: UpdateChecker? = null,
    downloader: UpdateDownloader? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { UpdatePrefs(context) }
    val actualChecker = checker ?: remember { UpdateChecker() }
    val actualDownloader = downloader ?: remember { UpdateDownloader() }
    val preparer = remember(context, repository) { UpdateInstallPreparer(context, repository, prefs) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(mainHandler) {
        onDispose { mainHandler.removeCallbacksAndMessages(null) }
    }

    var checking by remember { mutableStateOf(false) }
    var release by remember { mutableStateOf<ReleaseInfo?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var verified by remember { mutableStateOf(false) }
    var installing by remember { mutableStateOf(false) }
    var preparedNote by remember { mutableStateOf<String?>(null) }
    var permissionDialog by remember { mutableStateOf(false) }

    fun report(
        message: String,
        isError: Boolean,
    ) {
        status = message
        statusIsError = isError
    }

    fun check() {
        if (checking) return
        checking = true
        status = null
        release = null
        verified = false
        preparedNote = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { actualChecker.check(currentVersionName, currentVersionCode) }
            checking = false
            prefs.markChecked()
            when (result) {
                is UpdateCheckResult.Available -> {
                    release = result.release
                    prefs.saveAvailable(result.release)
                }
                UpdateCheckResult.UpToDate -> {
                    prefs.clearAvailable()
                    report("已是最新版本", false)
                }
                is UpdateCheckResult.Unavailable -> report("暂时无法检查更新", true)
            }
        }
    }

    fun download(info: ReleaseInfo) {
        if (downloading) return
        downloading = true
        verified = false
        progress = 0f
        status = null
        scope.launch {
            val target = File(File(context.cacheDir, "update"), "app-update.apk")
            val result =
                withContext(Dispatchers.IO) {
                    actualDownloader.download(info, target) { value ->
                        mainHandler.post { progress = value }
                    }
                }
            downloading = false
            when (result) {
                is DownloadResult.Failure -> report(result.message, true)
                is DownloadResult.Success -> {
                    val signature = withContext(Dispatchers.IO) { ApkSigning.verify(context, result.file) }
                    if (signature is SignatureCheck.SameSigner) {
                        verified = true
                        progress = 1f
                        report("校验通过：SHA-256 与签名一致", false)
                    } else {
                        runCatching { result.file.delete() }
                        report("更新包校验失败", true)
                    }
                }
            }
        }
    }

    fun install() {
        if (installing) return
        if (!UpdateInstaller.canRequestPackageInstalls(context)) {
            permissionDialog = true
            return
        }
        installing = true
        preparedNote = null
        report("正在生成升级前快照与备份…", false)
        scope.launch {
            val prepared = withContext(Dispatchers.IO) { preparer.prepare(currentVersionName, currentVersionCode) }
            installing = false
            when (prepared) {
                is InstallPrepareResult.Blocked -> report(prepared.message, true)
                is InstallPrepareResult.Ready -> {
                    preparedNote =
                        "已备份 ${prepared.preparation.baseline.recordCount} 条记录，快照：" +
                        (prepared.preparation.snapshotName ?: "无（数据库为空）") +
                        "\n备份文件：" + prepared.preparation.backupPath
                    val target = File(File(context.cacheDir, "update"), "app-update.apk")
                    val launched =
                        runCatching { context.startActivity(UpdateInstaller.buildInstallIntent(context, target)) }
                    if (launched.isSuccess) {
                        report("已打开系统安装器，请在弹窗中确认安装", false)
                    } else {
                        report("无法打开系统安装器，请检查是否允许安装未知应用", true)
                    }
                }
            }
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "返回",
                )
            }
            Text(
                text = "检查更新",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = "当前版本",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "v$currentVersionName（versionCode $currentVersionCode）",
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "更新来自 GitHub Releases，请求只带 User-Agent，不上报设备信息。",
                        modifier = Modifier.padding(top = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { check() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !checking && !downloading && !installing,
                    ) {
                        if (checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.size(8.dp))
                        }
                        Text(if (checking) "正在检查…" else "检查更新")
                    }
                }
            }
            release?.let { info ->
                Spacer(Modifier.height(14.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "发现新版本 v${info.versionName}",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "安装包 " + formatSize(info.sizeBytes) + " · 发布说明已公布 SHA-256",
                            modifier = Modifier.padding(top = 2.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        if (info.notes.isNotBlank()) {
                            Text(
                                text = info.notes.trim().take(MAX_NOTES_CHARS),
                                modifier = Modifier.padding(top = 8.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        if (!verified) {
                            Button(
                                onClick = { download(info) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !downloading && !installing,
                            ) {
                                Text(if (downloading) "正在下载…" else "下载并校验")
                            }
                            if (downloading) {
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = "已下载 ${(progress * 100).toInt()}%",
                                    modifier = Modifier.padding(top = 4.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        } else {
                            Text(
                                text = "双校验通过：SHA-256 与 APK 签名均一致",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { install() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !installing,
                            ) {
                                Text(if (installing) "正在准备安装…" else "安装更新")
                            }
                            Text(
                                text =
                                    "安装前会自动生成数据库快照与 JSON 备份。Android 不允许应用静默安装，" +
                                        "点击后请在系统安装器中确认。",
                                modifier = Modifier.padding(top = 8.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
            status?.let { message ->
                Spacer(Modifier.height(14.dp))
                Text(
                    text = message,
                    color =
                        if (statusIsError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            preparedNote?.let { note ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = note,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text =
                    "更新包只从本仓库的 GitHub Release 下载；下载完成后先比对发布说明里的 SHA-256，" +
                        "再比对 APK 签名与本机已安装版本是否一致。任一不一致都会删除文件并停止安装。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    if (permissionDialog) {
        AlertDialog(
            onDismissRequest = { permissionDialog = false },
            title = { Text("需要允许安装未知应用") },
            text = {
                Text(
                    "请到系统设置里为本应用打开「允许安装未知应用」，回到这里再点「安装更新」。" +
                        "应用不会尝试绕过系统限制静默安装。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionDialog = false
                        UpdateInstaller.openUnknownSourcesSettings(context)
                    },
                ) {
                    Text("去设置")
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

private fun formatSize(bytes: Long): String =
    when {
        bytes <= 0L -> "大小未知"
        bytes >= MEBIBYTE -> String.format(Locale.US, "%.1f MB", bytes / MEBIBYTE.toDouble())
        else -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }

private const val MEBIBYTE = 1024L * 1024L
private const val MAX_NOTES_CHARS = 1_200
