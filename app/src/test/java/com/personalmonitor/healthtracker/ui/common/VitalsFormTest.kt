package com.personalmonitor.healthtracker.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 体征录入表单：空值解析 + 渲染 + 「沿用上次体重」的交互。
 *
 * 这是全应用最高频的输入路径，所以既测纯解析函数，也在 Robolectric 里真实渲染一遍。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VitalsFormTest {
    @get:Rule
    val compose = createComposeRule()

    // ---- 解析 ----

    @Test
    fun `空串与空白解析成 null`() {
        assertNull(parseOptionalInt(""))
        assertNull(parseOptionalInt("   "))
        assertNull(parseOptionalDouble(""))
        assertNull(parseOptionalDouble("\t"))
    }

    @Test
    fun `合法整数与小数能解析`() {
        assertEquals(120, parseOptionalInt("120"))
        assertEquals(120, parseOptionalInt(" 120 "))
        assertEquals(70.5, parseOptionalDouble("70.5")!!, 1.0E-9)
    }

    @Test
    fun `非法文本解析成 null`() {
        assertNull(parseOptionalInt("12.5"))
        assertNull(parseOptionalInt("abc"))
        assertNull(parseOptionalDouble("abc"))
    }

    // ---- 渲染 ----

    @Test
    fun `表单展示四项指标与单位`() {
        compose.setContent {
            PersonalMonitorTheme {
                VitalsForm(
                    state =
                        VitalsFormState(
                            systolic = "120",
                            diastolic = "80",
                            pulse = "70",
                            weight = "70.5",
                            measuredAt = FIXED_TIME,
                        ),
                    onChange = {},
                    onPickTime = {},
                )
            }
        }

        compose.onNodeWithText("高压").assertIsDisplayed()
        compose.onNodeWithText("低压").assertIsDisplayed()
        compose.onNodeWithText("脉搏").assertIsDisplayed()
        compose.onNodeWithText("体重").assertIsDisplayed()
        // Material3 的 suffix 在有内容时才展示
        compose.onNodeWithText("次/分").assertIsDisplayed()
        compose.onNodeWithText("kg").assertIsDisplayed()
    }

    @Test
    fun `错误文案会显示在表单底部`() {
        compose.setContent {
            PersonalMonitorTheme {
                VitalsForm(
                    state = VitalsFormState(measuredAt = FIXED_TIME),
                    onChange = {},
                    onPickTime = {},
                    errorMessage = "高压需在 60~260 mmHg 之间",
                )
            }
        }

        compose.onNodeWithText("高压需在 60~260 mmHg 之间").assertIsDisplayed()
    }

    @Test
    fun `已有体重时不再提示沿用上次体重`() {
        compose.setContent {
            PersonalMonitorTheme {
                VitalsForm(
                    state = VitalsFormState(weight = "70", measuredAt = FIXED_TIME),
                    onChange = {},
                    onPickTime = {},
                    lastWeight = 65.0,
                )
            }
        }

        compose.onNodeWithText("沿用上次体重 65 kg", substring = true).assertDoesNotExist()
    }

    @Test
    fun `点沿用上次体重会把体重填进表单`() {
        var latest: VitalsFormState? = null
        compose.setContent {
            PersonalMonitorTheme {
                VitalsForm(
                    state = VitalsFormState(measuredAt = FIXED_TIME),
                    onChange = { latest = it },
                    onPickTime = {},
                    lastWeight = 65.0,
                )
            }
        }

        compose.onNodeWithText("沿用上次体重 65 kg").performClick()

        assertEquals("65", latest?.weight)
    }

    @Test
    fun `点测量时间会回调`() {
        var picked = false
        compose.setContent {
            PersonalMonitorTheme {
                VitalsForm(
                    state = VitalsFormState(measuredAt = FIXED_TIME),
                    onChange = {},
                    onPickTime = { picked = true },
                )
            }
        }

        // 时间是 IconButton（contentDescription = 选择测量时间），「测量时间」只是旁边的标签
        compose.onNodeWithContentDescription("选择测量时间").performClick()

        assertEquals(true, picked)
    }

    private companion object {
        /** 2026-06-15 10:30（本地时区） */
        val FIXED_TIME: Long =
            com.personalmonitor.healthtracker.domain.TimeUtils.toEpochMillis(
                java.time.LocalDateTime.of(2026, 6, 15, 10, 30),
            )
    }
}
