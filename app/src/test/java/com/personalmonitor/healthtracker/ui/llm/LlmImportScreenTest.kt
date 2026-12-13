package com.personalmonitor.healthtracker.ui.llm

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「导入历史数据」页：初始渲染、空文本校验、未配置模型时的引导文案与返回回调。
 *
 * 页面内部直接 `LlmClient(config)`，没有注入 transport 的入口，所以只在
 * [LlmConfigStore] 为空的分支上点「解析」：`LlmClient.extract` 在 `isComplete == false`
 * 时会先返回错误、根本走不到 `HttpTransport`，因此这里不会产生任何网络请求。
 * 「已配置后解析成功」「取消」（只在 loading 时渲染）都需要真实 HTTP 或可控的慢请求，跳过。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LlmImportScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository
    private lateinit var store: LlmConfigStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, HealthDatabase::class.java)
                .setQueryExecutor { it.run() }
                .setTransactionExecutor { it.run() }
                .allowMainThreadQueries()
                .build()
        repository = HealthRepository(database.profileDao(), database.vitalsRecordDao())
        store = LlmConfigStore(context)
        store.clear()
    }

    @After
    fun tearDown() {
        database.close()
        store.clear()
    }

    private fun render(onBack: () -> Unit = {}) {
        compose.setContent {
            PersonalMonitorTheme {
                LlmImportScreen(
                    repository = repository,
                    store = store,
                    onBack = onBack,
                )
            }
        }
    }

    @Test
    fun `初始渲染显示标题输入框与解析按钮`() {
        render()

        compose.onNodeWithContentDescription("返回").assertIsDisplayed()
        compose.onNodeWithText("导入历史数据").assertIsDisplayed()
        compose.onNodeWithText("原始文本").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0/3000").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("解析").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `空文本点解析提示先粘贴文本`() {
        render()

        compose.onNodeWithText("解析").performScrollTo().performClick()

        compose.onNodeWithText("请先粘贴要解析的文本").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `未配置模型时解析提示先完成配置`() {
        render()
        // 前置条件：SharedPreferences 里没有完整配置，LlmClient 会短路，不会发请求。
        assertFalse(store.load().isComplete)

        compose.onNodeWithText("原始文本").performScrollTo().performTextInput(SAMPLE_TEXT)
        compose.onNodeWithText("解析").performScrollTo().performClick()

        waitForText("请先在设置中完成大模型配置")
        compose
            .onNodeWithText("请先在设置中完成大模型配置")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `粘贴文本后解析按钮仍然可用`() {
        render()

        // 实现里按钮只受 loading 控制，未粘贴文本时就是可用的；这里锁住粘贴后依旧可用。
        compose.onNodeWithText("解析").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("原始文本").performScrollTo().performTextInput(SAMPLE_TEXT)

        compose.onNodeWithText("解析").performScrollTo().assertIsEnabled()
        compose.onNodeWithText(SAMPLE_TEXT).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `点返回箭头回调 onBack`() {
        var backCount = 0
        render(onBack = { backCount += 1 })

        compose.onNodeWithContentDescription("返回").performClick()

        assertEquals(1, backCount)
    }

    private fun waitForText(text: String) {
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val SAMPLE_TEXT = "10月1日 138/88 脉搏72 体重70.5"
    }
}
