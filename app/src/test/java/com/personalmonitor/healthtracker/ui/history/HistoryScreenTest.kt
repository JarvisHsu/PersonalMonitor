package com.personalmonitor.healthtracker.ui.history

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordDao
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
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
 * 「全部记录」页的屏幕级测试：内存 Room + Robolectric 真实渲染（不需要模拟器）。
 *
 * 断言的都是用户可见的中文文案：分组标题、空态、删除确认弹窗、修改弹窗、总条数；
 * 删除是否生效直接数数据库行数。
 *
 * 时间用 [TimeUtils] 构造：`todayAt` 固定时/分、日期取当天（分组标题才会是「今天」）；
 * [FIXED_OLD_TIME] 是真正的固定时间戳，用来锁住「超过 30 天显示具体日期」的分组标题。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository
    private lateinit var recordDao: VitalsRecordDao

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
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun setHistoryScreen() {
        compose.setContent {
            PersonalMonitorTheme {
                HistoryScreen(
                    repository = repository,
                    profile = profile,
                    onBack = {},
                )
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

    private fun daysAgoAt(
        days: Long,
        hour: Int,
        minute: Int,
    ): Long =
        TimeUtils.toEpochMillis(
            LocalDateTime.of(LocalDate.now().minusDays(days), LocalTime.of(hour, minute)),
        )

    private fun record(measuredAt: Long): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = 120,
            diastolic = 80,
            createdAt = measuredAt,
        )

    @Test
    fun `有记录时按天分组显示今天标题`() {
        runBlocking { recordDao.insert(record(todayAt(9, 7))) }

        setHistoryScreen()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("今天").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("今天").assertIsDisplayed()
        compose.onNodeWithText("1 次").assertIsDisplayed()
        compose.onNodeWithText("09:07 · 血压 mmHg").assertIsDisplayed()
    }

    @Test
    fun `跨天记录分成两组且固定日期标题可见`() {
        runBlocking {
            recordDao.insert(record(todayAt(9, 7)))
            recordDao.insert(record(FIXED_OLD_TIME))
        }

        setHistoryScreen()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("2020-01-02").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("今天").assertIsDisplayed()
        compose.onNodeWithText("2020-01-02").assertIsDisplayed()
    }

    @Test
    fun `前天与大前天的分组标题使用统一用词`() {
        runBlocking {
            recordDao.insert(record(daysAgoAt(2, 9, 7)))
            recordDao.insert(record(daysAgoAt(3, 21, 30)))
        }

        setHistoryScreen()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("大前天").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("前天").assertIsDisplayed()
        compose.onNodeWithText("大前天").assertIsDisplayed()
        // 旧实现这里会显示「2 天前」「3 天前」，与时间选择器的「前天」对不上
        compose.onNodeWithText("2 天前").assertDoesNotExist()
        compose.onNodeWithText("3 天前").assertDoesNotExist()
    }

    @Test
    fun `空数据时显示空态文案`() {
        setHistoryScreen()

        compose.onNodeWithText("还没有任何记录。回到「记录」页填写一条即可。").assertIsDisplayed()
    }

    @Test
    fun `点删除图标确认后数据库条数减少`() {
        runBlocking { recordDao.insert(record(todayAt(9, 7))) }

        setHistoryScreen()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithContentDescription("删除该条记录").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("删除该条记录").performClick()
        compose.onNodeWithText("删除这条记录？").assertIsDisplayed()
        compose.onNodeWithText("删除").performClick()

        compose.waitUntil(TIMEOUT_MILLIS) { runBlocking { recordDao.count() } == 0 }
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose
                .onAllNodesWithText("还没有任何记录。回到「记录」页填写一条即可。")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("还没有任何记录。回到「记录」页填写一条即可。").assertIsDisplayed()
    }

    @Test
    fun `点编辑图标打开修改记录弹窗`() {
        runBlocking { recordDao.insert(record(todayAt(9, 7))) }

        setHistoryScreen()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithContentDescription("编辑该条记录").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("编辑该条记录").performClick()

        compose.onNodeWithText("修改记录").assertIsDisplayed()
    }

    @Test
    fun `顶部显示记录总条数`() {
        runBlocking {
            recordDao.insert(record(todayAt(9, 7)))
            recordDao.insert(record(todayAt(21, 30)))
        }

        setHistoryScreen()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("2 条").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("2 条").assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L

        /** 2020-01-02 08:15（本地时区）：距今超过 31 天，分组标题会退化成具体日期。 */
        val FIXED_OLD_TIME: Long = TimeUtils.toEpochMillis(LocalDateTime.of(2020, 1, 2, 8, 15))
    }
}
