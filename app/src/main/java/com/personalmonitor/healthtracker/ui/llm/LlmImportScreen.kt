package com.personalmonitor.healthtracker.ui.llm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.RecordBatchImporter
import com.personalmonitor.healthtracker.domain.RecordDeduplicator
import com.personalmonitor.healthtracker.domain.ReportBuilder
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.domain.llm.HttpTransport
import com.personalmonitor.healthtracker.domain.llm.LlmClient
import com.personalmonitor.healthtracker.domain.llm.LlmOutcome
import com.personalmonitor.healthtracker.domain.llm.LlmResponseParser
import com.personalmonitor.healthtracker.domain.llm.ParseResult
import com.personalmonitor.healthtracker.domain.llm.ParsedRecord
import com.personalmonitor.healthtracker.domain.llm.UrlConnectionTransport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun LlmImportScreen(
    repository: HealthRepository,
    store: LlmConfigStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // 传输层可注入：默认走真实 HTTP，测试可以传一个假的 transport 覆盖成功/失败路径
    transport: HttpTransport = UrlConnectionTransport(),
) {
    val scope = rememberCoroutineScope()
    val config = remember { store.load() }
    val keyboard = LocalSoftwareKeyboardController.current
    val allRecords by repository.allRecords.collectAsState(emptyList())
    var importing by remember { mutableStateOf(false) }
    var rawText by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("") }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    var parsed by remember { mutableStateOf<List<ParsedRecord>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }

    fun cancelParse() {
        job?.cancel()
        job = null
        loading = false
        stage = ""
        // 取消是正常操作，不该用错误样式渲染
        error = null
        notice = "已取消本次解析"
    }

    fun doParse() {
        keyboard?.hide()
        if (rawText.isBlank()) {
            error = "请先粘贴要解析的文本"
            return
        }
        loading = true
        error = null
        notice = null
        result = null
        parsed = null
        stage = "准备请求…"
        elapsedSeconds = 0
        val startedAt = System.currentTimeMillis()
        job =
            scope.launch {
                val ticker =
                    launch {
                        while (isActive) {
                            elapsedSeconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                            delay(300)
                        }
                    }
                try {
                    stage = "等待模型响应…"
                    when (val outcome = LlmClient(config, transport).extract(rawText)) {
                        is LlmOutcome.Error -> {
                            loading = false
                            stage = ""
                            error = outcome.message
                        }

                        is LlmOutcome.Content -> {
                            stage = "解析返回内容…"
                            when (val parseResult = LlmResponseParser.parse(outcome.text)) {
                                is ParseResult.Failure -> {
                                    loading = false
                                    stage = ""
                                    error = parseResult.message
                                }

                                is ParseResult.Success -> {
                                    elapsedSeconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                                    loading = false
                                    stage = ""
                                    val existingKeys =
                                        allRecords
                                            .map { RecordDeduplicator.identityKey(it) }
                                            .toSet()
                                    val seen = mutableSetOf<String>()
                                    val records =
                                        parseResult.records.map { record ->
                                            val key =
                                                RecordDeduplicator.keyOf(
                                                    record.measuredAt,
                                                    record.systolic,
                                                    record.diastolic,
                                                    record.pulse,
                                                    record.weightKg,
                                                )
                                            record.copy(duplicate = existingKeys.contains(key) && seen.add(key))
                                        }
                                    parsed = records
                                    val duplicateCount = records.count { it.duplicate }
                                    val swappedCount = records.count { it.swappedBloodPressure }
                                    result = "解析完成，用时约 " + elapsedSeconds + " 秒，共 " + records.size + " 条" + (
                                        if (swappedCount > 0) {
                                            "（其中 " + swappedCount + " 条已自动纠正血压顺序）"
                                        } else if (duplicateCount > 0) {
                                            "，" + duplicateCount + " 条与已有记录重复将跳过"
                                        } else {
                                            ""
                                        }
                                    )
                                }
                            }
                        }
                    }
                } finally {
                    ticker.cancel()
                }
            }
    }

    fun doImport() {
        keyboard?.hide()
        if (importing) {
            return
        }
        val pending = parsed ?: return
        val valid = pending.filter { it.isValid }
        if (valid.isEmpty()) {
            error = "没有可导入的有效记录"
            return
        }
        importing = true
        scope.launch {
            val entities = RecordBatchImporter.fromParsed(valid)
            val partition = RecordBatchImporter.partition(entities)
            val dedupe = RecordDeduplicator.dedupe(allRecords, partition.accepted)
            repository.addRecords(dedupe.unique)
            importing = false
            parsed = null
            rawText = ""
            error = null
            result = "已导入 " + dedupe.unique.size + " 条记录" +
                (if (dedupe.duplicatesSkipped > 0) "，跳过 " + dedupe.duplicatesSkipped + " 条重复" else "") +
                (if (partition.rejected.isNotEmpty()) "，" + partition.rejected.size + " 条非法被跳过" else "")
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
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = "导入历史数据",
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
                text = "把历史数据按任意格式粘贴进来，例如“10月1日 138/88 脉搏72 体重70.5，10月2日 142/90”。模型会解析成记录，你确认后才写入。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it.take(3000) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading,
                label = { Text("原始文本") },
                supportingText = {
                    Text("${rawText.length}/3000")
                },
                minLines = 5,
                maxLines = 12,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Button(
                    onClick = { doParse() },
                    modifier = Modifier.weight(1f),
                    enabled = !loading,
                ) {
                    Text(if (loading) "解析中…" else "解析")
                }
                if (loading) {
                    OutlinedButton(
                        onClick = { cancelParse() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消")
                    }
                } else if (parsed != null) {
                    OutlinedButton(
                        onClick = { doImport() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("确认导入 " + (parsed?.count { it.isValid } ?: 0) + " 条")
                    }
                }
            }
            if (loading) {
                Spacer(Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(
                                text = stage,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "已等待 " + elapsedSeconds + " 秒 · 大模型首字通常需要 3~10 秒，请稍候",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = error!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (notice != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = notice!!,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (result != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = result!!,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val parsedRecords = parsed
            if (parsedRecords != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "解析结果（" + parsedRecords.size + " 条，可逐条删除）",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column {
                        parsedRecords.forEachIndexed { index, record ->
                            if (index > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            ParsedRow(
                                record = record,
                                onRemove = {
                                    parsed = parsedRecords.filterIndexed { position, _ -> position != index }
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun ParsedRow(
    record: ParsedRecord,
    onRemove: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.measuredAt?.let { TimeUtils.formatFull(it) } ?: "时间未知",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text =
                        (record.systolic?.toString() ?: ReportBuilder.PLACEHOLDER) + "/" +
                            (record.diastolic?.toString() ?: ReportBuilder.PLACEHOLDER) + " mmHg · " +
                            (record.pulse?.toString() ?: ReportBuilder.PLACEHOLDER) + " 次/分 · " +
                            (record.weightKg?.let { HealthRules.formatOneDecimal(it) } ?: ReportBuilder.PLACEHOLDER) +
                            " kg",
                    modifier = Modifier.padding(top = 2.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
                if (record.duplicate) {
                    Text(
                        text = "与已有记录重复，导入时会自动跳过",
                        modifier =
                            Modifier
                                .padding(top = 4.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(4.dp),
                                ).padding(horizontal = 6.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (record.swappedBloodPressure) {
                    Text(
                        text = "已纠正血压顺序（原文应为低压在前）",
                        modifier =
                            Modifier
                                .padding(top = 4.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(4.dp),
                                ).padding(horizontal = 6.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (!record.isValid) {
                    Text(
                        text = record.invalidReason ?: "无法导入",
                        modifier =
                            Modifier
                                .padding(top = 4.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(4.dp),
                                ).padding(horizontal = 6.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            TextButton(onClick = onRemove) {
                Text("删除")
            }
        }
    }
}
