package com.personalmonitor.healthtracker.ui.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.personalmonitor.healthtracker.domain.Severity
import com.personalmonitor.healthtracker.domain.VitalInsight
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 单条解读块：标题、读数、分级标签、判据、建议都要能渲染出来。
 *
 * 这块文案会直接出现在「记录详情」弹窗里，是用户判断自己数据是否异常的主要来源。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InsightBlockTest {
    @get:Rule
    val compose = createComposeRule()

    private fun insight(
        title: String = "血压",
        reading: String = "139 / 95 mmHg",
        gradeLabel: String = "1 级高血压",
        severity: Severity = Severity.WARNING,
        advices: List<String> = listOf("建议近期复查", "测量前静坐 5 分钟"),
        criteria: String = "收缩压 139 落在 120~139，取其较高者判为「1 级高血压」",
    ): VitalInsight = VitalInsight(title, reading, gradeLabel, severity, advices, criteria)

    @Test
    fun `渲染标题读数与分级`() {
        compose.setContent {
            PersonalMonitorTheme {
                InsightBlock(insight = insight())
            }
        }

        compose.onNodeWithText("血压").assertIsDisplayed()
        compose.onNodeWithText("139 / 95 mmHg").assertIsDisplayed()
        compose.onNodeWithText("1 级高血压").assertIsDisplayed()
    }

    @Test
    fun `判据带上判据前缀`() {
        compose.setContent {
            PersonalMonitorTheme {
                InsightBlock(insight = insight())
            }
        }

        compose.onNodeWithText("判据：", substring = true).assertIsDisplayed()
    }

    @Test
    fun `每条建议都被渲染`() {
        compose.setContent {
            PersonalMonitorTheme {
                InsightBlock(insight = insight())
            }
        }

        compose.onNodeWithText("建议近期复查", substring = true).assertIsDisplayed()
        compose.onNodeWithText("测量前静坐 5 分钟", substring = true).assertIsDisplayed()
    }

    @Test
    fun `判据为空时不渲染判据行`() {
        compose.setContent {
            PersonalMonitorTheme {
                InsightBlock(insight = insight(criteria = ""))
            }
        }

        compose.onNodeWithText("判据：", substring = true).assertDoesNotExist()
    }
}
