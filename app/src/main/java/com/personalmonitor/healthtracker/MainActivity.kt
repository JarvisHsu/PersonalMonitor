package com.personalmonitor.healthtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.personalmonitor.healthtracker.data.DatabaseStartup
import com.personalmonitor.healthtracker.data.DatabaseStartupResult
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.diagnostics.Diagnostics
import com.personalmonitor.healthtracker.data.update.UpdateAutoCheck
import com.personalmonitor.healthtracker.data.update.UpgradeAlert
import com.personalmonitor.healthtracker.data.update.UpgradeBaselineGuard
import com.personalmonitor.healthtracker.ui.AppRoot
import com.personalmonitor.healthtracker.ui.DatabaseBlockedScreen
import com.personalmonitor.healthtracker.ui.StartupLoadingScreen
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var startupState: StartupState by mutableStateOf(StartupState.Loading)
    private var upgradeAlert: UpgradeAlert? by mutableStateOf(null)
    private var autoAvailableVersion: String? by mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Diagnostics.init(applicationContext)
        setContent {
            PersonalMonitorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when (val state = startupState) {
                        StartupState.Loading -> StartupLoadingScreen()
                        is StartupState.Blocked -> DatabaseBlockedScreen(state.message)
                        is StartupState.Ready ->
                            AppRoot(
                                repository = state.repository,
                                upgradeAlert = upgradeAlert,
                                autoAvailableVersion = autoAvailableVersion,
                            )
                    }
                }
            }
        }
        lifecycleScope.launch {
            when (val result = DatabaseStartup.open(applicationContext)) {
                is DatabaseStartupResult.Ready -> {
                    val repository =
                        HealthRepository(
                            result.database.profileDao(),
                            result.database.vitalsRecordDao(),
                        )
                    // 新版本首次启动：先比对升级前基线，异常时在「我的」页顶部横幅提示
                    upgradeAlert =
                        UpgradeBaselineGuard.verifyAfterStartup(
                            applicationContext,
                            repository,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE,
                        )
                    startupState = StartupState.Ready(repository)
                    // 启动时每天最多检查一次；失败静默，不打扰用户
                    autoAvailableVersion =
                        UpdateAutoCheck.run(
                            applicationContext,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE,
                        )
                }
                is DatabaseStartupResult.Blocked -> startupState = StartupState.Blocked(result.message)
            }
        }
    }

    private sealed interface StartupState {
        data object Loading : StartupState

        data class Ready(
            val repository: HealthRepository,
        ) : StartupState

        data class Blocked(
            val message: String,
        ) : StartupState
    }
}
