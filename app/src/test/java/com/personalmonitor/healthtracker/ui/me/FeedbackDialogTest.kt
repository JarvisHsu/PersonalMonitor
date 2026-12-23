package com.personalmonitor.healthtracker.ui.me

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.util.Locale

/**
 * 「反馈与建议」弹窗：空描述禁用、复制 / 发送两条免登录出口、关闭清空。
 *
 * 剪贴板用 Robolectric 的 ShadowClipboardManager 读回，分享意图从
 * `createChooser` 里解出 ACTION_SEND 再按字段断言——这样测的是真实副作用，
 * 不只是「回调被调用」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedbackDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val env =
        FeedbackEnv.build(
            versionName = "1.8.2-debug",
            versionCode = 18,
            apiLevel = 34,
            model = "Pixel 7",
            locale = Locale.SIMPLIFIED_CHINESE,
        )

    @Test
    fun `弹窗标题占位语与环境信息`() {
        render()

        compose.onNodeWithText("反馈与建议").assertIsDisplayed()
        compose.onNodeWithText("请描述你遇到的问题或想要的功能").assertIsDisplayed()
        compose.onNodeWithText(env).assertIsDisplayed()
    }

    @Test
    fun `描述为空时复制与发送禁用`() {
        render()

        compose.onNodeWithText("复制").assertIsNotEnabled()
        compose.onNodeWithText("发送到其他应用").assertIsNotEnabled()
    }

    @Test
    fun `输入描述后复制与发送可用`() {
        render()

        compose.onNodeWithTag(DESCRIPTION_TAG).performTextInput("保存后趋势页没有新点")

        compose.onNodeWithText("复制").assertIsEnabled()
        compose.onNodeWithText("发送到其他应用").assertIsEnabled()
    }

    @Test
    fun `点复制把描述与环境信息写入剪贴板并提示已复制`() {
        render()
        compose.onNodeWithTag(DESCRIPTION_TAG).performTextInput("保存后趋势页没有新点")

        compose.onNodeWithText("复制").performClick()

        val clipboard =
            ApplicationProvider
                .getApplicationContext<Context>()
                .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            "保存后趋势页没有新点\n\n$env",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
        assertEquals("已复制", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `点发送产生 text plain 的 ACTION_SEND 意图`() {
        render()
        compose.onNodeWithTag(DESCRIPTION_TAG).performTextInput("希望支持导出 CSV")

        compose.onNodeWithText("发送到其他应用").performClick()

        val chooser =
            shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
                ?: error("应启动系统分享选择器")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val sendIntent: Intent =
            chooser.getParcelableExtra(Intent.EXTRA_INTENT)
                ?: error("分享选择器缺少 ACTION_SEND 意图")
        assertEquals(Intent.ACTION_SEND, sendIntent.action)
        assertEquals("text/plain", sendIntent.type)
        assertEquals("希望支持导出 CSV\n\n$env", sendIntent.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun `默认附带诊断日志且复制内容包含日志`() {
        val logs =
            "2026-12-23 08:35:00 APP_START version=1.9.0\n" +
                "2026-12-23 08:36:00 RECORD_SAVE daysAgo=0"
        render(diagnosticsText = logs)
        compose.onNodeWithTag(DESCRIPTION_TAG).performTextInput("保存后日期不对")

        compose.onNodeWithText("附带诊断日志", substring = true).assertIsDisplayed()
        compose.onNodeWithText("RECORD_SAVE", substring = true).assertExists()
        compose.onNodeWithText("复制").performScrollTo().performClick()

        val clipboard =
            ApplicationProvider
                .getApplicationContext<Context>()
                .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            "保存后日期不对\n\n$env\n\n诊断日志：\n$logs",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
    }

    @Test
    fun `取消勾选附带诊断日志后复制不含日志`() {
        render(diagnosticsText = "2026-12-23 08:35:00 APP_START version=1.9.0")
        compose.onNodeWithTag(DESCRIPTION_TAG).performTextInput("希望支持导出 CSV")

        compose.onNodeWithTag(LOGS_TOGGLE_TAG).performScrollTo().performClick()
        compose.onNodeWithText("复制").performScrollTo().performClick()

        val clipboard =
            ApplicationProvider
                .getApplicationContext<Context>()
                .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            "希望支持导出 CSV\n\n$env",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
    }

    @Test
    fun `取消关闭后再打开输入已清空`() {
        compose.setContent {
            PersonalMonitorTheme {
                var open by remember { mutableStateOf(true) }
                if (open) {
                    FeedbackDialog(
                        onDismiss = { open = false },
                        onOpenGitHub = {},
                        envText = env,
                        diagnosticsText = "",
                    )
                } else {
                    TextButton(onClick = { open = true }) { Text("重新打开") }
                }
            }
        }
        compose.onNodeWithTag(DESCRIPTION_TAG).performTextInput("临时内容")
        compose.onNodeWithText("复制").assertIsEnabled()

        compose.onNodeWithText("取消").performClick()

        compose.onNodeWithText("重新打开").performClick()
        compose.onNodeWithText("复制").assertIsNotEnabled()
        compose.onNodeWithText("发送到其他应用").assertIsNotEnabled()
    }

    @Test
    fun `点在 GitHub 上提触发回调`() {
        var opened = false
        render(onOpenGitHub = { opened = true })

        compose.onNodeWithText("在 GitHub 上提").performClick()

        assertTrue("点击「在 GitHub 上提」应触发 onOpenGitHub", opened)
    }

    @Test
    fun `默认环境信息包含版本与机型`() {
        compose.setContent {
            PersonalMonitorTheme {
                FeedbackDialog(onDismiss = {}, onOpenGitHub = {}, diagnosticsText = "")
            }
        }

        compose.onNodeWithText("App: ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Android: API ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("机型: ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("语言: ", substring = true).assertIsDisplayed()
    }

    private fun render(
        onDismiss: () -> Unit = {},
        onOpenGitHub: () -> Unit = {},
        diagnosticsText: String = "",
    ) {
        compose.setContent {
            PersonalMonitorTheme {
                FeedbackDialog(
                    onDismiss = onDismiss,
                    onOpenGitHub = onOpenGitHub,
                    envText = env,
                    diagnosticsText = diagnosticsText,
                )
            }
        }
    }
}
