package com.personalmonitor.healthtracker.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 时间选择器的快捷档位（issue #19 第 5 项）。
 *
 * 选择器与历史分组必须用同一套词：今天 / 昨天 / 前天 / 大前天，四个档位都要能点。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeasurementTimePickerTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `快捷档位使用统一相对日期用词`() {
        compose.setContent {
            PersonalMonitorTheme {
                MeasurementTimePicker(
                    initialMillis = TimeUtils.combineDaysAgo(daysAgo = 1, hour = 9, minute = 7),
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }

        compose.onNodeWithText("今天").assertIsDisplayed()
        compose.onNodeWithText("昨天").assertIsDisplayed()
        compose.onNodeWithText("前天").assertIsDisplayed()
        compose.onNodeWithText("大前天").assertIsDisplayed()
    }

    @Test
    fun `点大前天并确定后返回三天前`() {
        var picked: Long? = null
        compose.setContent {
            PersonalMonitorTheme {
                MeasurementTimePicker(
                    initialMillis = TimeUtils.combineDaysAgo(daysAgo = 1, hour = 9, minute = 7),
                    onDismiss = {},
                    onConfirm = { picked = it },
                )
            }
        }

        compose.onNodeWithText("大前天").performClick()
        compose.onNodeWithText("确定").performClick()

        assertNotNull(picked)
        assertEquals(3, TimeUtils.daysAgoOf(picked!!))
        assertEquals("09:07", TimeUtils.formatTime(picked!!))
    }
}
