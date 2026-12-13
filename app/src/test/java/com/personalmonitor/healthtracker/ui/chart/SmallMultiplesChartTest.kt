package com.personalmonitor.healthtracker.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 横屏全屏（`ChartFullscreenActivity`）里小多图的布局回归测试。
 *
 * 回归背景：每行固定 82dp + 标题行，4 行需要约 412dp，而手机横屏去掉顶栏后只剩约 286dp；
 * 父 Column 按顺序测量，第 4 行（体重）被压成 0 高度整列消失，第 3 行（脉搏）也被压扁。
 * 测试用固定高度的容器模拟横屏可用高度，断言四个指标行都能画出来、脉搏至少留有最小图表高度。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmallMultiplesChartTest {
    @get:Rule
    val compose = createComposeRule()

    private fun series(): List<ChartSeries> {
        val t0 = 1_700_000_000_000L // 只要求时间递增，具体日期不参与断言
        val t1 = t0 + 86_400_000L
        val t2 = t0 + 2 * 86_400_000L

        fun points(vararg values: Double) =
            values.mapIndexed { index, value ->
                ChartPoint(listOf(t0, t1, t2)[index], value)
            }
        return listOf(
            ChartSeries("高压", Color(0xFFC62828), points(118.0, 124.0, 131.0), "mmHg"),
            ChartSeries("低压", Color(0xFFEF6C00), points(78.0, 81.0, 85.0), "mmHg"),
            ChartSeries("脉搏", Color(0xFF6A1B9A), points(67.0, 72.0, 79.0), "次/分"),
            ChartSeries("体重", Color(0xFF1565C0), points(70.6, 70.3, 70.0), "kg"),
        )
    }

    private fun render(availableHeightDp: Int) {
        compose.setContent {
            PersonalMonitorTheme {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(availableHeightDp.dp),
                ) {
                    SmallMultiplesChart(
                        series = series(),
                        modifier = Modifier.fillMaxSize(),
                        rowHeight = 82,
                    )
                }
            }
        }
    }

    @Test
    fun `横屏可用高度下四个指标行都在屏幕内`() {
        render(286)

        listOf("高压", "低压", "脉搏", "体重").forEach { name ->
            compose.onNodeWithText(name).assertIsDisplayed()
        }
    }

    @Test
    fun `较矮的窗口里脉搏行不会被压成一条线`() {
        render(240)

        compose.onNodeWithTag("chart-canvas-脉搏").assertHeightIsAtLeast(24.dp)
    }
}
