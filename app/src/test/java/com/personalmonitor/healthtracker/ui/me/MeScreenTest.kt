package com.personalmonitor.healthtracker.ui.me

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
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
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * 「我的」页：档案展示、保存校验、大模型入口副标题。
 *
 * 页面当前没有单独的「修改」按钮，姓名与身高一直是可编辑输入框，所以「进入编辑态」
 * 这一步用直接改输入框代替，保存行为与校验照常覆盖。页面是整屏 verticalScroll，
 * 下半部分内容在测试默认小屏上要滚动后才能断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: HealthDatabase
    private lateinit var repository: HealthRepository
    private lateinit var profile: ProfileEntity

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
        runBlocking { repository.saveProfile("张三", 175.0) }
        profile = runBlocking { repository.getProfile()!! }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `显示档案名字身高与累计记录`() {
        runBlocking {
            repository.addRecord(record(weightKg = 70.0))
            repository.addRecord(record(weightKg = 71.0))
        }
        render()

        waitForText("2 条")

        compose.onNodeWithText("张三").assertIsDisplayed()
        compose.onNodeWithText("175").assertIsDisplayed()
        compose.onNodeWithText("cm").assertIsDisplayed()
        compose.onNodeWithText("累计记录").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2 条").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("按身高 175 cm 计算").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `改档案保存后数据库更新并提示已保存`() {
        render()

        compose.onNodeWithText("张三").performTextReplacement("李四")
        compose.onNodeWithText("175").performTextReplacement("180")
        compose.onNodeWithText("保存档案").performScrollTo().performClick()

        waitForText("已保存，BMI 将按新身高重新计算")

        val saved = runBlocking { repository.getProfile() }
        assertEquals("李四", saved?.name)
        assertEquals(180.0, saved?.heightCm ?: 0.0, 1.0E-9)
        compose.onNodeWithText("李四").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("180").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `名字为空时保存提示名字不能为空`() {
        render()

        compose.onNodeWithText("张三").performTextClearance()
        compose.onNodeWithText("保存档案").performScrollTo().performClick()

        compose.onNodeWithText("名字不能为空").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `身高超出范围时保存提示范围`() {
        render()

        compose.onNodeWithText("175").performTextReplacement("300")
        compose.onNodeWithText("保存档案").performScrollTo().performClick()

        compose.onNodeWithText("身高需在 50~250 cm 之间").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `未配置大模型时入口显示未配置副标题`() {
        render(llmConfigured = false)

        compose.onNodeWithText("未配置 · 配置后可快速导入历史数据").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("已配置 · 支持一句话填写与历史数据导入").assertDoesNotExist()
    }

    @Test
    fun `已配置大模型时入口显示已配置副标题`() {
        render(llmConfigured = true)

        compose.onNodeWithText("已配置 · 支持一句话填写与历史数据导入").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("未配置 · 配置后可快速导入历史数据").assertDoesNotExist()
    }

    private fun render(llmConfigured: Boolean = false) {
        compose.setContent {
            PersonalMonitorTheme {
                MeScreen(
                    repository = repository,
                    profile = profile,
                    llmConfigured = llmConfigured,
                    onOpenExport = {},
                    onOpenBackup = {},
                    onOpenLlmSettings = {},
                )
            }
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun record(weightKg: Double?): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = FIXED_TIME,
            systolic = 120,
            diastolic = 80,
            pulse = 70,
            weightKg = weightKg,
            createdAt = FIXED_TIME,
        )

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L

        /** 2026-06-15 10:30（本地时区） */
        val FIXED_TIME: Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))
    }
}
