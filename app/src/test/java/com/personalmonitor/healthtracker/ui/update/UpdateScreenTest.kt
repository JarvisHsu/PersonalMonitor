package com.personalmonitor.healthtracker.ui.update

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.update.UpdateChecker
import com.personalmonitor.healthtracker.data.update.UpdateHttpResponse
import com.personalmonitor.healthtracker.data.update.UpdateHttpTransport
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 检查更新页的降级路径：网络不可达只显示「暂时无法检查更新」，不抛异常、不崩溃。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository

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
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `网络不可用时显示降级提示而不崩溃`() {
        renderCheck(
            response = { UpdateHttpResponse(code = -1, body = null, error = "timeout") },
        )

        clickCheckButton()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("暂时无法检查更新").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("暂时无法检查更新").assertIsDisplayed()
    }

    @Test
    fun `已是最新版本时显示提示`() {
        renderCheck(response = { UpdateHttpResponse(code = 200, body = releaseJson("v1.8.3", versionCode = 19)) })

        clickCheckButton()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("已是最新版本").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("已是最新版本").assertIsDisplayed()
    }

    private fun renderCheck(response: () -> UpdateHttpResponse) {
        compose.setContent {
            PersonalMonitorTheme {
                UpdateScreen(
                    repository = repository,
                    currentVersionName = "1.8.3",
                    currentVersionCode = 19,
                    onBack = {},
                    checker = UpdateChecker(transport = FixedTransport(response)),
                )
            }
        }
    }

    private fun clickCheckButton() {
        compose.onAllNodesWithText("检查更新").filterToOne(hasClickAction()).performClick()
    }

    private fun releaseJson(
        tag: String,
        versionCode: Int,
    ): String {
        val body = "versionCode $versionCode\nSHA-256：$FAKE_SHA"
        val asset =
            JSONObject()
                .put("name", "PersonalMonitor-$tag.apk")
                .put("size", 10L)
                .put(
                    "browser_download_url",
                    "https://github.com/JarvisHsu/PersonalMonitor/releases/download/$tag/app.apk",
                )
        return JSONObject()
            .put("tag_name", tag)
            .put("body", body)
            .put("assets", JSONArray().put(asset))
            .toString()
    }

    private class FixedTransport(
        private val response: () -> UpdateHttpResponse,
    ) : UpdateHttpTransport {
        override fun get(
            url: String,
            headers: Map<String, String>,
        ): UpdateHttpResponse = response()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val FAKE_SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}
