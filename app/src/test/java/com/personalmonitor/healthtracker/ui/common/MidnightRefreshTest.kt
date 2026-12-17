package com.personalmonitor.healthtracker.ui.common

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.LlmConfigStore
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.export.ExportScreen
import com.personalmonitor.healthtracker.ui.record.RecordScreen
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import com.personalmonitor.healthtracker.ui.trend.TrendScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * #35：应用停在前台跨过 0 点后，页面回到前台（ON_RESUME）时
 * 「今天的记录 / 近 7 天 / 导出默认日期区间」要按新日期刷新。
 *
 * 用可调 `clock` + 可控 [LifecycleOwner] 模拟跨天与回前台，不用 Thread.sleep，也不依赖系统当前时间。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MidnightRefreshTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository
    private lateinit var llmStore: LlmConfigStore

    private val profile = ProfileEntity(name = "李雷", heightCm = 175.0)

    private class FakeLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private val owner = FakeLifecycleOwner()

    private fun at(
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 3, day, hour, minute))

    private fun record(measuredAt: Long): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = 120,
            diastolic = 80,
            createdAt = measuredAt,
        )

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
        llmStore = LlmConfigStore(context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** 先进入 RESUMED（触发一次 ON_RESUME），之后用 pause → resume 再次触发 ON_RESUME。 */
    private fun resumeAgain() {
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    @Test
    fun `rememberToday 在 ON_RESUME 后跟随注入时钟跨天`() {
        var clock = at(10, 8, 0)
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                Text(rememberToday { clock }.toString())
            }
        }
        compose.waitForIdle()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        compose.onNodeWithText("2026-03-10").assertIsDisplayed()

        clock = at(11, 0, 30)
        resumeAgain()

        compose.onNodeWithText("2026-03-11").assertIsDisplayed()
    }

    @Test
    fun `趋势页近 7 天范围在跨天后随 ON_RESUME 更新`() {
        var clock = at(10, 8, 0)
        runBlocking { repository.addRecord(record(at(5, 10, 0))) }

        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                PersonalMonitorTheme {
                    TrendScreen(repository = repository, clock = { clock })
                }
            }
        }
        compose.waitForIdle()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("1 个时间点", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // 从 3-10 跨到 3-12：近 7 天起点由 3-04 变成 3-06，3-05 的记录被排除
        clock = at(12, 0, 30)
        resumeAgain()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose
                .onAllNodesWithText("所选范围内没有血压数据", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    fun `导出页默认日期区间在跨天后随 ON_RESUME 更新`() {
        var clock = at(10, 8, 0)

        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                PersonalMonitorTheme {
                    ExportScreen(
                        repository = repository,
                        profile = profile,
                        onBack = {},
                        clock = { clock },
                    )
                }
            }
        }
        compose.waitForIdle()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("结束 2026-03-10", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("开始 2026-03-04", substring = true).assertExists()

        clock = at(11, 0, 30)
        resumeAgain()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("结束 2026-03-11", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("开始 2026-03-05", substring = true).assertExists()
    }

    @Test
    fun `记录页今天的记录在跨天后随 ON_RESUME 更新`() {
        var clock = at(10, 8, 0)
        runBlocking { repository.addRecord(record(at(10, 9, 7))) }

        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                PersonalMonitorTheme {
                    RecordScreen(
                        repository = repository,
                        profile = profile,
                        llmStore = llmStore,
                        llmConfigured = false,
                        onOpenHistory = {},
                        onOpenImport = {},
                        onOpenLlmSettings = {},
                        onOpenTrend = {},
                        clock = { clock },
                    )
                }
            }
        }
        compose.waitForIdle()
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("09:07 · 血压 mmHg", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        clock = at(11, 0, 30)
        resumeAgain()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("还没有记录", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}
