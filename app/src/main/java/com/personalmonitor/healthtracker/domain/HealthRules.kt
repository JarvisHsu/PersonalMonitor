package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object HealthRules {
    const val DISCLAIMER = "以上解读由本应用按固定规则、基于你录入的数据在本地计算生成，仅供健康参考，不能替代医生的诊断与治疗。如有不适请及时就医。"

    fun bmi(
        weightKg: Double,
        heightCm: Double,
    ): Double {
        val heightM = heightCm / 100.0
        return weightKg / (heightM * heightM)
    }

    enum class BpLevel(
        val rank: Int,
        val label: String,
        val severity: Severity,
    ) {
        NORMAL(0, "正常血压", Severity.NORMAL),
        HIGH_NORMAL(1, "正常高值", Severity.ATTENTION),
        GRADE_1(2, "1 级高血压", Severity.WARNING),
        GRADE_2(3, "2 级高血压", Severity.WARNING),
        GRADE_3(4, "3 级高血压", Severity.DANGER),
    }

    private fun gradeSystolic(value: Int): BpLevel =
        when {
            value < 120 -> BpLevel.NORMAL
            value < 140 -> BpLevel.HIGH_NORMAL
            value < 160 -> BpLevel.GRADE_1
            value < 180 -> BpLevel.GRADE_2
            else -> BpLevel.GRADE_3
        }

    private fun gradeDiastolic(value: Int): BpLevel =
        when {
            value < 80 -> BpLevel.NORMAL
            value < 90 -> BpLevel.HIGH_NORMAL
            value < 100 -> BpLevel.GRADE_1
            value < 110 -> BpLevel.GRADE_2
            else -> BpLevel.GRADE_3
        }

    fun gradeBloodPressure(
        systolic: Int?,
        diastolic: Int?,
    ): BpLevel? {
        val systolicLevel = systolic?.let { gradeSystolic(it) }
        val diastolicLevel = diastolic?.let { gradeDiastolic(it) }
        if (systolicLevel == null && diastolicLevel == null) return null
        return if (systolicLevel != null && (diastolicLevel == null || systolicLevel.rank >= diastolicLevel.rank)) {
            systolicLevel
        } else {
            diastolicLevel
        }
    }

    private fun systolicBandText(value: Int): String =
        when {
            value < 120 -> "收缩压 $value 落在 <120"
            value < 140 -> "收缩压 $value 落在 120~139"
            value < 160 -> "收缩压 $value 落在 140~159"
            value < 180 -> "收缩压 $value 落在 160~179"
            else -> "收缩压 $value 落在 ≥180"
        }

    private fun diastolicBandText(value: Int): String =
        when {
            value < 80 -> "舒张压 $value 落在 <80"
            value < 90 -> "舒张压 $value 落在 80~89"
            value < 100 -> "舒张压 $value 落在 90~99"
            value < 110 -> "舒张压 $value 落在 100~109"
            else -> "舒张压 $value 落在 ≥110"
        }

    private fun bloodPressureCriteria(
        systolic: Int?,
        diastolic: Int?,
    ): String {
        val bands = ArrayList<String>()
        if (systolic != null) bands.add(systolicBandText(systolic))
        if (diastolic != null) bands.add(diastolicBandText(diastolic))
        val level = gradeBloodPressure(systolic, diastolic) ?: return ""
        return bands.joinToString("，") + "，取较高者判为「" + level.label + "」"
    }

    private fun bloodPressureAdvices(level: BpLevel): List<String> =
        when (level) {
            BpLevel.NORMAL ->
                listOf(
                    "血压处于正常范围，保持现有作息与运动习惯。",
                    "建议每周固定测量 2 至 3 次，观察长期走向。",
                )

            BpLevel.HIGH_NORMAL ->
                listOf(
                    "血压偏高但尚未达到高血压标准，属于需要关注的区间。",
                    "每日食盐摄入控制在 5 克以内，减少腌制、加工食品。",
                    "每周进行至少 150 分钟中等强度有氧运动。",
                )

            BpLevel.GRADE_1 ->
                listOf(
                    "已达到 1 级高血压范围，建议近期到心内科或全科门诊复查确认。",
                    "测量前静坐 5 分钟、避免刚运动完或情绪激动时测量。",
                    "限制饮酒、戒烟，控制体重并保证睡眠。",
                )

            BpLevel.GRADE_2 ->
                listOf(
                    "已达到 2 级高血压范围，建议尽快就医评估。",
                    "就医前请勿自行用药或停药，按医嘱执行。",
                    "连续记录一周早晚血压，就诊时提供给医生参考。",
                )

            BpLevel.GRADE_3 ->
                listOf(
                    "已达到 3 级高血压范围，属于需要尽快就医评估的水平。",
                    "若伴随剧烈头痛、胸闷、视物模糊、肢体无力，请立即就医。",
                    "避免剧烈运动与情绪激动，保持安静休息后复测。",
                )
        }

    enum class BmiLevel(
        val label: String,
        val severity: Severity,
    ) {
        THIN("偏瘦", Severity.ATTENTION),
        NORMAL("正常", Severity.NORMAL),
        OVERWEIGHT("超重", Severity.ATTENTION),
        OBESE("肥胖", Severity.WARNING),
    }

    fun gradeBmi(value: Double): BmiLevel =
        when {
            value < 18.5 -> BmiLevel.THIN
            value < 24.0 -> BmiLevel.NORMAL
            value < 28.0 -> BmiLevel.OVERWEIGHT
            else -> BmiLevel.OBESE
        }

    private fun bmiBandText(value: Double): String =
        when {
            value < 18.5 -> "<18.5（偏瘦）"
            value < 24.0 -> "18.5~23.9（正常）"
            value < 28.0 -> "24.0~27.9（超重）"
            else -> "≥28.0（肥胖）"
        }

    private fun pulseBandText(value: Int): String =
        when {
            value < 60 -> "<60（偏慢）"
            value <= 100 -> "60~100（正常）"
            else -> ">100（偏快）"
        }

    private fun bmiAdvices(level: BmiLevel): List<String> =
        when (level) {
            BmiLevel.THIN ->
                listOf(
                    "体重偏轻，注意保证优质蛋白与主食摄入。",
                    "若近期体重明显下降且无刻意减重，建议就医排查原因。",
                )

            BmiLevel.NORMAL -> listOf("体重处于健康区间，保持规律饮食与运动即可。")

            BmiLevel.OVERWEIGHT ->
                listOf(
                    "体重超出健康区间，建议控制精制碳水与油脂摄入。",
                    "每周累计 150 分钟以上中等强度运动，配合力量训练。",
                    "减重目标以每月 1 至 2 公斤为宜，避免极低热量饮食。",
                )

            BmiLevel.OBESE ->
                listOf(
                    "体重处于肥胖区间，心脑血管与代谢风险随之升高。",
                    "建议在医生或营养师指导下制定减重方案。",
                    "从每日步行 30 分钟开始建立运动习惯，逐步增加强度。",
                )
        }

    enum class PulseLevel(
        val label: String,
        val severity: Severity,
    ) {
        SLOW("偏慢", Severity.ATTENTION),
        NORMAL("正常", Severity.NORMAL),
        FAST("偏快", Severity.ATTENTION),
    }

    fun gradePulse(value: Int): PulseLevel =
        when {
            value < 60 -> PulseLevel.SLOW
            value <= 100 -> PulseLevel.NORMAL
            else -> PulseLevel.FAST
        }

    private fun pulseAdvices(level: PulseLevel): List<String> =
        when (level) {
            PulseLevel.SLOW -> listOf("静息心率偏慢。长期运动人群可属正常，若伴随乏力、头晕建议就医。")

            PulseLevel.NORMAL -> listOf("静息心率处于正常区间。")

            PulseLevel.FAST ->
                listOf(
                    "静息心率偏快，测量前请静坐 5 分钟，避免刚运动或喝咖啡后测量。",
                    "若静息状态下持续偏快，建议就医检查。",
                )
        }

    fun analyze(
        record: VitalsRecordEntity?,
        heightCm: Double?,
    ): List<VitalInsight> {
        if (record == null) return emptyList()
        val insights = ArrayList<VitalInsight>()
        val bpLevel = gradeBloodPressure(record.systolic, record.diastolic)
        if (bpLevel != null) {
            val systolic = record.systolic?.toString() ?: "--"
            val diastolic = record.diastolic?.toString() ?: "--"
            insights.add(
                VitalInsight(
                    "血压",
                    "$systolic / $diastolic mmHg",
                    bpLevel.label,
                    bpLevel.severity,
                    bloodPressureAdvices(bpLevel),
                    bloodPressureCriteria(record.systolic, record.diastolic),
                ),
            )
        }
        val weightKg = record.weightKg
        if (weightKg != null && heightCm != null && heightCm > 0.0) {
            val bmiValue = bmi(weightKg, heightCm)
            val bmiLevel = gradeBmi(bmiValue)
            val bmiText = formatOneDecimal(bmiValue)
            insights.add(
                VitalInsight(
                    "体重",
                    formatOneDecimal(weightKg) + " kg · BMI " + bmiText,
                    bmiLevel.label,
                    bmiLevel.severity,
                    bmiAdvices(bmiLevel),
                    "BMI " + bmiText + " 落在 " + bmiBandText(bmiValue),
                ),
            )
        }
        val pulse = record.pulse
        if (pulse != null) {
            val pulseLevel = gradePulse(pulse)
            insights.add(
                VitalInsight(
                    "脉搏",
                    "$pulse 次/分",
                    pulseLevel.label,
                    pulseLevel.severity,
                    pulseAdvices(pulseLevel),
                    "脉搏 $pulse 次/分 落在 " + pulseBandText(pulse),
                ),
            )
        }
        return insights
    }

    fun formatOneDecimal(value: Double): String {
        val rounded = (value * 10.0).roundToLong() / 10.0
        return if (abs(rounded - rounded.roundToLong()) < 0.05) {
            rounded.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }
}
