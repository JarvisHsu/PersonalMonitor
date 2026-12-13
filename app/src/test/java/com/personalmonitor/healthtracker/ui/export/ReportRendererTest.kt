package com.personalmonitor.healthtracker.ui.export

import androidx.test.core.app.ApplicationProvider
import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.ReportBuilder
import com.personalmonitor.healthtracker.domain.ReportChart
import com.personalmonitor.healthtracker.domain.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * 报告图片渲染的冒烟测试。
 *
 * `ReportRenderer` 是全项目最大的 Canvas 绘制代码（表头 / 统计 / 折线 / 明细表 / 页脚），
 * 在 Windows 上没法比像素，所以这里锁住「能渲染、尺寸正确、各种输入不抛异常」这层契约——
 * 一旦绘制逻辑踩到除零、越界、空列表，导出功能就会整体不可用。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportRendererTest {
    private val startMillis = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 1, 0, 0))
    private val endMillis = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 30, 23, 59))
    private val generatedAt = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 30, 23, 59))

    private val profile = ProfileEntity(name = "张三", heightCm = 175.0)

    private fun record(
        day: Int,
        systolic: Int? = 120,
        diastolic: Int? = 80,
        pulse: Int? = 72,
        weightKg: Double? = 70.0,
    ): VitalsRecordEntity {
        val at = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, day, 8, 30))
        return VitalsRecordEntity(
            measuredAt = at,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            createdAt = at,
        )
    }

    private fun buildData(records: List<VitalsRecordEntity>) =
        ReportBuilder.build(
            profile = profile,
            records = records,
            startMillis = startMillis,
            endMillis = endMillis,
            now = generatedAt,
        )

    @Test
    fun `渲染出固定宽度且高度为正的位图`() {
        val bitmap = ReportRenderer.render(buildData(listOf(record(1), record(2))))

        assertEquals(ReportRenderer.WIDTH, bitmap.width)
        assertTrue("高度应为正数", bitmap.height > 0)
        assertEquals(ReportRenderer.WIDTH, bitmap.width)
    }

    @Test
    fun `空区间也能渲染出图片`() {
        val bitmap = ReportRenderer.render(buildData(emptyList()))

        assertEquals(ReportRenderer.WIDTH, bitmap.width)
        assertTrue(bitmap.height > 0)
    }

    @Test
    fun `只有体重或只有血压时都能渲染`() {
        val onlyWeight =
            ReportRenderer.render(
                buildData(listOf(record(1, systolic = null, diastolic = null, pulse = null))),
            )
        val onlyBp =
            ReportRenderer.render(
                buildData(listOf(record(1, systolic = 140, diastolic = 95, pulse = null, weightKg = null))),
            )

        assertEquals(ReportRenderer.WIDTH, onlyWeight.width)
        assertEquals(ReportRenderer.WIDTH, onlyBp.width)
    }

    @Test
    fun `四种图表指标都能渲染`() {
        val data = buildData(listOf(record(1), record(2), record(3)))

        for (metric in ReportChart.entries) {
            val bitmap = ReportRenderer.render(data, metric)
            assertEquals("指标 $metric 的宽度应正确", ReportRenderer.WIDTH, bitmap.width)
        }
    }

    @Test
    fun `大量记录不会超出高度上限也不会抛异常`() {
        // 20 天 × 每天 3 条 = 60 条，足以触发紧凑样式分支
        val records = (1..20).flatMap { day -> listOf(record(day), record(day), record(day)) }

        val bitmap = ReportRenderer.render(buildData(records))

        assertEquals(ReportRenderer.WIDTH, bitmap.width)
        assertTrue("高度不应超过 14000", bitmap.height <= 14_000)
    }

    @Test
    fun `应用上下文可用且不依赖网络`() {
        // 渲染是纯本地计算；这里额外确认 Robolectric 环境里 ApplicationProvider 正常
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertTrue(context.packageName.isNotEmpty())
    }
}
