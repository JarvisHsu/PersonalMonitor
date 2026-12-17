@file:OptIn(ExperimentalMaterial3Api::class)

package com.personalmonitor.healthtracker.ui.export

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.content.ContextCompat
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.domain.CsvExporter
import com.personalmonitor.healthtracker.domain.ReportBuilder
import com.personalmonitor.healthtracker.domain.ReportChart
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.common.rememberToday
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun ExportScreen(
    repository: HealthRepository,
    profile: ProfileEntity,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    clock: () -> Long = { System.currentTimeMillis() },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val records by repository.allRecords.collectAsState(emptyList())
    val today = rememberToday(clock)
    var startDate by remember { mutableStateOf(today.minusDays(6)) }
    var endDate by remember { mutableStateOf(today) }
    // 只跟随今天的「默认近 7 天」窗口：用户手动改过日期后就不再自动跳
    var rangeFollowsToday by remember { mutableStateOf(true) }
    LaunchedEffect(today) {
        if (rangeFollowsToday) {
            startDate = today.minusDays(6)
            endDate = today
        }
    }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }
    var chartMetric by remember { mutableStateOf(ReportChart.BLOOD_PRESSURE) }
    val startMillis = remember(startDate) { TimeUtils.startOfDay(startDate) }
    val endMillis = remember(endDate) { TimeUtils.startOfDay(endDate.plusDays(1)) - 1 }
    val report =
        remember(records, startMillis, endMillis, profile) {
            ReportBuilder.build(profile, records, startMillis, endMillis)
        }

    fun runExport() {
        if (report.isEmpty) {
            statusIsError = true
            status = "该区间内没有记录，请调整日期后重试"
        } else {
            busy = true
            status = null
            scope.launch {
                val result =
                    withContext(Dispatchers.Default) {
                        runCatching {
                            ReportSaver.save(
                                context,
                                ReportRenderer.render(report, chartMetric),
                                ReportBuilder.fileName(startMillis, endMillis),
                            )
                        }.getOrElse { e ->
                            SaveResult.Failure("生成图片失败：" + (e.message ?: "未知错误"))
                        }
                    }
                busy = false
                when (result) {
                    is SaveResult.Success -> {
                        statusIsError = false
                        savedUri = result.uri
                        status = "已保存到" + result.displayPath
                    }

                    is SaveResult.Failure -> {
                        statusIsError = true
                        status = result.message
                    }
                }
            }
        }
    }

    val csvLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) {
                busy = true
                scope.launch {
                    val ok =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val text = CsvExporter.build(report)
                                val output = context.contentResolver.openOutputStream(uri) ?: error("无法写入所选位置")
                                output.use { stream -> stream.write(text.toByteArray(Charsets.UTF_8)) }
                                report.recordCount
                            }
                        }
                    busy = false
                    val failure = ok.exceptionOrNull()
                    if (failure == null) {
                        statusIsError = false
                        status = "已导出 " + ok.getOrThrow() + " 行明细到 CSV"
                    } else {
                        statusIsError = true
                        status = "CSV 导出失败：" + (failure.message ?: "未知错误")
                    }
                }
            }
        }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                runExport()
            } else {
                statusIsError = true
                status = "没有存储权限，无法保存图片"
            }
        }

    fun startExport() {
        if (Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            runExport()
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.Start,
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
                text = "导出报告",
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
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = "生成一张可分享的报告图片",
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
                    // 320dp + 1.5× 字号下两个日期按钮并排会把「开始 2026-12-07」
                    // 拆成三行、按钮挤成正圆；改为整宽纵向排列，日期保持单行。
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { pickingStart = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("开始 $startDate", maxLines = 1, softWrap = false)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { pickingStart = false },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("结束 $endDate", maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    // 快捷区间按钮同样放不下时整体换行，避免「全部」被挤成竖排两个字。
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        TextButton(
                            onClick = {
                                rangeFollowsToday = false
                                endDate = today
                                startDate = today.minusDays(6)
                            },
                        ) {
                            Text("近 7 天", softWrap = false, maxLines = 1)
                        }
                        TextButton(
                            onClick = {
                                rangeFollowsToday = false
                                endDate = today
                                startDate = today.minusDays(29)
                            },
                        ) {
                            Text("近 30 天", softWrap = false, maxLines = 1)
                        }
                        TextButton(
                            onClick = {
                                val earliest = records.minOfOrNull { it.measuredAt }
                                if (earliest != null) {
                                    rangeFollowsToday = false
                                    startDate = TimeUtils.toLocalDateTime(earliest).toLocalDate()
                                    endDate = today
                                }
                            },
                        ) {
                            Text("全部", softWrap = false, maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text =
                            if (startDate.isAfter(endDate)) {
                                "开始日期不能晚于结束日期"
                            } else {
                                "该区间共 " + report.recordCount + " 条记录，覆盖 " + report.daySpan + " 天"
                            },
                        color =
                            if (startDate.isAfter(endDate)) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            // 窄屏 + 大字号下四个 chip 平铺会把「脉搏」裁掉、「体重」挤出屏幕，改为放不下时整颗换行。
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "趋势图：",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
                for (metric in ReportChart.entries) {
                    FilterChip(
                        selected = chartMetric == metric,
                        onClick = { chartMetric = metric },
                        label = {
                            Text(metric.label, softWrap = false, maxLines = 1)
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { startExport() },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp),
                enabled = !busy && !startDate.isAfter(endDate),
            ) {
                Text(
                    text =
                        if (busy) {
                            "正在生成…"
                        } else {
                            if (report.isEmpty) "该区间无记录" else "生成图片"
                        },
                )
            }
            if (status != null) {
                Spacer(modifier = Modifier.height(12.dp))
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
            if (savedUri != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val uri = savedUri
                        if (uri != null) {
                            val intent = Intent(Intent.ACTION_SEND)
                            intent.type = "image/png"
                            intent.putExtra(Intent.EXTRA_STREAM, uri)
                            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(intent, "分享报告"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("分享这张报告")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    if (report.isEmpty) {
                        statusIsError = true
                        status = "该区间内没有记录"
                    } else {
                        csvLauncher.launch(CsvExporter.fileName(startMillis, endMillis))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && !report.isEmpty,
            ) {
                Text("导出明细为 CSV（Excel 可打开）")
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "图片含指标趋势与逐日明细；未填写的项显示为「—」。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (pickingStart != null) {
        val isPickingStart = pickingStart!!
        val selectedDate = if (isPickingStart) startDate else endDate
        val datePickerState =
            rememberDatePickerState(
                initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
        DatePickerDialog(
            onDismissRequest = { pickingStart = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val date = Instant.ofEpochMilli(selectedMillis).atZone(ZoneOffset.UTC).toLocalDate()
                            rangeFollowsToday = false
                            if (isPickingStart) {
                                startDate = date
                            } else {
                                endDate = date
                            }
                        }
                        pickingStart = null
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = null }) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
