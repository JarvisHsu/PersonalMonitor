package com.personalmonitor.healthtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.ui.AppRoot
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme

class MainActivity : ComponentActivity() {
    private val repository: HealthRepository by lazy {
        val database = HealthDatabase.get(applicationContext)
        HealthRepository(database.profileDao(), database.vitalsRecordDao())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PersonalMonitorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppRoot(repository)
                }
            }
        }
    }
}
