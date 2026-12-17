package com.personalmonitor.healthtracker.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.personalmonitor.healthtracker.ui.theme.PersonalMonitorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 横屏全屏（`ChartFullscreenActivity`）里小多图的布局回归测试。
 *
 * 回归背景：4 个子图按可用高度均分后每行绘图带只剩约 20dp，折线被压平。
 * 现在每个子图固定 120dp 绘图带、整块纵向滚动；横屏一屏看不到 4 行是预期的，
 * 关键验收是「每行绘图带 ≥ 100dp」和「能滚到最后一行」。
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

    /** 用固定 286dp 容器模拟手机横屏去掉顶栏后的可用高度。 */
    private fun render(availableHeightDp: Int = 286) {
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
                        rowHeight = 120,
                    )
                }
            }
        }
    }

    @Test
    fun `全屏行高常量不低于 100dp 验收线`() {
        // 纯常量断言，不依赖渲染：布局参数一旦被调回旧的均分逻辑这里先红。
        assertTrue(FULLSCREEN_CHART_ROW_HEIGHT_DP >= 100)
    }

    @Test
    fun `每个子图绘图带高度至少 100dp`() {
        render()

        compose.onNodeWithTag("chart-canvas-高压").assertHeightIsAtLeast(100.dp)
        compose.onNodeWithTag("chart-canvas-脉搏").assertHeightIsAtLeast(100.dp)
    }

    @Test
    fun `容器可纵向滚动并能滚到最后一个子图`() {
        render()

        compose.onNodeWithTag("chart-scroll").assert(hasScrollAction())
        compose.onNodeWithTag("chart-canvas-体重").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("chart-canvas-体重").assertHeightIsAtLeast(100.dp)
        // 时间轴固定在底部：滚到最后一个子图后仍可见
        compose.onNodeWithTag("chart-axis").assertIsDisplayed()
    }

    @Test
    fun `滚到底部后第一个子图移出视口`() {
        render()

        compose.onNodeWithTag("chart-canvas-高压").assertIsDisplayed()
        compose.onNodeWithTag("chart-canvas-体重").performScrollTo()
        compose.onNodeWithTag("chart-canvas-高压").assertIsNotDisplayed()
    }

    @Test
    fun `30 天时间轴在横屏宽度下显示 12 个日期且互不重叠`() {
        val times = (0 until 30).map { 1_700_000_000_000L + it * 86_400_000L }
        val placements =
            planSmallMultipleTimeAxis(
                times = times,
                labelWidths = List(30) { 42f },
                plotWidth = 2400f,
                minGap = 8f,
            )

        assertEquals(12, placements.size)
        assertTrue(placements.first().left >= 0f)
        assertTrue(placements.last().right <= 2400f)
        placements.zipWithNext().forEach { (left, right) ->
            assertTrue("axis labels overlap: ${left.right} -> ${right.left}", right.left >= left.right + 8f)
        }
    }

    @Test
    fun `7 天时间轴每个日期都显示`() {
        val times = (0 until 7).map { 1_700_000_000_000L + it * 86_400_000L }
        val placements =
            planSmallMultipleTimeAxis(
                times = times,
                labelWidths = List(7) { 42f },
                plotWidth = 2400f,
                minGap = 8f,
            )

        assertEquals(7, placements.size)
    }
}
