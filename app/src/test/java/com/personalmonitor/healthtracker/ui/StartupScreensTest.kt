package com.personalmonitor.healthtracker.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.personalmonitor.healthtracker.data.SnapshotFailedException
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 快照失败时用户看到的必须是「存储空间不足…」，而不是崩溃或直接进应用。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartupScreensTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `快照失败提示存储不足且不进入应用`() {
        compose.setContent {
            PersonalMonitorTheme {
                DatabaseBlockedScreen(SnapshotFailedException.COPY_FAILED_MESSAGE)
            }
        }

        compose.onNodeWithText("暂时无法进入应用").assertIsDisplayed()
        compose.onNodeWithText("存储空间不足，暂无法升级，请清理后重试").assertIsDisplayed()
        compose.onNodeWithText("你的原有数据仍保存在本机，请勿卸载应用。").assertIsDisplayed()
    }
}
