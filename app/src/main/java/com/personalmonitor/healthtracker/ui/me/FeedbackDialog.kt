package com.personalmonitor.healthtracker.ui.me

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.personalmonitor.healthtracker.data.diagnostics.Diagnostics

/**
 * 「反馈与建议」弹窗：不登录也能把问题或建议带走。
 *
 * 三条出口共用同一份文本「描述 + 空行 + 环境信息 +（默认附带）诊断日志」：复制到剪贴板、
 * 发给其他应用、或仍去 GitHub 提 issue。描述为空时前两条禁用；取消/关闭后输入清空。
 * 诊断日志只含事件与时间等元数据，不含健康数值；用户可以取消勾选不带。
 */
@Composable
fun FeedbackDialog(
    onDismiss: () -> Unit,
    onOpenGitHub: () -> Unit,
    envText: String = FeedbackEnv.current(),
    diagnosticsText: String = Diagnostics.text(),
) {
    val context = LocalContext.current
    var description by rememberSaveable { mutableStateOf("") }
    var attachLogs by rememberSaveable { mutableStateOf(true) }
    val canSubmit = description.isNotBlank()
    val logs = diagnosticsText.trim()
    val payload = FeedbackEnv.withDescription(description, envText, if (attachLogs) logs else "")

    val dismiss: () -> Unit = {
        description = ""
        onDismiss()
    }
    val copy: () -> Unit = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, payload))
        Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
    }
    val send: () -> Unit = {
        val sendIntent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, payload)
            }
        context.startActivity(Intent.createChooser(sendIntent, "发送到其他应用"))
    }

    Dialog(onDismissRequest = dismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier =
                    Modifier
                        .padding(24.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "反馈与建议",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag(DESCRIPTION_TAG),
                    placeholder = { Text("请描述你遇到的问题或想要的功能") },
                    minLines = 4,
                    maxLines = 8,
                )
                Spacer(Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = envText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (logs.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = attachLogs,
                            onCheckedChange = { attachLogs = it },
                            modifier = Modifier.testTag(LOGS_TOGGLE_TAG),
                        )
                        Text(
                            text = "附带诊断日志（${logs.lines().size} 条，不含健康数值）",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (attachLogs) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = diagnosticPreview(logs),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = dismiss) { Text("取消") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onOpenGitHub) { Text("在 GitHub 上提") }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = copy,
                        enabled = canSubmit,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("复制")
                    }
                    Button(
                        onClick = send,
                        enabled = canSubmit,
                        modifier = Modifier.weight(1.8f),
                    ) {
                        Text("发送到其他应用")
                    }
                }
            }
        }
    }
}

private const val CLIP_LABEL = "反馈与建议"

/** Compose 测试用它定位多行输入框。 */
internal const val DESCRIPTION_TAG = "feedback-description"

/** Compose 测试用它定位「附带诊断日志」勾选框。 */
internal const val LOGS_TOGGLE_TAG = "feedback-logs-toggle"

/** 弹窗里只预览最近 [maxLines] 行；完整日志随文本一起复制/分享。 */
internal fun diagnosticPreview(
    logs: String,
    maxLines: Int = 6,
): String {
    val lines = logs.trim().lines()
    return if (lines.size <= maxLines) {
        lines.joinToString("\n")
    } else {
        "…\n" + lines.takeLast(maxLines).joinToString("\n")
    }
}
