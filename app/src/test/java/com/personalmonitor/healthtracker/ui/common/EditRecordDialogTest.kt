package com.personalmonitor.healthtracker.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * 「修改记录」弹窗：预填、校验、保存回传。
 *
 * 保存时要把表单值写回 `VitalsRecordEntity.copy(...)`，字段错位会静默改错数据，所以按字段断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditRecordDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixedTime = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 10, 30))

    private fun record(): VitalsRecordEntity =
        VitalsRecordEntity(
            id = 42,
            measuredAt = fixedTime,
            systolic = 120,
            diastolic = 80,
            pulse = 70,
            weightKg = 70.5,
            createdAt = fixedTime,
            periodTag = null,
        )

    @Test
    fun `弹窗标题与预填值`() {
        compose.setContent {
            PersonalMonitorTheme {
                EditRecordDialog(record = record(), onDismiss = {}, onSave = {})
            }
        }

        compose.onNodeWithText("修改记录").assertIsDisplayed()
        compose.onNodeWithText("120").assertIsDisplayed()
        compose.onNodeWithText("80").assertIsDisplayed()
        compose.onNodeWithText("70").assertIsDisplayed()
        compose.onNodeWithText("70.5").assertIsDisplayed()
    }

    @Test
    fun `取消回调 onDismiss 且不保存`() {
        var dismissed = 0
        var saved: VitalsRecordEntity? = null
        compose.setContent {
            PersonalMonitorTheme {
                EditRecordDialog(
                    record = record(),
                    onDismiss = { dismissed++ },
                    onSave = { saved = it },
                )
            }
        }

        compose.onNodeWithText("取消").performClick()

        assertEquals(1, dismissed)
        assertNull(saved)
    }

    @Test
    fun `改高压后保存会回传新值且保留 id`() {
        var saved: VitalsRecordEntity? = null
        compose.setContent {
            PersonalMonitorTheme {
                EditRecordDialog(record = record(), onDismiss = {}, onSave = { saved = it })
            }
        }

        compose.onNodeWithText("120").performTextReplacement("135")
        compose.onNodeWithText("保存").performClick()

        val result = saved
        assertEquals(42L, result?.id)
        assertEquals(135, result?.systolic)
        assertEquals(80, result?.diastolic)
        assertEquals(70, result?.pulse)
        assertEquals(70.5, result?.weightKg!!, 1.0E-9)
        assertEquals(fixedTime, result?.measuredAt)
    }

    @Test
    fun `越界值保存时报错且不回传`() {
        var saved: VitalsRecordEntity? = null
        compose.setContent {
            PersonalMonitorTheme {
                EditRecordDialog(record = record(), onDismiss = {}, onSave = { saved = it })
            }
        }

        compose.onNodeWithText("120").performTextReplacement("300")
        compose.onNodeWithText("保存").performClick()

        compose.onNodeWithText("高压需在 60~260 mmHg 之间").assertIsDisplayed()
        assertNull(saved)
    }

    @Test
    fun `清空高压后保存表示只记录低压`() {
        var saved: VitalsRecordEntity? = null
        compose.setContent {
            PersonalMonitorTheme {
                EditRecordDialog(record = record(), onDismiss = {}, onSave = { saved = it })
            }
        }

        compose.onNodeWithText("120").performTextReplacement("")
        compose.onNodeWithText("保存").performClick()

        assertEquals(null, saved?.systolic)
        assertEquals(80, saved?.diastolic)
    }
}
