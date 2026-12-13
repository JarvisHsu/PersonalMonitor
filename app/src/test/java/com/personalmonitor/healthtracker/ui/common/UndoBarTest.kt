package com.personalmonitor.healthtracker.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 撤销条：文案展示 + 「撤销」按钮回调。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UndoBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `显示传入的文案`() {
        compose.setContent {
            PersonalMonitorTheme {
                UndoBar(message = "已删除 10:30 的记录", onUndo = {})
            }
        }

        compose.onNodeWithText("已删除 10:30 的记录").assertIsDisplayed()
    }

    @Test
    fun `点撤销会回调`() {
        var undone = 0
        compose.setContent {
            PersonalMonitorTheme {
                UndoBar(message = "已删除", onUndo = { undone++ })
            }
        }

        compose.onNodeWithText("撤销").performClick()

        assertEquals(1, undone)
    }

    @Test
    fun `自定义操作按钮显示并可点击回调`() {
        var acted = 0
        compose.setContent {
            PersonalMonitorTheme {
                UndoBar(
                    message = "已保存 10:30 · 高压 120 · 低压 80",
                    actionLabel = "去趋势页看看 →",
                    onAction = { acted++ },
                )
            }
        }

        compose.onNodeWithText("去趋势页看看 →").assertIsDisplayed().performClick()

        assertEquals(1, acted)
        compose.onNodeWithText("撤销").assertDoesNotExist()
    }

    @Test
    fun `onUndo 为空时只展示文案不显示撤销按钮`() {
        compose.setContent {
            PersonalMonitorTheme {
                UndoBar(message = "已删除")
            }
        }

        compose.onNodeWithText("已删除").assertIsDisplayed()
        compose.onNodeWithText("撤销").assertDoesNotExist()
    }
}
