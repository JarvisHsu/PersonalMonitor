package com.personalmonitor.healthtracker.domain

/**
 * 全项目统一的相对日期用词：今天 / 昨天 / 前天 / 大前天 / N 天前。
 *
 * 为什么不用「N 天前」统一全部：0 天、1 天写成「0 天前」「1 天前」不符合中文口语；
 * 而「前天 / 大前天」本来就是这两天最自然的说法。issue #19 第 5 项之前，
 * 历史分组写「2 天前」、时间选择器写「前天」，两处对不上；现在都从这里取词。
 */
object RelativeDayLabel {
    /** 超过这个天数就不再写相对日期，直接给具体日期，避免「237 天前」这类难以换算的说法。 */
    const val ABSOLUTE_AFTER_DAYS = 31

    /** 只给「今天 / 昨天 / 前天 / 大前天 / N 天前」，不带具体时刻。 */
    fun dayLabel(daysAgo: Int): String =
        when {
            daysAgo <= 0 -> "今天"
            daysAgo == 1 -> "昨天"
            daysAgo == 2 -> "前天"
            daysAgo == 3 -> "大前天"
            else -> "$daysAgo 天前"
        }

    /** 列表分组标题：相对日期；超过 [ABSOLUTE_AFTER_DAYS] 天退化成具体日期。 */
    fun dateLabel(
        epochMillis: Long,
        now: Long = System.currentTimeMillis(),
    ): String {
        val daysAgo = TimeUtils.daysAgoOf(epochMillis, now)
        return if (daysAgo < 0 || daysAgo >= ABSOLUTE_AFTER_DAYS) {
            TimeUtils.formatDate(epochMillis)
        } else {
            dayLabel(daysAgo)
        }
    }

    /** 记录时间标签：相对日期 + 时刻，格式与旧版 compactDate 保持一致。 */
    fun dateTimeLabel(
        epochMillis: Long,
        now: Long = System.currentTimeMillis(),
    ): String {
        val daysAgo = TimeUtils.daysAgoOf(epochMillis, now)
        return if (daysAgo < 0 || daysAgo >= ABSOLUTE_AFTER_DAYS) {
            TimeUtils.formatFull(epochMillis)
        } else {
            dayLabel(daysAgo) + " " + TimeUtils.formatTime(epochMillis)
        }
    }
}
