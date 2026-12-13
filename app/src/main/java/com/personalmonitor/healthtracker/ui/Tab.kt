package com.personalmonitor.healthtracker.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector

internal enum class Tab(
    val label: String,
    val icon: ImageVector,
) {
    RECORD("记录", Icons.Filled.Edit),
    TREND("趋势", Icons.Filled.List),
    ME("我的", Icons.Filled.Person),
}
