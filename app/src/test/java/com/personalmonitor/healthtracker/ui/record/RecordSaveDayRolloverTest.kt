package com.personalmonitor.healthtracker.ui.record

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
import com.personalmonitor.healthtracker.data.diagnostics.Diagnostics
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 跨天保存回归：表单没手动选过时间时，今天点保存绝不能把记录写成昨天的日期。
 *
 * 两个真实触发路径：
 * 1. 昨天填了一半未保存，系统在后台回收进程，今天从最近任务恢复（rememberSaveable 还原旧 measuredAt）；
 * 2. 页面一直停在前台/后台跨过 0 点，表单里还留着昨天的默认时间。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordSaveDayRolloverTest {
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

    private fun at(
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        TimeUtils.toEpochMillis(
            LocalDateTime.of(LocalDate.of(2026, 12, day), LocalTime.of(hour, minute)),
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
        Diagnostics.resetForTest()
        Diagnostics.init(context)
        Diagnostics.clear()
    }

    @After
    fun tearDown() {
        Diagnostics.resetForTest()
        database.close()
    }

    @Test
    fun `昨天填写并被系统回收后今天恢复保存应记到今天`() {
        var clock = at(22, 21, 5)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            PersonalMonitorTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides null) {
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

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("低压").performTextInput("80")

        // 进程在后台被回收，第二天从最近任务恢复：rememberSaveable 还原表单（含昨天的 measuredAt）
        clock = at(23, 8, 35)
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("保存记录").performClick()
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("已保存", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        val saved =
            runBlocking {
                database
                    .vitalsRecordDao()
                    .observeAll()
                    .first()
                    .single()
            }
        assertEquals("2026-12-23 08:35", TimeUtils.formatFull(saved.measuredAt))
        val logs = Diagnostics.text()
        assertTrue(logs.contains("TIME_ROLLOVER from=2026-12-22 21:05 to=2026-12-23 08:35"))
        assertTrue(logs.contains("RECORD_SAVE now=2026-12-23 08:35 formTime=2026-12-23 08:35"))
        assertTrue(logs.contains("savedAt=2026-12-23 08:35 daysAgo=0 manual=false edited=true"))
    }

    @Test
    fun `昨天只是打开过空表单今天恢复后立刻填写保存也应记到今天`() {
        // 最常见路径：昨天用过 App（表单是空的），夜间进程被系统回收；
        // 今天恢复后 60 秒内开始填写，旧实现会在第一次默认时间刷新前就停掉定时器。
        var clock = at(22, 22, 0)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            PersonalMonitorTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides null) {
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

        clock = at(23, 8, 35)
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("保存记录").performClick()
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("已保存", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        val saved =
            runBlocking {
                database
                    .vitalsRecordDao()
                    .observeAll()
                    .first()
                    .single()
            }
        assertEquals("2026-12-23 08:35", TimeUtils.formatFull(saved.measuredAt))
        val logs = Diagnostics.text()
        assertTrue(logs.contains("RECORD_SAVE now=2026-12-23 08:35 formTime=2026-12-23 08:35"))
        assertTrue(logs.contains("kinds=BP"))
    }

    @Test
    fun `填写后停在页面跨过零点再保存应记到新的一天`() {
        val owner = FakeLifecycleOwner()
        var clock = at(22, 23, 58)
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalSoftwareKeyboardController provides null,
            ) {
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

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("低压").performTextInput("80")

        clock = at(23, 0, 2)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        compose.onNodeWithText("保存记录").performClick()
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("已保存", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        val saved =
            runBlocking {
                database
                    .vitalsRecordDao()
                    .observeAll()
                    .first()
                    .single()
            }
        assertEquals("2026-12-23 00:02", TimeUtils.formatFull(saved.measuredAt))
        val logs = Diagnostics.text()
        assertTrue(logs.contains("TIME_ROLLOVER from=2026-12-22 23:58 to=2026-12-23 00:02"))
        assertTrue(logs.contains("savedAt=2026-12-23 00:02 daysAgo=0"))
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}
