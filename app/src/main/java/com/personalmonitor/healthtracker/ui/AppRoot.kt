package com.personalmonitor.healthtracker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.BuildConfig
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.update.UpgradeAlert
import com.personalmonitor.healthtracker.ui.backup.BackupScreen
import com.personalmonitor.healthtracker.ui.export.ExportScreen
import com.personalmonitor.healthtracker.ui.history.HistoryScreen
import com.personalmonitor.healthtracker.ui.llm.LlmImportScreen
import com.personalmonitor.healthtracker.ui.llm.LlmSettingsScreen
import com.personalmonitor.healthtracker.ui.me.FeedbackDialog
import com.personalmonitor.healthtracker.ui.me.IssueKind
import com.personalmonitor.healthtracker.ui.me.IssueLinks
import com.personalmonitor.healthtracker.ui.me.MeScreen
import com.personalmonitor.healthtracker.ui.record.RecordScreen
import com.personalmonitor.healthtracker.ui.setup.SetupScreen
import com.personalmonitor.healthtracker.ui.trend.TrendScreen
import com.personalmonitor.healthtracker.ui.update.UpdateScreen
import kotlinx.coroutines.launch

@Composable
fun AppRoot(
    repository: HealthRepository,
    upgradeAlert: UpgradeAlert? = null,
    autoAvailableVersion: String? = null,
) {
    val scope = rememberCoroutineScope()

    val profileState by produceState<ProfileState>(ProfileState.Loading, repository) {
        repository.profile.collect { profile ->
            value = if (profile == null) ProfileState.Absent else ProfileState.Present(profile)
        }
    }

    when (val state = profileState) {
        ProfileState.Loading ->
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "加载中…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

        ProfileState.Absent ->
            SetupScreen(
                onSave = { name, heightCm ->
                    scope.launch { repository.saveProfile(name, heightCm) }
                },
            )

        is ProfileState.Present -> MainTabs(repository, state.entity, upgradeAlert, autoAvailableVersion)
    }
}

@Composable
private fun MainTabs(
    repository: HealthRepository,
    profile: ProfileEntity,
    upgradeAlert: UpgradeAlert?,
    autoAvailableVersion: String?,
) {
    val context = LocalContext.current
    val llmConfigStore = remember { LlmConfigStore(context) }

    var tab by remember { mutableStateOf(Tab.RECORD) }
    var subPage by remember { mutableStateOf(SubPage.NONE) }
    var llmConfigured by remember { mutableStateOf(llmConfigStore.load().isComplete) }
    var feedbackOpen by remember { mutableStateOf(false) }
    // 从检查更新页返回时 +1，让「我的」页重新读一次已发现的版本
    var updateRefreshKey by remember { mutableStateOf(0) }

    BackHandler(enabled = subPage != SubPage.NONE) { subPage = SubPage.NONE }

    when (subPage) {
        SubPage.HISTORY ->
            HistoryScreen(
                repository,
                profile,
                onBack = { subPage = SubPage.NONE },
            )

        SubPage.EXPORT ->
            ExportScreen(
                repository,
                profile,
                onBack = { subPage = SubPage.NONE },
            )

        SubPage.BACKUP ->
            BackupScreen(
                repository,
                profile,
                onBack = { subPage = SubPage.NONE },
            )

        SubPage.LLM_SETTINGS ->
            LlmSettingsScreen(
                llmConfigStore,
                onBack = { subPage = SubPage.NONE },
                onSaved = { llmConfigured = llmConfigStore.load().isComplete },
            )

        SubPage.LLM_IMPORT ->
            LlmImportScreen(
                repository,
                llmConfigStore,
                onBack = { subPage = SubPage.NONE },
            )

        SubPage.UPDATE ->
            UpdateScreen(
                repository = repository,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                onBack = {
                    updateRefreshKey += 1
                    subPage = SubPage.NONE
                },
            )

        SubPage.NONE ->
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        Tab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = { tab = item },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontSize = with(LocalDensity.current) { 11.dp.toSp() },
                                        softWrap = false,
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize()) {
                    when (tab) {
                        Tab.RECORD ->
                            RecordScreen(
                                repository,
                                profile,
                                llmConfigStore,
                                llmConfigured,
                                onOpenHistory = { subPage = SubPage.HISTORY },
                                onOpenImport = { subPage = SubPage.LLM_IMPORT },
                                onOpenLlmSettings = { subPage = SubPage.LLM_SETTINGS },
                                onOpenTrend = { tab = Tab.TREND },
                                modifier = Modifier.padding(padding),
                            )

                        Tab.TREND ->
                            TrendScreen(
                                repository,
                                modifier = Modifier.padding(padding),
                            )

                        Tab.ME ->
                            MeScreen(
                                repository,
                                profile,
                                llmConfigured,
                                onOpenExport = { subPage = SubPage.EXPORT },
                                onOpenBackup = { subPage = SubPage.BACKUP },
                                onOpenLlmSettings = { subPage = SubPage.LLM_SETTINGS },
                                onOpenFeedback = { feedbackOpen = true },
                                currentVersionName = BuildConfig.VERSION_NAME,
                                currentVersionCode = BuildConfig.VERSION_CODE,
                                availableVersionName = autoAvailableVersion,
                                upgradeAlert = upgradeAlert,
                                onOpenUpdate = { subPage = SubPage.UPDATE },
                                updateRefreshKey = updateRefreshKey,
                                modifier = Modifier.padding(padding),
                            )
                    }
                }
            }
    }

    if (feedbackOpen) {
        FeedbackDialog(
            onDismiss = { feedbackOpen = false },
            onOpenGitHub = { openIssue(context, IssueKind.BUG) },
        )
    }
}

/** 打开系统浏览器到 GitHub Issue 新建页；Composable 只持有回调，方便测试。 */
private fun openIssue(
    context: Context,
    kind: IssueKind,
) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(IssueLinks.newIssueUrl(kind))))
}
