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
import com.personalmonitor.healthtracker.ui.AppRoot
import com.personalmonitor.healthtracker.ui.DatabaseBlockedScreen
import com.personalmonitor.healthtracker.ui.StartupLoadingScreen
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var startupState: StartupState by mutableStateOf(StartupState.Loading)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PersonalMonitorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when (val state = startupState) {
                        StartupState.Loading -> StartupLoadingScreen()
                        is StartupState.Blocked -> DatabaseBlockedScreen(state.message)
                        is StartupState.Ready -> AppRoot(state.repository)
                    }
                }
            }
        }
        lifecycleScope.launch {
            startupState =
                when (val result = DatabaseStartup.open(applicationContext)) {
                    is DatabaseStartupResult.Ready ->
                        StartupState.Ready(
                            HealthRepository(
                                result.database.profileDao(),
                                result.database.vitalsRecordDao(),
                            ),
                        )

                    is DatabaseStartupResult.Blocked -> StartupState.Blocked(result.message)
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
