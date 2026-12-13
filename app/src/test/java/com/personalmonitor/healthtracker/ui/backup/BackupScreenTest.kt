package com.personalmonitor.healthtracker.ui.backup

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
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
import java.time.LocalDateTime

/**
 * 备份页的静态结构、无记录禁用态与有记录时按钮文案。
 *
 * 「选择备份文件」会拉起系统 SAF 选择器，导出备份也依赖 SAF 写文件，这里只覆盖
 * 按钮状态与页面文案，不触发系统文件选择与写入。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupScreenTest {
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
    fun `标题与两个按钮文案可见`() {
        render()

        compose.onNodeWithText("数据备份与恢复").assertIsDisplayed()
        compose.onNodeWithText("导出备份").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("从备份恢复").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("暂无记录可导出").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("选择备份文件").performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText("当前共 0 条记录", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `无记录时导出按钮不可点击`() {
        render()

        compose.onNodeWithText("暂无记录可导出").assertIsNotEnabled()
    }

    @Test
    fun `有记录时导出按钮变为选择位置并导出`() {
        runBlocking { repository.addRecord(record()) }
        render()

        compose.waitUntil(TIMEOUT_MILLIS) {
            compose
                .onAllNodesWithText("当前共 1 条记录", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("选择位置并导出").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("选择位置并导出").assertIsEnabled()
        compose.onNodeWithText("暂无记录可导出").assertDoesNotExist()
    }

    private fun render() {
        compose.setContent {
            PersonalMonitorTheme {
                BackupScreen(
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
