package com.personalmonitor.healthtracker.ui.llm

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.domain.llm.LlmConfig
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 大模型配置页：字段标签、空值校验、保存/清除对 SharedPreferences 的写入、密钥显隐。
 *
 * 三个输入框没有 testTag，用 `hasSetTextAction` 按页面顺序取第 1/2/3 个输入框，
 * 避免依赖占位文案或密码框的变换后文本。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LlmSettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var store: LlmConfigStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        store = LlmConfigStore(context)
        store.clear()
    }

    @Test
    fun `三个输入框标签可见`() {
        render()

        compose.onNodeWithText("接口地址").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("API Key").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("模型名称").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `空配置保存提示请填写接口地址`() {
        render()

        compose.onNodeWithText("保存配置").performScrollTo().performClick()

        waitForText("请填写接口地址")
        compose.onNodeWithText("请填写接口地址").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `填好三项保存后写入配置并提示已保存`() {
        render()

        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement(BASE_URL)
        compose.onAllNodes(hasSetTextAction())[1].performTextReplacement(API_KEY)
        compose.onAllNodes(hasSetTextAction())[2].performTextReplacement(MODEL)
        compose.onNodeWithText("保存配置").performScrollTo().performClick()

        waitForText("已保存")

        val saved = store.load()
        assertTrue(saved.isComplete)
        assertEquals(BASE_URL, saved.baseUrl)
        assertEquals(API_KEY, saved.apiKey)
        assertEquals(MODEL, saved.model)
        compose.onNodeWithText("已保存").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `清除会清空配置并提示已清除`() {
        store.save(LlmConfig(baseUrl = BASE_URL, apiKey = API_KEY, model = MODEL))
        render()

        compose.onNodeWithText(BASE_URL).assertIsDisplayed()
        compose.onNodeWithText("清除").performScrollTo().performClick()

        waitForText("已清除配置")

        assertFalse(store.load().isComplete)
        assertEquals(LlmConfig(), store.load())
        compose.onNodeWithText("已清除配置").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `API Key 的显示与隐藏可以切换`() {
        render()

        compose.onNodeWithText("显示").performScrollTo().performClick()
        compose.onNodeWithText("隐藏").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("隐藏").performScrollTo().performClick()
        compose.onNodeWithText("显示").performScrollTo().assertIsDisplayed()
    }

    private fun render() {
        compose.setContent {
            PersonalMonitorTheme {
                LlmSettingsScreen(
                    store = store,
                    onBack = {},
                    onSaved = {},
                )
            }
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val BASE_URL = "https://llm.example.com/v1"
        const val API_KEY = "sk-test-1234567890"
        const val MODEL = "test-model"
    }
}
