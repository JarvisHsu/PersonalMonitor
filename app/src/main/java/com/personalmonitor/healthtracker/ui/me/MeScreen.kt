package com.personalmonitor.healthtracker.ui.me

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.BuildConfig
import com.personalmonitor.healthtracker.data.BackupStampStore
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.update.UpdatePrefs
import com.personalmonitor.healthtracker.data.update.UpgradeAlert
import com.personalmonitor.healthtracker.domain.HealthRules
import kotlinx.coroutines.launch

@Composable
fun MeScreen(
    repository: HealthRepository,
    profile: ProfileEntity,
    llmConfigured: Boolean,
    onOpenExport: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenLlmSettings: () -> Unit,
    onOpenFeedback: () -> Unit = {},
    currentVersionName: String = BuildConfig.VERSION_NAME,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    availableVersionName: String? = null,
    upgradeAlert: UpgradeAlert? = null,
    onOpenUpdate: () -> Unit = {},
    updateRefreshKey: Int = 0,
    modifier: Modifier = Modifier,
    now: () -> Long = System::currentTimeMillis,
) {
    val scope = rememberCoroutineScope()
    val records by remember(repository) { repository.allRecords }.collectAsState(emptyList())
    val context = LocalContext.current
    // 从备份页返回时本页会重新进入组合，这里重新读时间戳，提醒随之消失
    val lastBackupAt = remember(context) { BackupStampStore(context).load() }
    val backupReminder = backupReminderText(records.size, lastBackupAt, now())
    // 手动检查更新后返回本页：updateRefreshKey 变化会重新读一次已发现的版本
    val storedAvailableVersion =
        remember(context, updateRefreshKey) { UpdatePrefs(context).availableRelease()?.versionName }
    val updateAvailableVersion = availableVersionName ?: storedAvailableVersion
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var height by remember(profile.heightCm) {
        mutableStateOf(HealthRules.formatOneDecimal(profile.heightCm))
    }
    var message by remember { mutableStateOf<String?>(null) }
    // 免责声明默认收起；rememberSaveable 保证旋转/重组后折叠状态不丢。
    var disclaimerExpanded by rememberSaveable { mutableStateOf(false) }
    val weight = records.firstOrNull { it.weightKg != null }?.weightKg
    val bmi = weight?.let { HealthRules.bmi(it, profile.heightCm) }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "我的",
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(14.dp))
        if (upgradeAlert != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = upgradeAlert.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (upgradeAlert.detail.isNotBlank()) {
                        Text(
                            text = upgradeAlert.detail,
                            modifier = Modifier.padding(top = 6.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        text = "升级前备份：" + (upgradeAlert.backupPath ?: "未记录路径"),
                        modifier = Modifier.padding(top = 6.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        text = "去数据备份与恢复",
                        modifier =
                            Modifier
                                .clickable(onClick = onOpenBackup)
                                .padding(top = 8.dp, bottom = 4.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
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
                    text = "个人档案",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("名字") },
                    singleLine = true,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = height,
                    onValueChange = { input ->
                        height = input.filter { it.isDigit() || it == '.' }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("身高") },
                    suffix = { Text("cm") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                if (message != null) {
                    Text(
                        text = message!!,
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(12.dp))
                val saveAction: () -> Unit = {
                    val heightValue = height.toDoubleOrNull()
                    if (name.isBlank()) {
                        message = "名字不能为空"
                    } else if (heightValue == null) {
                        message = "请填写身高"
                    } else if (heightValue >= 50.0 && heightValue <= 250.0) {
                        scope.launch {
                            repository.saveProfile(name.trim(), heightValue)
                            message = "已保存，BMI 将按新身高重新计算"
                        }
                    } else {
                        message = "身高需在 50~250 cm 之间"
                    }
                }
                Button(
                    onClick = saveAction,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("保存档案")
                }
            }
        }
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
                Text(
                    text = "数据概览",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(10.dp))
                InfoLine("累计记录", "${records.size} 条")
                HorizontalDivider(
                    Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                InfoLine(
                    "最近一次体重",
                    if (weight != null) {
                        HealthRules.formatOneDecimal(weight) + " kg"
                    } else {
                        "暂无"
                    },
                )
                HorizontalDivider(
                    Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                InfoLine(
                    "按身高 " + HealthRules.formatOneDecimal(profile.heightCm) + " cm 计算",
                    if (bmi != null) {
                        "BMI " + HealthRules.formatOneDecimal(bmi) + " · " +
                            HealthRules.gradeBmi(bmi).label
                    } else {
                        "暂无体重数据"
                    },
                )
                if (backupReminder != null) {
                    HorizontalDivider(
                        Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = backupReminder,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "去备份",
                            modifier =
                                Modifier
                                    .clickable(onClick = onOpenBackup)
                                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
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
                Text(
                    text = "更多功能",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(4.dp))
                EntryRow(
                    "导出报告",
                    "选一段日期，生成含趋势图与明细的图片存进相册",
                    onOpenExport,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                EntryRow(
                    "数据备份与恢复",
                    "换手机、误删时用它恢复",
                    onOpenBackup,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                EntryRow(
                    "大模型辅助",
                    if (llmConfigured) {
                        "已配置 · 支持一句话填写与历史数据导入"
                    } else {
                        "未配置 · 配置后可快速导入历史数据"
                    },
                    onOpenLlmSettings,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                EntryRow("反馈与建议", "报告问题或提建议", onOpenFeedback)
            }
        }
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
                Text(
                    text = "应用更新",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(4.dp))
                EntryRow(
                    "检查更新",
                    buildString {
                        append("当前版本 v").append(currentVersionName)
                        append("（").append(currentVersionCode).append("）")
                        if (!updateAvailableVersion.isNullOrBlank()) {
                            append(" · 可更新到 v").append(updateAvailableVersion)
                        }
                    },
                    onOpenUpdate,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { disclaimerExpanded = !disclaimerExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "关于数据",
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Icon(
                        imageVector =
                            if (disclaimerExpanded) {
                                Icons.Filled.KeyboardArrowUp
                            } else {
                                Icons.Filled.KeyboardArrowDown
                            },
                        contentDescription = if (disclaimerExpanded) "收起免责声明" else "展开免责声明",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (disclaimerExpanded) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = HealthRules.DISCLAIMER,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text =
                        "所有记录仅保存在本机。只有大模型录入与检查更新会联网：前者只发送你粘贴的文字，" +
                            "后者只请求 GitHub 的公开版本信息、请求只带 User-Agent；记录不会上传到任何服务器。" +
                            "卸载应用会同时清除全部数据。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun EntryRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "›",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = subtitle,
            modifier = Modifier.padding(top = 2.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
) {
    Column {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/**
 * 备份提醒文案；条件不满足时返回 null，页面上不占位、不留空卡片。
 *
 * 记录满 [MIN_RECORDS_FOR_BACKUP_REMINDER] 条才提醒：数据太少时备份成本大于丢数据风险。
 */
private fun backupReminderText(
    recordCount: Int,
    lastBackupAt: Long,
    now: Long,
): String? =
    when {
        recordCount < MIN_RECORDS_FOR_BACKUP_REMINDER -> null
        lastBackupAt == 0L -> "已有 $recordCount 条记录，尚未备份过"
        now - lastBackupAt > BACKUP_REMINDER_INTERVAL_MILLIS -> "距上次备份已超过 30 天"
        else -> null
    }

private const val MIN_RECORDS_FOR_BACKUP_REMINDER = 10
private const val BACKUP_REMINDER_INTERVAL_MILLIS = 30L * 24 * 60 * 60 * 1000
