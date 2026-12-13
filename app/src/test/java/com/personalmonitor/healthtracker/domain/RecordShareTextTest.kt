package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * 分享文本的格式测试。
 *
 * 分享文本会被直接复制到聊天窗口，标题行、分隔符、单位、缺失指标的占位符都要逐字锁住；
 * 时间戳同样用 [TimeUtils.toEpochMillis] 构造，断言与跑测机器时区无关。
 * 缺失血压的占位符是 [ReportBuilder.PLACEHOLDER]（全角破折号「—」），不是两个半角连字符。
 */
class RecordShareTextTest {
    private val morning = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 9, 5, 47))
    private val night = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 21, 30))

    private fun record(
        measuredAt: Long = morning,
        systolic: Int? = 120,
        diastolic: Int? = 80,
        pulse: Int? = null,
        weightKg: Double? = null,
        periodTag: String? = null,
    ): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            createdAt = 0L,
            periodTag = periodTag,
        )

    // ---- 单条 ----

    @Test
    fun `单条分享先时间后指标共两行`() {
        val item = record(pulse = 72, weightKg = 70.0, periodTag = "MORNING")
        assertEquals(
            "06-15 09:05（上午）\n血压 120/80 mmHg · 脉搏 72 次/分 · 体重 70 kg",
            RecordShareText.single(item),
        )
    }

    @Test
    fun `无时段标签时不输出括号`() {
        val item = record(pulse = 72)
        assertEquals("06-15 09:05\n血压 120/80 mmHg · 脉搏 72 次/分", RecordShareText.single(item))
    }

    @Test
    fun `未知时段标签被忽略`() {
        val item = record(pulse = 72, periodTag = "UNKNOWN")
        assertEquals("06-15 09:05\n血压 120/80 mmHg · 脉搏 72 次/分", RecordShareText.single(item))
    }

    @Test
    fun `时段标签按中文映射输出`() {
        val item = record(periodTag = "AFTER_LUNCH")
        assertEquals("06-15 09:05（午饭后）\n血压 120/80 mmHg", RecordShareText.single(item))
    }

    @Test
    fun `月日补零`() {
        val january = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 1, 5, 9, 5))
        assertEquals("01-05 09:05\n血压 120/80 mmHg", RecordShareText.single(record(measuredAt = january)))
    }

    @Test
    fun `全部指标为空时单条仍输出时间行`() {
        val item = record(systolic = null, diastolic = null)
        assertEquals("06-15 09:05\n（无数据）", RecordShareText.single(item))
    }

    // ---- 指标片段 ----

    @Test
    fun `缺少舒张压用破折号占位`() {
        assertEquals("血压 120/— mmHg", RecordShareText.metricsOf(record(diastolic = null)))
    }

    @Test
    fun `缺少收缩压用破折号占位`() {
        assertEquals("血压 —/80 mmHg", RecordShareText.metricsOf(record(systolic = null)))
    }

    @Test
    fun `血压全缺时不出血压段`() {
        val item = record(systolic = null, diastolic = null, pulse = 72)
        assertEquals("脉搏 72 次/分", RecordShareText.metricsOf(item))
    }

    @Test
    fun `三项齐全时用空格中点空格分隔`() {
        val item = record(pulse = 72, weightKg = 60.0)
        assertEquals(
            "血压 120/80 mmHg · 脉搏 72 次/分 · 体重 60 kg",
            RecordShareText.metricsOf(item),
        )
    }

    @Test
    fun `体重整数省略小数点`() {
        val item = record(systolic = null, diastolic = null, weightKg = 70.0)
        assertEquals("体重 70 kg", RecordShareText.metricsOf(item))
    }

    @Test
    fun `体重保留一位小数`() {
        val item = record(systolic = null, diastolic = null, weightKg = 62.3)
        assertEquals("体重 62.3 kg", RecordShareText.metricsOf(item))
    }

    @Test
    fun `全部指标为空时显示无数据`() {
        assertEquals("（无数据）", RecordShareText.metricsOf(record(systolic = null, diastolic = null)))
    }

    // ---- 按天 ----

    @Test
    fun `空列表按天分享为空串`() {
        assertEquals("", RecordShareText.day(emptyList(), "6月15日"))
    }

    @Test
    fun `单条按天分享复用单条格式`() {
        val item = record(pulse = 72)
        assertEquals(RecordShareText.single(item), RecordShareText.day(listOf(item), "6月15日"))
    }

    @Test
    fun `多条按天分享先标题后逐条`() {
        val first = record(pulse = 72)
        val second =
            record(
                measuredAt = night,
                systolic = null,
                diastolic = null,
                pulse = 66,
                periodTag = "BEFORE_SLEEP",
            )
        assertEquals(
            "6月15日 · 共 2 次\n09:05  血压 120/80 mmHg · 脉搏 72 次/分\n21:30（睡前）  脉搏 66 次/分",
            RecordShareText.day(listOf(first, second), "6月15日"),
        )
    }

    @Test
    fun `多条按天分享按测量时间升序`() {
        val early = record(pulse = 72)
        val late = record(measuredAt = night, pulse = 66)
        val lines = RecordShareText.day(listOf(late, early), "6月15日").lines()
        assertEquals("09:05  血压 120/80 mmHg · 脉搏 72 次/分", lines[1])
    }
}
