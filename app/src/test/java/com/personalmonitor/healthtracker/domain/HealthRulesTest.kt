package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 血压 / 心率 / BMI 分级规则的边界测试。
 *
 * 这些阈值是写死在 [HealthRules] 里的业务规则：分级标签、严重度、以及「收缩压与舒张压取较高者」
 * 的判定方式都直接影响用户看到的解读，所以逐个边界（阈值本身与阈值 ±1）都要锁住。
 */
class HealthRulesTest {
    // ---- 收缩压 ----

    @Test
    fun `systolic 阈值逐个对齐`() {
        // 只给收缩压，避免舒张压参与「取较高者」
        assertEquals(HealthRules.BpLevel.NORMAL, HealthRules.gradeBloodPressure(119, null))
        assertEquals(HealthRules.BpLevel.HIGH_NORMAL, HealthRules.gradeBloodPressure(120, null))
        assertEquals(HealthRules.BpLevel.HIGH_NORMAL, HealthRules.gradeBloodPressure(139, null))
        assertEquals(HealthRules.BpLevel.GRADE_1, HealthRules.gradeBloodPressure(140, null))
        assertEquals(HealthRules.BpLevel.GRADE_1, HealthRules.gradeBloodPressure(159, null))
        assertEquals(HealthRules.BpLevel.GRADE_2, HealthRules.gradeBloodPressure(160, null))
        assertEquals(HealthRules.BpLevel.GRADE_2, HealthRules.gradeBloodPressure(179, null))
        assertEquals(HealthRules.BpLevel.GRADE_3, HealthRules.gradeBloodPressure(180, null))
        assertEquals(HealthRules.BpLevel.GRADE_3, HealthRules.gradeBloodPressure(240, null))
    }

    // ---- 舒张压 ----

    @Test
    fun `diastolic 阈值逐个对齐`() {
        assertEquals(HealthRules.BpLevel.NORMAL, HealthRules.gradeBloodPressure(null, 79))
        assertEquals(HealthRules.BpLevel.HIGH_NORMAL, HealthRules.gradeBloodPressure(null, 80))
        assertEquals(HealthRules.BpLevel.HIGH_NORMAL, HealthRules.gradeBloodPressure(null, 89))
        assertEquals(HealthRules.BpLevel.GRADE_1, HealthRules.gradeBloodPressure(null, 90))
        assertEquals(HealthRules.BpLevel.GRADE_1, HealthRules.gradeBloodPressure(null, 99))
        assertEquals(HealthRules.BpLevel.GRADE_2, HealthRules.gradeBloodPressure(null, 100))
        assertEquals(HealthRules.BpLevel.GRADE_2, HealthRules.gradeBloodPressure(null, 109))
        assertEquals(HealthRules.BpLevel.GRADE_3, HealthRules.gradeBloodPressure(null, 110))
        assertEquals(HealthRules.BpLevel.GRADE_3, HealthRules.gradeBloodPressure(null, 140))
    }

    // ---- 组合 ----

    @Test
    fun `两项都有时取较高的那一级`() {
        // 120/95：收缩压正常高值、舒张压 1 级 → 取 1 级
        assertEquals(HealthRules.BpLevel.GRADE_1, HealthRules.gradeBloodPressure(120, 95))
        // 170/85：收缩压 2 级、舒张压正常高值 → 取 2 级
        assertEquals(HealthRules.BpLevel.GRADE_2, HealthRules.gradeBloodPressure(170, 85))
        // 同级别时不受先后影响
        assertEquals(HealthRules.BpLevel.GRADE_1, HealthRules.gradeBloodPressure(150, 95))
    }

    @Test
    fun `两项都缺时没有分级`() {
        assertNull(HealthRules.gradeBloodPressure(null, null))
    }

    @Test
    fun `只填一项也能分级`() {
        // 只记录了舒张压，也要按舒张压给出分级
        assertEquals(HealthRules.BpLevel.GRADE_2, HealthRules.gradeBloodPressure(null, 105))
        // 只记录了收缩压，同理
        assertEquals(HealthRules.BpLevel.GRADE_2, HealthRules.gradeBloodPressure(165, null))
    }

    // ---- BMI ----

    @Test
    fun `BMI 分级边界`() {
        assertEquals(HealthRules.BmiLevel.THIN, HealthRules.gradeBmi(18.4))
        assertEquals(HealthRules.BmiLevel.NORMAL, HealthRules.gradeBmi(18.5))
        assertEquals(HealthRules.BmiLevel.NORMAL, HealthRules.gradeBmi(23.9))
        assertEquals(HealthRules.BmiLevel.OVERWEIGHT, HealthRules.gradeBmi(24.0))
        assertEquals(HealthRules.BmiLevel.OVERWEIGHT, HealthRules.gradeBmi(27.9))
        assertEquals(HealthRules.BmiLevel.OBESE, HealthRules.gradeBmi(28.0))
    }

    @Test
    fun `BMI 计算按身高平方`() {
        // 70kg / 1.75m^2 = 22.857…
        assertEquals(22.857, HealthRules.bmi(70.0, 175.0), 0.001)
    }

    // ---- 心率 ----

    @Test
    fun `心率分级边界`() {
        assertEquals(HealthRules.PulseLevel.SLOW, HealthRules.gradePulse(59))
        assertEquals(HealthRules.PulseLevel.NORMAL, HealthRules.gradePulse(60))
        assertEquals(HealthRules.PulseLevel.NORMAL, HealthRules.gradePulse(100))
        assertEquals(HealthRules.PulseLevel.FAST, HealthRules.gradePulse(101))
    }

    // ---- 数字格式化 ----

    @Test
    fun `一位小数格式化在整数时省略小数点`() {
        assertEquals("4", HealthRules.formatOneDecimal(4.0))
        assertEquals("4.3", HealthRules.formatOneDecimal(4.25))
        assertEquals("12.4", HealthRules.formatOneDecimal(12.35))
        assertEquals("22.9", HealthRules.formatOneDecimal(22.857))
    }

    // ---- 单条记录解读 ----

    @Test
    fun `空记录不产生解读`() {
        assertTrue(HealthRules.analyze(null, 175.0).isEmpty())
    }

    @Test
    fun `只有血压时只产出血压解读`() {
        val record = VitalsRecordEntity(measuredAt = 0L, systolic = 139, diastolic = 95, createdAt = 0L)
        val insights = HealthRules.analyze(record, heightCm = null)

        assertEquals(1, insights.size)
        val bp = insights.first()
        assertEquals("血压", bp.title)
        assertEquals("139 / 95 mmHg", bp.reading)
        assertEquals("1 级高血压", bp.gradeLabel)
        assertEquals(Severity.WARNING, bp.severity)
        assertTrue(bp.advices.isNotEmpty())
        assertTrue(bp.criteria.contains("取较高者"))
    }

    @Test
    fun `有身高和体重时追加 BMI 解读`() {
        val record =
            VitalsRecordEntity(
                measuredAt = 0L,
                weightKg = 70.0,
                createdAt = 0L,
            )
        val insights = HealthRules.analyze(record, heightCm = 175.0)

        assertEquals(1, insights.size)
        val weight = insights.first()
        assertEquals("体重", weight.title)
        assertEquals("70 kg · BMI 22.9", weight.reading)
        assertEquals("正常", weight.gradeLabel)
        assertEquals(Severity.NORMAL, weight.severity)
    }

    @Test
    fun `身高非法时不计算 BMI`() {
        val record = VitalsRecordEntity(measuredAt = 0L, weightKg = 70.0, createdAt = 0L)
        assertTrue(HealthRules.analyze(record, heightCm = 0.0).isEmpty())
        assertTrue(HealthRules.analyze(record, heightCm = null).isEmpty())
    }

    @Test
    fun `脉搏解读带单位`() {
        val record = VitalsRecordEntity(measuredAt = 0L, pulse = 55, createdAt = 0L)
        val insights = HealthRules.analyze(record, heightCm = null)

        assertEquals(1, insights.size)
        assertEquals("脉搏", insights.first().title)
        assertEquals("55 次/分", insights.first().reading)
        assertEquals("偏慢", insights.first().gradeLabel)
    }

    @Test
    fun `三项齐全时顺序为血压 体重 脉搏`() {
        val record =
            VitalsRecordEntity(
                measuredAt = 0L,
                systolic = 120,
                diastolic = 80,
                pulse = 72,
                weightKg = 60.0,
                createdAt = 0L,
            )
        val titles = HealthRules.analyze(record, heightCm = 170.0).map { it.title }

        assertEquals(listOf("血压", "体重", "脉搏"), titles)
    }
}
