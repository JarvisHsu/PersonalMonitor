package com.personalmonitor.healthtracker.ui.record

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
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
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordDao
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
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
 * 「记录」页的屏幕级测试：内存 Room + Robolectric 真实渲染整个页面（不需要模拟器）。
 *
 * 断言口径是用户可见的中文文案：问候语、空态、校验错误、保存提示；是否真的落库则直接数数据库行数，
 * 不依赖任何内部状态。数据库执行器与 AppRootSmokeTest 同款「当前线程直接执行」，
 * 让 Room Flow 的首次发射尽早完成；所有异步等待都用 `waitUntil`，不用 `Thread.sleep`。
 *
 * 时间一律用 [TimeUtils] 构造。注意「今天的记录」这条路径本身就依赖当天日期：
 * [todayAt] 只把时/分固定成可断言的常量，日期取 `LocalDate.now()`，否则页面会把它过滤掉。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository
    private lateinit var recordDao: VitalsRecordDao
    private lateinit var llmStore: LlmConfigStore
    private var trendOpened = 0

    /** 记录软键盘 hide() 的调用次数，替代真实 IME（Robolectric 里没有可观察的软键盘）。 */
    private val keyboard = RecordingKeyboardController()

    private val profile = ProfileEntity(name = "李雷", heightCm = 175.0)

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
        recordDao = database.vitalsRecordDao()
        repository = HealthRepository(database.profileDao(), recordDao)
        llmStore = LlmConfigStore(context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun setRecordScreen(llmConfigured: Boolean = false) {
        trendOpened = 0
        compose.setContent {
            PersonalMonitorTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    RecordScreen(
                        repository = repository,
                        profile = profile,
                        llmStore = llmStore,
                        llmConfigured = llmConfigured,
                        onOpenHistory = {},
                        onOpenImport = {},
                        onOpenLlmSettings = {},
                        onOpenTrend = { trendOpened++ },
                    )
                }
            }
        }
    }

    private fun todayAt(
        hour: Int,
        minute: Int,
    ): Long =
        TimeUtils.toEpochMillis(
            LocalDateTime.of(LocalDate.now(), LocalTime.of(hour, minute)),
        )

    private fun record(measuredAt: Long): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = 120,
            diastolic = 80,
            createdAt = measuredAt,
        )

    /** 当前屏幕上所有「已保存 …」提示的文本。 */
    private fun saveMessages(): List<String> =
        compose
            .onAllNodesWithText("已保存", substring = true)
            .fetchSemanticsNodes()
            .mapNotNull { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            }

    @Test
    fun `顶部问候语包含档案里的名字`() {
        setRecordScreen()

        compose.onNodeWithText("李雷，今天感觉怎么样？").assertIsDisplayed()
    }

    @Test
    fun `没有今天的记录时显示空态文案`() {
        setRecordScreen()

        compose
            .onNodeWithText("还没有记录", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `今天已有记录时显示该记录且空态文案消失`() {
        runBlocking { recordDao.insert(record(todayAt(9, 7))) }

        setRecordScreen()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("09:07 · 血压 mmHg").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("09:07 · 血压 mmHg").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("还没有记录", substring = true).assertDoesNotExist()
        compose.onNodeWithText("1 条", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `什么都不填点保存时提示至少填写一项指标`() {
        setRecordScreen()

        compose.onNodeWithText("保存记录").performClick()

        compose.onNodeWithText("至少填写一项指标").performScrollTo().assertIsDisplayed()
        assertEquals(0, runBlocking { recordDao.count() })
    }

    @Test
    fun `填写合法血压保存后入库并提示已保存`() {
        setRecordScreen()

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("低压").performTextInput("80")
        compose.onNodeWithText("保存记录").performClick()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("已保存", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("已保存", substring = true).assertIsDisplayed()
        compose.waitUntil(TIMEOUT_MILLIS) { runBlocking { recordDao.count() } == 1 }

        val saved = runBlocking { recordDao.observeAll().first().single() }
        assertEquals(120, saved.systolic)
        assertEquals(80, saved.diastolic)
    }

    @Test
    fun `保存成功后提示去趋势页并可点击跳转`() {
        setRecordScreen()

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("低压").performTextInput("80")
        compose.onNodeWithText("保存记录").performClick()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("去趋势页看看 →").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("去趋势页看看 →").assertIsDisplayed()
        compose.onNodeWithText("去趋势页看看 →").performClick()
        compose.waitUntil(TIMEOUT_MILLIS) { trendOpened == 1 }
        assertEquals(1, trendOpened)
    }

    @Test
    fun `保存成功后收起软键盘`() {
        setRecordScreen()

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("保存记录").performClick()

        compose.waitUntil(TIMEOUT_MILLIS) {
            keyboard.hideCount == 1 && saveMessages().isNotEmpty()
        }
        assertEquals(1, keyboard.hideCount)
        compose.onNodeWithText("已保存", substring = true).assertIsDisplayed()
    }

    @Test
    fun `当天保存的提示只有时刻`() {
        setRecordScreen()

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("低压").performTextInput("80")
        compose.onNodeWithText("保存记录").performClick()

        compose.waitUntil(TIMEOUT_MILLIS) {
            saveMessages().any { TODAY_MESSAGE.matches(it) }
        }
        assertTrue(saveMessages().any { TODAY_MESSAGE.matches(it) })
    }

    @Test
    fun `补录到前天时保存提示带月日`() {
        setRecordScreen()

        compose.onNodeWithContentDescription("选择测量时间").performClick()
        compose.onNodeWithText("前天").performClick()
        compose.onNodeWithText("确定").performClick()
        // 表单上的测量时间标签也换成统一用词「前天」
        compose.onNodeWithText("前天", substring = true).assertIsDisplayed()

        compose.onNodeWithText("高压").performTextInput("120")
        compose.onNodeWithText("低压").performTextInput("80")
        compose.onNodeWithText("保存记录").performClick()

        compose.waitUntil(TIMEOUT_MILLIS) {
            saveMessages().any { BACKFILL_MESSAGE.matches(it) }
        }
        assertTrue(saveMessages().any { BACKFILL_MESSAGE.matches(it) })
    }

    @Test
    fun `越界高压保存时报错且不入库`() {
        setRecordScreen()

        compose.onNodeWithText("高压").performTextInput("300")
        compose.onNodeWithText("保存记录").performClick()

        compose.onNodeWithText("高压需在 60~260 mmHg 之间").performScrollTo().assertIsDisplayed()
        assertEquals(0, runBlocking { recordDao.count() })
    }

    @Test
    fun `未配置大模型时显示配置引导`() {
        setRecordScreen(llmConfigured = false)

        compose
            .onNodeWithText("用大模型一键填写", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("一句话填写").assertDoesNotExist()
        compose.onNodeWithText("导入历史").assertDoesNotExist()
    }

    @Test
    fun `已配置大模型时显示一句话填写与导入历史`() {
        setRecordScreen(llmConfigured = true)

        compose.onNodeWithText("一句话填写").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("导入历史").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("用大模型一键填写", substring = true).assertDoesNotExist()
    }

    @Test
    fun `沿用上次体重取最近一条而不是最旧一条`() {
        // 回归：allRecords 是 measured_at DESC，曾经用 lastOrNull 取到最旧一条
        runBlocking {
            recordDao.insert(
                VitalsRecordEntity(
                    measuredAt = 1_600_000_000_000L,
                    weightKg = 60.0,
                    createdAt = 1_600_000_000_000L,
                ),
            )
            recordDao.insert(
                VitalsRecordEntity(
                    measuredAt = 1_700_000_000_000L,
                    weightKg = 70.0,
                    createdAt = 1_700_000_000_000L,
                ),
            )
        }
        setRecordScreen()

        compose.onNodeWithText("沿用上次体重 70 kg").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `Activity 重建后尚未保存的表单输入仍在`() {
        // 旋转屏幕会让 Activity 重建；表单若只放在 remember 里，用户输入会全部丢失。
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            PersonalMonitorTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    RecordScreen(
                        repository = repository,
                        profile = profile,
                        llmStore = llmStore,
                        llmConfigured = false,
                        onOpenHistory = {},
                        onOpenImport = {},
                        onOpenLlmSettings = {},
                        onOpenTrend = {},
                    )
                }
            }
        }

        compose.onNodeWithText("高压").performTextInput("125")
        compose.onNodeWithText("体重").performTextInput("70.0")

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("125").assertIsDisplayed()
        compose.onNodeWithText("70.0").assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L

        /** 当天保存只写时刻（issue #19 第 2 项）。 */
        val TODAY_MESSAGE = Regex("""已保存 \d{2}:\d{2} · 高压 120 · 低压 80""")

        /** 补录到其他日期时提示必须带月-日，例如「已保存 12-12 21:00 · …」。 */
        val BACKFILL_MESSAGE = Regex("""已保存 \d{2}-\d{2} \d{2}:\d{2} · 高压 120 · 低压 80""")
    }
}

/** 只关心 hide() 次数的软键盘替身：Robolectric 里没有可观察的 IME。 */
private class RecordingKeyboardController : SoftwareKeyboardController {
    var hideCount = 0

    override fun show() = Unit

    override fun hide() {
        hideCount++
    }
}
