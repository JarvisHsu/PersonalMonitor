package com.personalmonitor.healthtracker.ui.llm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.domain.llm.LlmConfig

@Composable
fun LlmSettingsScreen(
    store: LlmConfigStore,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var llmConfig by remember { mutableStateOf(store.load()) }
    var baseUrl by remember { mutableStateOf(llmConfig.baseUrl) }
    var apiKey by remember { mutableStateOf(llmConfig.apiKey) }
    var model by remember { mutableStateOf(llmConfig.model) }
    var keyVisible by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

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
                    .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = "大模型辅助配置",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp),
        ) {
            Text(
                text = "配置一个 OpenAI 兼容的大模型接口，用于两件事：① 把一段文字解析成多条历史记录；② 用一句话快速填写当天数据。模型不参与任何健康解读。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it.trim() },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("接口地址") },
                        placeholder = { Text("https://api.deepseek.com/v1") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true,
                    )
                    Text(
                        text = "填到 /v1 这一级即可，程序会自动拼接 /chat/completions",
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it.trim() },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("API Key") },
                        trailingIcon = {
                            TextButton(onClick = { keyVisible = !keyVisible }) {
                                Text(if (keyVisible) "隐藏" else "显示")
                            }
                        },
                        visualTransformation =
                            if (keyVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it.trim() },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("模型名称") },
                        placeholder = { Text("deepseek-chat") },
                        singleLine = true,
                    )
                    if (message != null) {
                        Text(
                            text = message!!,
                            modifier = Modifier.padding(top = 10.dp),
                            color =
                                if (messageIsError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val saveAction =
                        remember(store, onSaved) {
                            {
                                val config = LlmConfig(baseUrl = baseUrl, apiKey = apiKey, model = model)
                                if (config.baseUrl.isBlank()) {
                                    messageIsError = true
                                    message = "请填写接口地址"
                                } else if (config.apiKey.isBlank()) {
                                    messageIsError = true
                                    message = "请填写 API Key"
                                } else if (config.model.isBlank()) {
                                    messageIsError = true
                                    message = "请填写模型名称"
                                } else {
                                    store.save(config)
                                    llmConfig = store.load()
                                    messageIsError = false
                                    message = "已保存"
                                    onSaved()
                                }
                            }
                        }
                    val clearAction =
                        remember(store, onSaved) {
                            {
                                store.clear()
                                llmConfig = store.load()
                                baseUrl = ""
                                apiKey = ""
                                model = ""
                                messageIsError = false
                                message = "已清除配置"
                                onSaved()
                            }
                        }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Button(
                            onClick = saveAction,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("保存配置")
                        }
                        TextButton(onClick = clearAction) {
                            Text("清除")
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (!llmConfig.isComplete) {
                Text(
                    text =
                        "当前生效配置：" + llmConfig.chatCompletionsUrl() +
                            "\n模型：" + llmConfig.model +
                            "\n密钥：" + llmConfig.maskedKey(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.height(12.dp))
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "隐私说明",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text =
                            "• 配置与密钥仅保存在本机应用私有目录。\n" +
                                "• 调用时只会把你本次输入的文本发给上面这个地址，不会发送你的历史记录或身高姓名。\n" +
                                "• 不配置或清除配置后，应用完全不联网。\n" +
                                "• 解析结果必须经你确认后才写入数据库，模型不具备直接写库能力。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}
