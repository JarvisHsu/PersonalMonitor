package com.personalmonitor.healthtracker.ui.export

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.ProfileEntity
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
import java.time.temporal.ChronoUnit

/**
 * 导出页里不依赖系统能力的部分：标题、日期区间文案、按钮状态与空区间提示。
 *
 * 默认区间取 `LocalDate.now()`，页面没有注入时钟的入口；所以固定时间的记录只能先通过
 * 「全部」纳入区间，才能断言非空状态下的「生成图片」。真正的 MediaStore 写文件、
 * 系统分享与 CSV 文件选择都不在这里触发。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExportScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository

    private val profile = ProfileEntity(name = "张三", heightCm = 175.0)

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
    fun `初始渲染展示标题日期区间与空区间按钮`() {
        render()

        compose.onNodeWithText("导出报告").assertIsDisplayed()
        compose.onNodeWithText("开始 ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("结束 ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("该区间共 0 条记录，覆盖 7 天").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("该区间无记录").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("导出明细为 CSV（Excel 可打开）").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("导出明细为 CSV（Excel 可打开）").assertIsNotEnabled()
    }

    @Test
    fun `区间内没有记录时点生成提示调整日期`() {
        render()

        compose.onNodeWithText("该区间无记录").performScrollTo().performClick()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose
                .onAllNodesWithText("该区间内没有记录，请调整日期后重试")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose
            .onNodeWithText("该区间内没有记录，请调整日期后重试")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `全部把固定时间记录纳入区间后显示生成图片`() {
        runBlocking { repository.addRecord(record()) }
        render()

        // 固定时间的记录落在默认「近 7 天」之外，所以初始仍显示空区间按钮。
        compose.onNodeWithText("该区间无记录").performScrollTo().assertIsDisplayed()

        clickAllPreset()
        compose.onNodeWithText("开始 2026-06-15").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("结束 ", substring = true).performScrollTo().assertIsDisplayed()
        // 「全部」的结束日期是今天，覆盖天数据此计算；单日时才会是 1 天。
        val expectedDays =
            ChronoUnit
                .DAYS
                .between(TimeUtils.toLocalDateTime(FIXED_TIME).toLocalDate(), LocalDate.now())
                .toInt() + 1
        compose.onNodeWithText("该区间共 1 条记录，覆盖 $expectedDays 天").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("生成图片", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `近 7 天只有 6 天有记录时仍显示覆盖 7 天`() {
        // 回归 #16：12-07 ~ 12-13 有 6 天各一条记录，区间文案必须说 7 天。
        val today = LocalDate.now()
        runBlocking {
            (1..6).forEach { daysAgo ->
                val measuredAt =
                    TimeUtils.toEpochMillis(
                        LocalDateTime.of(today.minusDays(daysAgo.toLong()), LocalTime.of(8, 0)),
                    )
                repository.addRecord(
                    VitalsRecordEntity(
                        measuredAt = measuredAt,
                        systolic = 120,
                        diastolic = 80,
                        pulse = 70,
                        weightKg = 70.0,
                        createdAt = measuredAt,
                    ),
                )
            }
        }
        render()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose
                .onAllNodesWithText("该区间共 6 条记录，覆盖 7 天")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("该区间共 6 条记录，覆盖 7 天").performScrollTo().assertIsDisplayed()
    }

    /**
     * 「全部」出现两次：日期预设按钮与趋势图 FilterChip，预设按钮在前。
     *
     * 点预设要先让 records Flow 把记录送进界面（页面没有别的固定时间入口可以等），
     * 若首帧还没收到数据，这次点击不会改变区间；等界面 idle 后再点一次即可。
     */
    private fun clickAllPreset() {
        repeat(5) {
            compose.onAllNodesWithText("全部")[0].performScrollTo().performClick()
            compose.waitForIdle()
            if (compose.onAllNodesWithText("生成图片", substring = true).fetchSemanticsNodes().isNotEmpty()) {
                return
            }
        }
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText("生成图片", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun render() {
        compose.setContent {
            PersonalMonitorTheme {
                ExportScreen(
                    repository = repository,
                    profile = profile,
                    onBack = {},
                )
            }
        }
    }

    private fun record(): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = FIXED_TIME,
            systolic = 120,
            diastolic = 80,
            pulse = 70,
            weightKg = 70.0,
            createdAt = FIXED_TIME,
        )

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L

        /** 2026-06-15 10:30（本地时区） */
        val FIXED_TIME: Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))
    }
}
