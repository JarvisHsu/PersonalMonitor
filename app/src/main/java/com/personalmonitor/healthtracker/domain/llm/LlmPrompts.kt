package com.personalmonitor.healthtracker.domain.llm

import com.personalmonitor.healthtracker.domain.TimeUtils
import java.time.format.TextStyle
import java.util.Locale

object LlmPrompts {
    @Suppress("ktlint:standard:max-line-length")
    const val EXTRACT_SYSTEM = "你是一个数据抽取器，只做一件事：把用户提供的身体指标文本抽取成结构化 JSON。\n规则：\n1. 只输出 JSON，不要输出任何解释文字、不要使用 markdown 代码块。\n2. 输出格式严格为：{\"records\":[{\"datetime\":\"YYYY-MM-DDTHH:mm\",\"systolic\":整数或null,\"diastolic\":整数或null,\"pulse\":整数或null,\"weight\":数字或null}]}\n3. datetime 使用 24 小时制。若原文只有日期没有时刻，时刻填 08:00；若只有时刻没有日期，日期用下面给出的当前日期。\n4. 原文中不存在的指标一律填 null，绝不允许猜测或编造数值。\n5. 血压的医学标准写法是\"收缩压/舒张压\"（高压在前），例如 138/88 中 138 是 systolic（高压）、88 是 diastolic（低压）。\n6. 但用户可能把顺序写反，例如 77/129。务必按生理规律判断：收缩压必然大于舒张压，因此 77/129 应输出 systolic=129、diastolic=77，绝不能输出 systolic=77。\n7. 单位：血压 mmHg，脉搏 次/分，体重 kg。原文给出其他单位时先换算。\n8. 无法识别为一条记录的内容直接忽略，不要编造。\n9. 文本中的\"今天\"\"昨天\"\"前天\"\"昨天早上\"等相对时间，必须基于用户给出的当前时间计算年份与日期，绝不允许使用其他年份。\n10. \"睡醒\"\"早上\"按 07:00-08:00 估，\"上午\"按 10:00，\"午饭后\"按 13:00，\"下午\"按 15:00，\"晚饭后\"按 19:00，\"睡前\"按 22:00。"

    fun buildUserMessage(
        rawText: String,
        now: Long = System.currentTimeMillis(),
        quickFill: Boolean = false,
    ): String {
        val nowText =
            TimeUtils.formatFull(now) + " (" +
                TimeUtils.toLocalDateTime(now).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.CHINA) + ")"

        @Suppress("ktlint:standard:max-line-length")
        val quickFillHint = if (quickFill) "\n\n注意：这是一次刚刚完成的测量。如果原文没有明确给出日期或时刻，datetime 必须直接使用上面的当前时间（精确到分钟），不要填 08:00，也不要填成别的日期。" else ""
        return "当前时间：" + nowText + quickFillHint + "\n\n请抽取以下文本中的记录：\n" + rawText
    }
}
