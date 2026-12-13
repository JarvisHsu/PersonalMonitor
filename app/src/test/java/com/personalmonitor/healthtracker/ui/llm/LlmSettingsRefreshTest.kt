package com.personalmonitor.healthtracker.ui.llm

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.domain.llm.LlmConfig
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 保存 / 清除之后，「当前生效配置」区块要跟着变。
 *
 * 回归点：`llmConfig` 曾经是 `remember { store.load() }` 的一次性快照，
 * 保存成功提示「已保存」，但下面的生效配置仍是旧值（甚至整个区块不出现）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LlmSettingsRefreshTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var store: LlmConfigStore

    @Before
    fun setUp() {
        store = LlmConfigStore(ApplicationProvider.getApplicationContext<Context>())
        store.clear()
    }

    private fun render() {
        compose.setContent {
            PersonalMonitorTheme {
                LlmSettingsScreen(store = store, onBack = {}, onSaved = {})
            }
        }
    }

    @Test
    fun `未配置时显示空态生效配置`() {
        render()

        compose.onNodeWithText("当前生效配置：", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("未填写", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `保存完整配置后空态提示消失且配置已落盘`() {
        render()

        compose.onNodeWithText("接口地址", substring = true).performTextReplacement("https://example.invalid/v1")
        compose.onNodeWithText("API Key", substring = true).performTextReplacement("sk-test")
        compose.onNodeWithText("模型名称", substring = true).performTextReplacement("test-model")
        compose.onNodeWithText("保存配置").performClick()

        compose.onNodeWithText("已保存").assertIsDisplayed()
        val saved = store.load()
        assertEquals("https://example.invalid/v1", saved.baseUrl)
        assertEquals("sk-test", saved.apiKey)
        assertEquals("test-model", saved.model)
        // 刷新后 isComplete = true，空态区块不再渲染
        compose.onNodeWithText("当前生效配置：", substring = true).assertDoesNotExist()
    }

    @Test
    fun `清除后重新出现空态生效配置`() {
        store.save(LlmConfig(baseUrl = "https://example.invalid/v1", apiKey = "k", model = "m"))
        render()

        compose.onNodeWithText("清除").performClick()

        compose.onNodeWithText("已清除配置").assertIsDisplayed()
        assertEquals("", store.load().baseUrl)
        compose.onNodeWithText("当前生效配置：", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("未填写", substring = true).performScrollTo().assertIsDisplayed()
    }
}
