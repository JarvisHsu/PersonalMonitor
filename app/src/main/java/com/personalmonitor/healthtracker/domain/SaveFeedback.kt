package com.personalmonitor.healthtracker.domain

/**
 * 保存成功后的轻提示文案。
 *
 * 当天保存只写时刻（`已保存 21:00 · 体重 72.5`）；补录到别的日期时带上月-日
 * （`已保存 12-12 21:00 · 体重 72.5`），否则用户会误以为记录落到了今天。
 */
object SaveFeedback {
    fun message(
        measuredAt: Long,
        now: Long,
        summary: String,
    ): String {
        val stamp =
            if (TimeUtils.daysAgoOf(measuredAt, now) == 0) {
                TimeUtils.formatTime(measuredAt)
            } else {
                TimeUtils.formatMonthDay(measuredAt) + " " + TimeUtils.formatTime(measuredAt)
            }
        return "已保存 " + stamp + " · " + summary
    }
}
