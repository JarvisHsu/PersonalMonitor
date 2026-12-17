package com.personalmonitor.healthtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.personalmonitor.healthtracker.domain.TimeUtils
import java.time.LocalDate

/**
 * 当前本地日期：初始化时按 [clock] 取一次，之后每次页面回到前台（ON_RESUME）重算。
 *
 * 解决「应用一直停在前台跨过 0 点」的场景：切回/返回页面后，「今天」「近 7 天」等
 * 依赖当前日期的范围立即按新日期刷新。测试里传入可调 clock 即可模拟跨天。
 */
@Composable
fun rememberToday(clock: () -> Long = { System.currentTimeMillis() }): LocalDate {
    fun current(): LocalDate = TimeUtils.toLocalDateTime(clock()).toLocalDate()

    var today by remember { mutableStateOf(current()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    today = current()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    return today
}
