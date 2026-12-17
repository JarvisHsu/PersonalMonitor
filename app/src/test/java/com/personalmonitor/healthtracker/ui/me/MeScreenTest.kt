package com.personalmonitor.healthtracker.ui.me

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.BackupStampStore
import com.personalmonitor.healthtracker.data.HealthDatabase
import com.personalmonitor.healthtracker.data.HealthRepository
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.data.update.UpgradeAlert
import com.personalmonitor.healthtracker.domain.HealthRules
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

    @Test
    fun `只剩一个反馈与建议入口`() {
        render()

        compose.onNodeWithText("反馈与建议").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("报告问题或提建议").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("反馈问题").assertDoesNotExist()
        compose.onNodeWithText("功能建议").assertDoesNotExist()
    }

    @Test
    fun `点反馈与建议触发打开弹窗的回调`() {
        var opened = false
        render(onOpenFeedback = { opened = true })

        compose.onNodeWithText("反馈与建议").performScrollTo().performClick()

        assertTrue("点击「反馈与建议」应触发 onOpenFeedback", opened)
    }

    @Test
    fun `记录不足 10 条时不显示备份提醒`() {
        seedRecords(9)
        render()

        waitForText("9 条")

        compose.onNodeWithText("去备份").assertDoesNotExist()
        compose.onNodeWithText("已有 9 条记录，尚未备份过").assertDoesNotExist()
    }

    @Test
    fun `满 10 条且从未备份时提示尚未备份过`() {
        seedRecords(10)
        render()

        waitForText("10 条")

        compose.onNodeWithText("已有 10 条记录，尚未备份过").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("去备份").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `满 10 条且上次备份超过 30 天时提示已超过 30 天`() {
        markLastBackupAt(NOW - 31 * DAY_MILLIS)
        seedRecords(10)
        render()

        waitForText("10 条")

        compose.onNodeWithText("距上次备份已超过 30 天").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("已有 10 条记录，尚未备份过").assertDoesNotExist()
    }

    @Test
    fun `满 10 条但最近备份过时不显示备份提醒`() {
        markLastBackupAt(NOW - DAY_MILLIS)
        seedRecords(10)
        render()

        waitForText("10 条")

        compose.onNodeWithText("去备份").assertDoesNotExist()
        compose.onNodeWithText("距上次备份已超过 30 天").assertDoesNotExist()
    }

    @Test
    fun `点去备份触发进入备份页的回调`() {
        seedRecords(10)
        var opened = false
        render(onOpenBackup = { opened = true })

        waitForText("10 条")
        compose.onNodeWithText("去备份").performScrollTo().performClick()

        assertTrue("点击「去备份」应触发 onOpenBackup", opened)
    }

    @Test
    fun `免责声明默认收起点击关于数据展开再点收起`() {
        render()

        // 默认收起：免责正文不占位，数据安全提示仍默认可见。
        compose.onNodeWithText(HealthRules.DISCLAIMER).assertDoesNotExist()
        compose
            .onNodeWithText("所有记录仅保存在本机", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithContentDescription("展开免责声明").assertExists()

        compose.onNodeWithText("关于数据").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(HealthRules.DISCLAIMER).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("收起免责声明").assertExists()

        compose.onNodeWithText("关于数据").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(HealthRules.DISCLAIMER).assertDoesNotExist()
        compose.onNodeWithContentDescription("展开免责声明").assertExists()
        compose
            .onNodeWithText("所有记录仅保存在本机", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `检查更新入口显示当前版本与可更新版本`() {
        render(currentVersionName = "1.8.3", currentVersionCode = 19, availableVersionName = "1.8.4")

        compose.onNodeWithText("应用更新").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("检查更新").performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText("当前版本 v1.8.3（19） · 可更新到 v1.8.4", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `升级后数据异常时顶部显示横幅与备份路径`() {
        render(
            upgradeAlert =
                UpgradeAlert(
                    message = "升级后数据校验异常，可恢复升级前备份",
                    detail = "记录条数：升级前 10 条，现在 8 条",
                    backupPath = "Download/PersonalMonitor/auto-backup-1.8.3-20261214-083000.json",
                ),
        )

        compose.onNodeWithText("升级后数据校验异常，可恢复升级前备份").assertIsDisplayed()
        compose.onNodeWithText("记录条数：升级前 10 条，现在 8 条").assertIsDisplayed()
        compose
            .onNodeWithText("Download/PersonalMonitor/auto-backup-1.8.3-20261214-083000.json", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithText("去数据备份与恢复").assertIsDisplayed()
    }

    private fun render(
        llmConfigured: Boolean = false,
        onOpenBackup: () -> Unit = {},
        onOpenFeedback: () -> Unit = {},
        currentVersionName: String = "1.8.3",
        currentVersionCode: Int = 19,
        availableVersionName: String? = null,
        upgradeAlert: UpgradeAlert? = null,
    ) {
        compose.setContent {
            PersonalMonitorTheme {
                MeScreen(
                    repository = repository,
                    profile = profile,
                    llmConfigured = llmConfigured,
                    onOpenExport = {},
                    onOpenBackup = onOpenBackup,
                    onOpenLlmSettings = {},
                    onOpenFeedback = onOpenFeedback,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    availableVersionName = availableVersionName,
                    upgradeAlert = upgradeAlert,
                    now = { NOW },
                )
            }
        }
    }

    private fun seedRecords(count: Int) {
        runBlocking {
            repository.addRecords(List(count) { index -> record(weightKg = 70.0 + index) })
        }
    }

    private fun markLastBackupAt(at: Long) {
        BackupStampStore(ApplicationProvider.getApplicationContext<Context>()).markBackedUp(at)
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
        const val DAY_MILLIS = 24L * 60 * 60 * 1000

        /** 2026-06-15 10:30（本地时区） */
        val FIXED_TIME: Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))

        /** 测试里固定的「现在」 */
        val NOW: Long = FIXED_TIME
    }
}
