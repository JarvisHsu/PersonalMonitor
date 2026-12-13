package com.personalmonitor.healthtracker.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.MeasurementPeriod
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * 记录详情弹窗：指标网格 + 本地分级解读 + 四个操作按钮。
 *
 * 解读来自 `HealthRules.analyze`，所以这里同时验证了「详情弹窗确实把解读渲染出来了」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordDetailDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixedTime = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))

    private fun record(periodTag: String? = null): VitalsRecordEntity =
        VitalsRecordEntity(
            id = 7,
            measuredAt = fixedTime,
            systolic = 139,
            diastolic = 95,
            pulse = 72,
            weightKg = 70.0,
            createdAt = fixedTime,
            periodTag = periodTag,
        )

    private fun render(record: VitalsRecordEntity) {
        compose.setContent {
            PersonalMonitorTheme {
                RecordDetailDialog(
                    record = record,
                    heightCm = 175.0,
                    onDismiss = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }
    }

    @Test
    fun `展示记录时间与指标`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordDetailDialog(
                    record = record(),
                    heightCm = 175.0,
                    onDismiss = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText("这次记录", substring = true).assertIsDisplayed()
        compose.onNodeWithText("高压").assertIsDisplayed()
        compose.onNodeWithText("低压").assertIsDisplayed()
        // 脉搏与体重在「指标网格」和「解读块」里都会出现，用 onAllNodes 取第一个判断可见
        compose.onAllNodesWithText("脉搏").onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("体重").onFirst().assertIsDisplayed()
    }

    @Test
    fun `带时段标签的记录在时间下方显示标签`() {
        render(record(periodTag = MeasurementPeriod.WAKE.name))

        compose.onNodeWithText("这次记录", substring = true).assertIsDisplayed()
        compose.onNodeWithText("睡醒").assertIsDisplayed()
    }

    @Test
    fun `未设置时段时不显示空占位`() {
        render(record())

        compose.onNodeWithText("这次记录", substring = true).assertIsDisplayed()
        compose.onNodeWithText("睡醒").assertDoesNotExist()
    }

    @Test
    fun `渲染本地分级解读`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordDetailDialog(
                    record = record(),
                    heightCm = 175.0,
                    onDismiss = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText("解读与建议").assertIsDisplayed()
        compose.onNodeWithText("1 级高血压").assertIsDisplayed()
        compose.onNodeWithText("血压").assertIsDisplayed()
    }

    @Test
    fun `四个操作按钮都在`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordDetailDialog(
                    record = record(),
                    heightCm = 175.0,
                    onDismiss = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText("删除").assertIsDisplayed()
        compose.onNodeWithText("修改").assertIsDisplayed()
        compose.onNodeWithText("复制").assertIsDisplayed()
        compose.onNodeWithText("关闭").assertIsDisplayed()
    }

    @Test
    fun `关闭与修改与删除各自回调`() {
        var dismissed = 0
        var edited = 0
        var deleted = 0
        compose.setContent {
            PersonalMonitorTheme {
                RecordDetailDialog(
                    record = record(),
                    heightCm = 175.0,
                    onDismiss = { dismissed++ },
                    onEdit = { edited++ },
                    onDelete = { deleted++ },
                )
            }
        }

        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithText("修改").performClick()
        compose.onNodeWithText("删除").performClick()

        assertEquals(1, dismissed)
        assertEquals(1, edited)
        assertEquals(1, deleted)
    }

    @Test
    fun `点复制不崩溃`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordDetailDialog(
                    record = record(),
                    heightCm = 175.0,
                    onDismiss = {},
                    onEdit = {},
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText("复制").performClick()

        compose.onNodeWithText("关闭").assertIsDisplayed()
    }
}
