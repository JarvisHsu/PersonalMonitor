package com.personalmonitor.healthtracker.ui.trend

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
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
 * 「趋势」页的渲染层测试：标题、空态、指标与时间范围 chip、区间统计区块、切换指标后的稳定性。
 *
 * 只断言 Compose 语义树里的中文文案，不断言 Canvas 画出来的点线；指标是否真的切换用
 * 「区间统计」里统计行的数量（高压 + 低压 = 2 行，脉搏 = 1 行）间接确认。三条记录的日期
 * 取 `LocalDate.now()` 往前推 0/1/2 天，保证默认的「近 7 天」一定覆盖它们。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrendScreenTest {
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

    private fun render() {
        compose.setContent {
            PersonalMonitorTheme {
                TrendScreen(repository = repository)
            }
        }
    }

    /** 当天往前推 [daysAgo] 天的固定时刻，避免「近 7 天」把记录过滤掉。 */
    private fun dayAgoAt(
        daysAgo: Long,
        hour: Int,
        minute: Int,
    ): Long =
        TimeUtils.toEpochMillis(
            LocalDateTime.of(
                LocalDate.now().minusDays(daysAgo),
                LocalTime.of(hour, minute),
            ),
        )

    private fun record(
        measuredAt: Long,
        systolic: Int,
        diastolic: Int,
        pulse: Int,
        weightKg: Double,
    ): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            createdAt = measuredAt,
        )

    private fun seedThreeDays() {
        runBlocking {
            repository.addRecord(record(dayAgoAt(0L, 9, 0), 120, 80, 70, 70.0))
            repository.addRecord(record(dayAgoAt(1L, 9, 30), 126, 82, 74, 70.4))
            repository.addRecord(record(dayAgoAt(2L, 10, 0), 118, 78, 68, 69.8))
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `没有记录时显示标题与空态文案`() {
        render()

        compose.onNodeWithText("趋势").assertIsDisplayed()
        compose.onNodeWithText("0 天 / 0 次").performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText("去「记录」页填一条", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("区间统计").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("当前范围内没有该指标数据").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("近期变化").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("所选范围内暂无数据").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `三条记录时显示指标与时间范围 chip 及区间统计`() {
        seedThreeDays()
        render()

        waitForText("3 天 / 3 次")

        // 高压 / 低压在指标 chip、图例和统计行里都会出现，用 onAllNodes 取第一个判断存在。
        val metricLabels = listOf("高压", "低压", "血压", "脉搏", "体重")
        metricLabels.forEach { label ->
            compose.onAllNodesWithText(label).onFirst().assertIsDisplayed()
        }
        compose.onNodeWithText("近 7 天").assertIsDisplayed()
        compose.onNodeWithText("近 30 天").assertIsDisplayed()
        // 「全部」既是指标 chip 也是时间范围 chip，页面上出现两次。
        assertEquals(2, compose.onAllNodesWithText("全部").fetchSemanticsNodes().size)
        compose.onNodeWithText("3 个时间点").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("区间统计").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("近期变化").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `点脉搏指标 chip 后页面不崩溃且统计跟着切换`() {
        seedThreeDays()
        render()

        waitForText("3 天 / 3 次")
        // 血压模式下「区间统计」有高压、低压两行。
        assertEquals(2, compose.onAllNodesWithText("平均").fetchSemanticsNodes().size)

        compose.onAllNodesWithText("脉搏").onFirst().performClick()

        compose.onNodeWithText("趋势").assertIsDisplayed()
        compose.onNodeWithText("区间统计").performScrollTo().assertIsDisplayed()
        // 切到脉搏后只剩一行统计，且「脉搏」除了指标 chip 还出现在统计行与图例里。
        assertEquals(1, compose.onAllNodesWithText("平均").fetchSemanticsNodes().size)
        assertTrue(compose.onAllNodesWithText("脉搏").fetchSemanticsNodes().size >= 2)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
    }
}
