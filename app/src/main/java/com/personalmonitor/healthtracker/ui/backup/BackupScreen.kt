package com.personalmonitor.healthtracker.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.personalmonitor.healthtracker.data.BackupStampStore
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.diagnostics.Diagnostics
import com.personalmonitor.healthtracker.domain.BackupCodec
import com.personalmonitor.healthtracker.domain.BackupPayload
import com.personalmonitor.healthtracker.domain.BackupResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupScreen(
    repository: HealthRepository,
    profile: ProfileEntity,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupStampStore = remember(context) { BackupStampStore(context) }
    val records by repository.allRecords.collectAsState(emptyList())
    var status by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<BackupPayload?>(null) }

    fun report(
        message: String,
        isError: Boolean,
    ) {
        status = message
        statusIsError = isError
    }

    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                busy = true
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val text = BackupCodec.encode(profile, records)
                                context.contentResolver.openOutputStream(uri)?.use { output ->
                                    output.write(text.toByteArray(Charsets.UTF_8))
                                } ?: error("无法写入所选位置")
                                records.size
                            }
                        }
                    busy = false
                    val failure = result.exceptionOrNull()
                    if (failure == null) {
                        // 只有真的写成功才记时间戳，导入与失败都不记
                        backupStampStore.markBackedUp()
                        Diagnostics.event("BACKUP_EXPORT", "result" to "ok", "count" to result.getOrThrow())
                        report("已导出 ${result.getOrThrow()} 条记录", false)
                    } else {
                        Diagnostics.event(
                            "BACKUP_EXPORT",
                            "result" to "failed",
                            "error" to failure.javaClass.simpleName,
                        )
                        report("导出失败：写入备份文件出错，请重试", true)
                    }
                }
            }
        }

    val importLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                busy = true
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val text =
                                    context.contentResolver.openInputStream(uri)?.use { input ->
                                        String(input.readBytes(), Charsets.UTF_8)
                                    } ?: error("无法读取所选文件")
                                BackupCodec.decode(text)
                            }.getOrElse { failure ->
                                BackupResult.Failure("读取失败：${failure.message ?: "未知错误"}")
                            }
                        }
                    busy = false
                    when (result) {
                        is BackupResult.Failure -> {
                            Diagnostics.event("BACKUP_IMPORT", "stage" to "decode", "result" to "failed")
                            report(result.message, true)
                        }
                        is BackupResult.Success -> {
                            Diagnostics.event(
                                "BACKUP_IMPORT",
                                "stage" to "decode",
                                "result" to "ok",
                                "records" to result.payload.records.size,
                                "profile" to (result.payload.profile != null),
                            )
                            if (result.payload.records.isEmpty()) {
                                report("备份文件里没有记录", true)
                            } else {
                                pendingImport = result.payload
                            }
                        }
                    }
                }
            }
        }

    fun applyImport(
        payload: BackupPayload,
        replaceAll: Boolean,
    ) {
        busy = true
        scope.launch {
            val executed =
                withContext(Dispatchers.IO) {
                    if (replaceAll) {
                        // 一个事务里「清空 + 写入」，避免中途失败留下删了一半的数据
                        repository.replaceRecords(payload.records.map { it.copy(id = 0L) })
                        payload.records.size to 0
                    } else {
                        val merge = BackupCodec.merge(records, payload.records)
                        repository.addRecords(merge.added.map { it.copy(id = 0L) })
                        merge.added.size to merge.skipped
                    }
                }
            if (replaceAll) {
                payload.profile?.let { repository.saveProfile(it.name, it.heightCm) }
            }
            busy = false
            pendingImport = null
            val (added, skipped) = executed
            Diagnostics.event(
                "BACKUP_IMPORT",
                "stage" to "apply",
                "result" to "ok",
                "replaceAll" to replaceAll,
                "added" to added,
                "skipped" to skipped,
            )
            val skippedText = if (skipped > 0) "，跳过 $skipped 条重复记录" else ""
            report("恢复完成：新增 $added 条$skippedText", false)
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
                text = "数据备份与恢复",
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
            Text(
                text = "记录只存在这台手机的应用私有目录里。换手机、误卸载、清除应用数据都会让记录永久消失，建议定期导出一份备份文件。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "导出备份",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "当前共 ${records.size} 条记录",
                        modifier = Modifier.padding(top = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { exportLauncher.launch(BackupCodec.defaultFileName()) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && records.isNotEmpty(),
                    ) {
                        Text(if (records.isEmpty()) "暂无记录可导出" else "选择位置并导出")
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "从备份恢复",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "默认按「测量时间 + 四项指标」去重合并，重复导入不会翻倍",
                        modifier = Modifier.padding(top = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                    ) {
                        Text("选择备份文件")
                    }
                }
            }
            if (status != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = status!!,
                    color =
                        if (statusIsError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "备份文件包含你的姓名、身高与全部记录，请妥善保存，不要随意发给他人。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    val payload = pendingImport
    if (payload != null) {
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            confirmButton = {
                TextButton(onClick = { applyImport(payload, true) }) {
                    Text("覆盖导入", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingImport = null }) {
                        Text("取消")
                    }
                    TextButton(onClick = { applyImport(payload, false) }) {
                        Text("合并导入")
                    }
                }
            },
            title = { Text("选择恢复方式") },
            text = {
                val size = payload.records.size
                val profileText = payload.profile?.let { "，档案：${it.name} / ${it.heightCm} cm" } ?: ""
                val droppedNotice = if (payload.profileDropped) "\n备份里的档案信息无效，档案未恢复。" else ""
                Text("备份文件包含 $size 条记录$profileText。$droppedNotice\n\n合并：保留现有记录，只补充备份里没有的。\n覆盖：先清空现有全部记录，再导入备份。")
            },
        )
    }
}
