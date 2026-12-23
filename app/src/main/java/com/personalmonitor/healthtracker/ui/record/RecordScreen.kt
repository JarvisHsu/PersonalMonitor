package com.personalmonitor.healthtracker.ui.record

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.data.diagnostics.Diagnostics
import com.personalmonitor.healthtracker.domain.HealthRules
import com.personalmonitor.healthtracker.domain.SaveFeedback
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.domain.VitalsValidator
import com.personalmonitor.healthtracker.ui.common.EditRecordDialog
import com.personalmonitor.healthtracker.ui.common.MeasurementTimePicker
import com.personalmonitor.healthtracker.ui.common.RecordDetailDialog
import com.personalmonitor.healthtracker.ui.common.RecordRow
import com.personalmonitor.healthtracker.ui.common.UndoBar
import com.personalmonitor.healthtracker.ui.common.VitalsForm
import com.personalmonitor.healthtracker.ui.common.VitalsFormState
import com.personalmonitor.healthtracker.ui.common.parseOptionalDouble
import com.personalmonitor.healthtracker.ui.common.parseOptionalInt
import com.personalmonitor.healthtracker.ui.common.refreshDefaultMeasurementTime
import com.personalmonitor.healthtracker.ui.common.rememberToday
import com.personalmonitor.healthtracker.ui.llm.QuickFillDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun RecordScreen(
    repository: HealthRepository,
    profile: ProfileEntity,
    llmStore: LlmConfigStore,
    llmConfigured: Boolean,
    onOpenHistory: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenLlmSettings: () -> Unit,
    onOpenTrend: () -> Unit,
    modifier: Modifier = Modifier,
    clock: () -> Long = { System.currentTimeMillis() },
) {
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val today = rememberToday(clock)
    val todayStart = remember(today) { TimeUtils.startOfDay(today) }

    val todayRecords by remember(todayStart) {
        repository.allRecords.map { records ->
            records.filter { it.measuredAt >= todayStart }
        }
    }.collectAsState(emptyList())
    val allRecords by repository.allRecords.collectAsState(emptyList())
    // allRecords 按 measured_at DESC 返回，「最近一次体重」要取第一条
    val lastWeight =
        remember(allRecords) {
            allRecords.firstOrNull { it.weightKg != null }?.weightKg
        }

    // 旋转 / Activity 重建时保留尚未提交的输入，避免用户重新填写。
    var form by rememberSaveable(stateSaver = VitalsFormState.Saver) {
        mutableStateOf(VitalsFormState(measuredAt = clock()))
    }
    var error by remember { mutableStateOf<String?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<VitalsRecordEntity?>(null) }
    var editing by remember { mutableStateOf<VitalsRecordEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<VitalsRecordEntity?>(null) }
    var showQuickFill by remember { mutableStateOf(false) }
    var undoRecord by remember { mutableStateOf<VitalsRecordEntity?>(null) }
    var saveMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(saveMessage) {
        if (saveMessage != null) {
            // 保存提示上带「去趋势页看看」操作，停留 4 秒，避免还没点到就消失。
            delay(4000)
            saveMessage = null
        }
    }

    LaunchedEffect(undoRecord) {
        if (undoRecord != null) {
            delay(8000)
            undoRecord = null
        }
    }

    // 默认测量时间：没手动选过时间就跟随当前时间——空表单每分钟刷新；填过数值当天内固定，
    // 跨天或从旧日期的保存状态恢复时立即改回 now，避免今天保存却记到昨天。
    // 手动选过时间（补录）则完全保留用户的选择。
    LaunchedEffect(form.timeManuallySet, today) {
        if (!form.timeManuallySet) {
            fun refreshOnce() {
                val before = form
                val after = refreshDefaultMeasurementTime(before, clock())
                if (after.measuredAt != before.measuredAt && before.hasUserEdits) {
                    // 填过数值的表单跨天/从旧保存状态恢复后回滚到当前时间，诊断日志留痕。
                    Diagnostics.event(
                        "TIME_ROLLOVER",
                        "from" to TimeUtils.formatFull(before.measuredAt),
                        "to" to TimeUtils.formatFull(after.measuredAt),
                        "today" to today.toString(),
                    )
                }
                form = after
            }
            refreshOnce()
            while (true) {
                delay(DEFAULT_TIME_REFRESH_MILLIS)
                refreshOnce()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            GreetingText(text = profile.name + "，今天感觉怎么样？")
            Text(
                "想填哪项填哪项，其余留空",
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    VitalsForm(
                        state = form,
                        onChange = {
                            form = it
                            error = null
                        },
                        onPickTime = { showTimePicker = true },
                        errorMessage = error,
                        lastWeight = lastWeight,
                        wrapPeriodChips = true,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = save@{
                            val systolic = parseOptionalInt(form.systolic)
                            val diastolic = parseOptionalInt(form.diastolic)
                            val pulse = parseOptionalInt(form.pulse)
                            val weight = parseOptionalDouble(form.weight)
                            listOf(
                                form.systolic to systolic,
                                form.diastolic to diastolic,
                                form.pulse to pulse,
                                form.weight to weight,
                            ).forEach { (text, value) ->
                                if (text.isNotBlank() && value == null) {
                                    error = "请检查输入，需填写有效数字"
                                    return@save
                                }
                            }
                            when (val result = VitalsValidator.validate(systolic, diastolic, pulse, weight)) {
                                is VitalsValidator.Result.Error -> error = result.message
                                VitalsValidator.Result.Ok -> {
                                    error = null
                                    val now = clock()
                                    // 没手动选过时间时，保存前再兜底一次：日期已经变了就用 now，
                                    // 不允许把今天的记录写成昨天的日期（跨天 / 旧保存状态恢复）。
                                    val savedAt =
                                        if (form.timeManuallySet) {
                                            form.measuredAt
                                        } else {
                                            refreshDefaultMeasurementTime(form, now).measuredAt
                                        }
                                    val summary =
                                        listOfNotNull(
                                            systolic?.let { "高压 $it" },
                                            diastolic?.let { "低压 $it" },
                                            pulse?.let { "脉搏 $it" },
                                            weight?.let { "体重 ${HealthRules.formatOneDecimal(it)}" },
                                        ).joinToString(" · ")
                                    // 只记时间与开关，不记健康数值：排查「记错日期」类问题靠这几项。
                                    val kinds =
                                        listOfNotNull(
                                            "BP".takeIf { systolic != null || diastolic != null },
                                            "PULSE".takeIf { pulse != null },
                                            "WEIGHT".takeIf { weight != null },
                                        ).joinToString(",")
                                    Diagnostics.event(
                                        "RECORD_SAVE",
                                        "now" to TimeUtils.formatFull(now),
                                        "formTime" to TimeUtils.formatFull(form.measuredAt),
                                        "savedAt" to TimeUtils.formatFull(savedAt),
                                        "daysAgo" to TimeUtils.daysAgoOf(savedAt, now),
                                        "manual" to form.timeManuallySet,
                                        "edited" to form.hasUserEdits,
                                        "kinds" to kinds,
                                    )
                                    scope.launch {
                                        repository.addRecord(
                                            VitalsRecordEntity(
                                                measuredAt = savedAt,
                                                systolic = systolic,
                                                diastolic = diastolic,
                                                pulse = pulse,
                                                weightKg = weight,
                                                createdAt = now,
                                                periodTag = form.period,
                                            ),
                                        )
                                        // 保存成功先收起软键盘，否则下方「已保存」提示与今天的记录都被挡住。
                                        keyboardController?.hide()
                                        form = VitalsFormState(measuredAt = clock())
                                        saveMessage =
                                            SaveFeedback.message(
                                                measuredAt = savedAt,
                                                now = now,
                                                summary = summary,
                                            )
                                    }
                                }
                            }
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp),
                    ) {
                        Text("保存记录")
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (llmConfigured) {
                    OutlinedButton(
                        onClick = { showQuickFill = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("一句话填写")
                    }
                    OutlinedButton(
                        onClick = onOpenImport,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("导入历史")
                    }
                } else {
                    TextButton(onClick = onOpenLlmSettings) {
                        Text("用大模型一键填写 ›")
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "今天的记录",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "  " + todayRecords.size + " 条",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenHistory) {
                    Text("全部记录 ›")
                }
            }
            if (todayRecords.isEmpty()) {
                Text(
                    "还没有记录",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                Column {
                    todayRecords.forEachIndexed { index, record ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        RecordRow(
                            record = record,
                            showDate = false,
                            onEdit = { editing = record },
                            onDelete = { pendingDelete = record },
                            onClick = { detail = record },
                        )
                    }
                }
            }
            // 底部导航栏与系统手势条的留白由 AppRoot 的 Scaffold innerPadding 提供，
            // 这里只给滚动内容收尾，不要再叠加 navigationBars padding，否则会出现双份留白。
            Spacer(modifier = Modifier.height(28.dp))
        }

        saveMessage?.let { message ->
            UndoBar(
                message = message,
                // 首次记录后的轻提示：不弹窗、不改布局，点一下就能去看趋势。
                actionLabel = "去趋势页看看 →",
                onAction = onOpenTrend,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (saveMessage == null) {
            undoRecord?.let { record ->
                UndoBar(
                    message = "已删除 " + TimeUtils.formatTime(record.measuredAt) + " 的记录",
                    onUndo = {
                        undoRecord = null
                        scope.launch {
                            runCatching { repository.addRecord(record.copy(id = 0L)) }
                                .onSuccess {
                                    Log.d("UndoRestore", "恢复成功 newId=" + it + " old=" + record.id)
                                }.onFailure {
                                    Log.e("UndoRestore", "恢复失败", it)
                                }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        if (showTimePicker) {
            MeasurementTimePicker(
                initialMillis = form.measuredAt,
                onDismiss = { showTimePicker = false },
                onConfirm = { millis ->
                    form = form.copy(measuredAt = millis, timeManuallySet = true)
                    Diagnostics.event(
                        "TIME_PICKED",
                        "picked" to TimeUtils.formatFull(millis),
                        "daysAgo" to TimeUtils.daysAgoOf(millis, clock()),
                    )
                    showTimePicker = false
                },
            )
        }

        detail?.let { record ->
            RecordDetailDialog(
                record = record,
                heightCm = profile.heightCm,
                onDismiss = { detail = null },
                onEdit = {
                    editing = record
                    detail = null
                },
                onDelete = {
                    pendingDelete = record
                    detail = null
                },
            )
        }

        editing?.let { record ->
            EditRecordDialog(
                record = record,
                onDismiss = { editing = null },
                onSave = { updated ->
                    scope.launch { repository.updateRecord(updated) }
                    editing = null
                },
            )
        }

        if (showQuickFill) {
            QuickFillDialog(
                store = llmStore,
                onDismiss = { showQuickFill = false },
                onParsed = { parsed ->
                    Diagnostics.event(
                        "QUICKFILL_PARSED",
                        "measuredAt" to (parsed.measuredAt?.let { TimeUtils.formatFull(it) } ?: "-"),
                        "daysAgo" to (parsed.measuredAt?.let { TimeUtils.daysAgoOf(it, clock()) } ?: "-"),
                    )
                    val current = form
                    form =
                        current.copy(
                            systolic = parsed.systolic?.toString() ?: current.systolic,
                            diastolic = parsed.diastolic?.toString() ?: current.diastolic,
                            pulse = parsed.pulse?.toString() ?: current.pulse,
                            weight = parsed.weightKg?.let { HealthRules.formatOneDecimal(it) } ?: current.weight,
                            measuredAt = parsed.measuredAt ?: current.measuredAt,
                            timeManuallySet = current.timeManuallySet || parsed.measuredAt != null,
                        )
                    showQuickFill = false
                    error = null
                },
            )
        }

        pendingDelete?.let { record ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("删除这条记录？") },
                text = {
                    Text(TimeUtils.formatFull(record.measuredAt) + " 的记录将被永久删除。")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch { repository.deleteRecord(record.id) }
                            undoRecord = record
                            pendingDelete = null
                        },
                    ) {
                        Text("删除")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text("取消")
                    }
                },
            )
        }
    }
}

/**
 * 顶部问候语：按实际可用宽度从 titleLarge 起逐级降档，挑第一个能单行放下的字号。
 *
 * 320dp 宽 + 系统字号 1.5× 时，titleLarge 会把「样？」挤到第二行；降一档字号后整句仍是一行。
 * 字号全部取自 [MaterialTheme.typography]，不硬编码 sp；超长名字最多两行并省略兜底。
 */
@Composable
private fun GreetingText(text: String) {
    val measurer = rememberTextMeasurer()
    val typography = MaterialTheme.typography
    BoxWithConstraints {
        // 页面在 verticalScroll 里，宽度有界：直接拿约束宽度（px）和量出来的整行宽度比
        val availableWidth = constraints.maxWidth
        val style =
            remember(text, availableWidth, typography.titleLarge, typography.titleMedium, typography.titleSmall) {
                listOf(typography.titleLarge, typography.titleMedium, typography.titleSmall)
                    .firstOrNull { candidate ->
                        measurer
                            .measure(
                                text = text,
                                style = candidate,
                                softWrap = false,
                            ).size.width <= availableWidth
                    } ?: typography.titleSmall
            }
        Text(
            text = text,
            style = style,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 空表单时默认测量时间的刷新间隔：一分钟一次，页面显示精确到分钟，足够跟手。 */
private const val DEFAULT_TIME_REFRESH_MILLIS = 60_000L
