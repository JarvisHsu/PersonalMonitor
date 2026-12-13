package com.personalmonitor.healthtracker.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * 记录行的渲染与按钮回调。
 *
 * 一行记录同时承载「数值 + 单位 + 指标名 + 编辑/删除入口」，这里断言的是
 * 用户真正能看到的那几个字符串，以及按钮确实接到对应回调。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordRowTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixedTime =
        TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))

    private fun fullRecord(): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = fixedTime,
            systolic = 120,
            diastolic = 80,
            pulse = 70,
            weightKg = 70.5,
            createdAt = fixedTime,
        )

    @Test
    fun `完整记录显示四项指标`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordRow(record = fullRecord(), showDate = false, onEdit = {}, onDelete = {})
            }
        }

        compose.onNodeWithText("高压").assertIsDisplayed()
        compose.onNodeWithText("低压").assertIsDisplayed()
        compose.onNodeWithText("脉搏").assertIsDisplayed()
        compose.onNodeWithText("体重").assertIsDisplayed()
    }

    @Test
    fun `显示时间与汇总单位`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordRow(record = fullRecord(), showDate = false, onEdit = {}, onDelete = {})
            }
        }

        compose.onNodeWithText("10:30", substring = true).assertIsDisplayed()
        compose.onNodeWithText("mmHg", substring = true).assertIsDisplayed()
    }

    @Test
    fun `showDate 为真时显示日期`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordRow(record = fullRecord(), showDate = true, onEdit = {}, onDelete = {})
            }
        }

        compose.onNodeWithText("2026-06-15", substring = true).assertIsDisplayed()
    }

    @Test
    fun `空记录显示无数据`() {
        compose.setContent {
            PersonalMonitorTheme {
                RecordRow(
                    record = VitalsRecordEntity(measuredAt = fixedTime, createdAt = fixedTime),
                    showDate = false,
                    onEdit = {},
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText("无数据", substring = true).assertIsDisplayed()
    }

    @Test
    fun `编辑与删除按钮各自回调`() {
        var edited = 0
        var deleted = 0
        compose.setContent {
            PersonalMonitorTheme {
                RecordRow(
                    record = fullRecord(),
                    showDate = false,
                    onEdit = { edited++ },
                    onDelete = { deleted++ },
                )
            }
        }

        compose.onNodeWithContentDescription("编辑该条记录").performClick()
        compose.onNodeWithContentDescription("删除该条记录").performClick()

        assertEquals(1, edited)
        assertEquals(1, deleted)
    }

    @Test
    fun `整行点击回调在提供了 onClick 时生效`() {
        var clicked = 0
        compose.setContent {
            PersonalMonitorTheme {
                RecordRow(
                    record = fullRecord(),
                    showDate = false,
                    onEdit = {},
                    onDelete = {},
                    onClick = { clicked++ },
                )
            }
        }

        compose.onNodeWithText("高压").performClick()

        assertTrue("点击行内内容应向上冒泡到整行", clicked >= 1)
    }
}
