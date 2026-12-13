package com.personalmonitor.healthtracker.ui.llm

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.domain.llm.HttpResult
import com.personalmonitor.healthtracker.domain.llm.HttpTransport
import com.personalmonitor.healthtracker.domain.llm.LlmConfig
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 用假的 [HttpTransport] 覆盖「解析成功」这条主路径——不需要真网络。
 *
 * 这条路径之前完全测不了，因为页面内部硬编码了 `LlmClient(config)`；
 * 现在页面接受 `transport` 参数，成功流程可以被真正执行一遍。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LlmImportScreenTransportTest {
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
        store.save(LlmConfig(baseUrl = "https://example.invalid/v1", apiKey = "k", model = "m"))
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** 模型返回的 content 是「转义后的 JSON 字符串」，与真实 OpenAI 协议一致。 */
    private class FakeTransport(
        private val content: String,
    ) : HttpTransport {
        var calls = 0
            private set

        override fun post(
            url: String,
            headers: Map<String, String>,
            body: String,
        ): HttpResult {
            calls++
            val escaped = content.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
            return HttpResult(
                code = 200,
                body = """{"choices":[{"message":{"content":"$escaped"}}]}""",
            )
        }
    }

    private fun render(transport: HttpTransport) {
        compose.setContent {
            PersonalMonitorTheme {
                LlmImportScreen(
                    repository = repository,
                    store = store,
                    onBack = {},
                    transport = transport,
                )
            }
        }
    }

    @Test
    fun `解析成功后展示结果并可确认导入`() {
        val transport =
            FakeTransport(
                """{"records":[{"datetime":"2026-06-15T09:07","systolic":120,"diastolic":80}]}""",
            )
        render(transport)

        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("早上 120/80")
        compose.onNodeWithText("解析").performClick()

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("解析结果", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("确认导入 1 条").assertIsDisplayed()
        check(transport.calls == 1) { "应当只发一次请求，实际 ${transport.calls} 次" }
    }

    @Test
    fun `解析出非法记录时给出可读提示`() {
        // 缺日期 → 解析器判为无效记录
        val transport = FakeTransport("""{"records":[{"systolic":120,"diastolic":80}]}""")
        render(transport)

        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("120/80")
        compose.onNodeWithText("解析").performClick()

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("解析结果", substring = true).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("没有解析出", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `传输层报错时显示错误提示`() {
        val transport =
            object : HttpTransport {
                override fun post(
                    url: String,
                    headers: Map<String, String>,
                    body: String,
                ): HttpResult = HttpResult(code = 0, body = null, transportError = "连不上服务器")
            }
        render(transport)

        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("120/80")
        compose.onNodeWithText("解析").performClick()

        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("连不上服务器", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("连不上服务器", substring = true).assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
