package com.personalmonitor.healthtracker.ui.llm

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.domain.llm.LlmClient
import com.personalmonitor.healthtracker.domain.llm.LlmOutcome
import com.personalmonitor.healthtracker.domain.llm.LlmResponseParser
import com.personalmonitor.healthtracker.domain.llm.ParseResult
import com.personalmonitor.healthtracker.domain.llm.ParsedRecord
import kotlinx.coroutines.launch

@Composable
fun QuickFillDialog(
    store: LlmConfigStore,
    onDismiss: () -> Unit,
    onParsed: (ParsedRecord) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val config = remember { store.load() }
    val keyboard = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        keyboard?.hide()
        if (text.isBlank()) {
            error = "请先输入一句话"
            return
        }
        loading = true
        error = null
        scope.launch {
            when (val outcome = LlmClient(config).extract(text, quickFill = true)) {
                is LlmOutcome.Error -> {
                    loading = false
                    error = outcome.message
                }

                is LlmOutcome.Content -> {
                    when (val parseResult = LlmResponseParser.parse(outcome.text)) {
                        is ParseResult.Failure -> {
                            loading = false
                            error = parseResult.message
                        }

                        is ParseResult.Success -> {
                            loading = false
                            val record = parseResult.records.firstOrNull { it.isValid }
                            if (record == null) {
                                error = parseResult.records.firstOrNull()?.invalidReason
                                    ?: "解析结果中没有可用的记录"
                            } else {
                                onParsed(record)
                            }
                        }
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { submit() },
                enabled = !loading,
            ) {
                Text(if (loading) "解析中…" else "填入表单")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
        title = {
            Text("一句话填写")
        },
        text = {
            Column {
                Text(
                    text = "用日常说法描述这次测量，例如：今早 138/88，脉搏 72，体重 70.5。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("描述") },
                    maxLines = 4,
                    minLines = 2,
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
    )
}
