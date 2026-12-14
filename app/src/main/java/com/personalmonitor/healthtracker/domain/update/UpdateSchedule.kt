package com.personalmonitor.healthtracker.domain.update

/** 启动时自动检查更新的节流规则：每天最多一次。 */
object UpdateSchedule {
    const val CHECK_INTERVAL_MILLIS: Long = 24L * 60 * 60 * 1000

    /**
     * 是否到了可以自动检查的时间。
     *
     * 从未检查过（0）→ 检查；距上次不足 24 小时 → 跳过；设备时间被往回调过
     * （`now < lastCheckAt`）→ 也允许检查一次，避免永远被一个未来时间戳卡住。
     */
    fun isCheckDue(
        lastCheckAt: Long,
        now: Long,
    ): Boolean {
        if (lastCheckAt <= 0L) return true
        val elapsed = now - lastCheckAt
        return elapsed < 0L || elapsed >= CHECK_INTERVAL_MILLIS
    }
}
