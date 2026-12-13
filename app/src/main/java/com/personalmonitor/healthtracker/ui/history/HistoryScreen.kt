package com.personalmonitor.healthtracker.ui.history

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.RecordShareText
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.common.EditRecordDialog
import com.personalmonitor.healthtracker.ui.common.RecordDetailDialog
import com.personalmonitor.healthtracker.ui.common.RecordRow
import com.personalmonitor.healthtracker.ui.common.UndoBar
import com.personalmonitor.healthtracker.ui.common.groupDateTitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    repository: HealthRepository,
    profile: ProfileEntity,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val records by remember(repository) { repository.allRecords }.collectAsState(emptyList())

    var detail by remember { mutableStateOf<VitalsRecordEntity?>(null) }
    var editing by remember { mutableStateOf<VitalsRecordEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<VitalsRecordEntity?>(null) }
    var undoRecord by remember { mutableStateOf<VitalsRecordEntity?>(null) }

    LaunchedEffect(undoRecord) {
        if (undoRecord != null) {
            delay(8000)
            undoRecord = null
        }
    }

    val dayGroups =
        remember(records) {
            records
                .groupBy { TimeUtils.formatDate(it.measuredAt) }
                .toList()
                .sortedByDescending { it.first }
        }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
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
                    "全部记录",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    records.size.toString() + " 条",
                    modifier = Modifier.padding(end = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (records.isEmpty()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "还没有任何记录。回到「记录」页填写一条即可。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    dayGroups.forEach { (date, dayRecords) ->
                        item(key = "header-$date") {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    groupDateTitle(dayRecords.first().measuredAt),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    dayRecords.size.toString() + " 次",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                val clipboardManager = LocalClipboardManager.current
                                val copyDay =
                                    remember(clipboardManager, dayRecords) {
                                        {
                                            clipboardManager.setText(
                                                AnnotatedString(
                                                    RecordShareText.day(
                                                        dayRecords,
                                                        groupDateTitle(dayRecords.first().measuredAt),
                                                    ),
                                                ),
                                            )
                                        }
                                    }
                                TextButton(
                                    onClick = copyDay,
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                ) {
                                    Text(
                                        "复制",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        items(dayRecords, key = { it.id }) { record ->
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { detail = record }
                                        .padding(horizontal = 16.dp),
                            ) {
                                RecordRow(
                                    record = record,
                                    showDate = false,
                                    onEdit = { editing = record },
                                    onDelete = { pendingDelete = record },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }

        undoRecord?.let { target ->
            UndoBar(
                message = "已删除 " + TimeUtils.formatTime(target.measuredAt) + " 的记录",
                onUndo = {
                    undoRecord = null
                    scope.launch {
                        runCatching { repository.addRecord(target.copy(id = 0L)) }
                            .onSuccess {
                                Log.d("UndoRestore", "恢复成功 newId=" + it + " old=" + target.id)
                            }.onFailure {
                                Log.e("UndoRestore", "恢复失败", it)
                            }
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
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
