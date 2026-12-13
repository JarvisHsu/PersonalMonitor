package com.personalmonitor.healthtracker.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object TimeUtils {
    private val zone: ZoneId
        get() = ZoneId.systemDefault()

    private val fullFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val monthDayFormatter = DateTimeFormatter.ofPattern("MM-dd")

    fun toLocalDateTime(epochMillis: Long): LocalDateTime =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDateTime()

    fun toEpochMillis(dateTime: LocalDateTime): Long = dateTime.atZone(zone).toInstant().toEpochMilli()

    fun formatFull(epochMillis: Long): String = fullFormatter.format(toLocalDateTime(epochMillis))

    fun formatDate(epochMillis: Long): String = dateFormatter.format(toLocalDateTime(epochMillis))

    fun formatTime(epochMillis: Long): String = timeFormatter.format(toLocalDateTime(epochMillis))

    fun formatMonthDay(epochMillis: Long): String = monthDayFormatter.format(toLocalDateTime(epochMillis))

    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    /**
     * 「最近 [days] 天」窗口的起点（当天零点）。`days = 1` 就是今天零点。
     *
     * 传 0 或负数按 1 处理——否则 `days - 1` 会变成加天数，返回未来时间。
     */
    fun daysAgoStart(
        days: Long,
        now: Long = System.currentTimeMillis(),
    ): Long {
        val windowDays = days.coerceAtLeast(1L)
        val date =
            Instant
                .ofEpochMilli(now)
                .atZone(zone)
                .toLocalDate()
                .minusDays(windowDays - 1)
        return startOfDay(date)
    }

    fun now(): Long = System.currentTimeMillis()

    fun combineDaysAgo(
        daysAgo: Int,
        hour: Int,
        minute: Int,
        now: Long = System.currentTimeMillis(),
    ): Long {
        val dateTime =
            LocalDateTime.of(
                toLocalDateTime(now).toLocalDate().minusDays(daysAgo.toLong()),
                LocalTime.of(hour, minute),
            )
        return toEpochMillis(dateTime)
    }

    fun daysAgoOf(
        epochMillis: Long,
        now: Long = System.currentTimeMillis(),
    ): Int {
        val today = toLocalDateTime(now).toLocalDate()
        return ChronoUnit.DAYS.between(toLocalDateTime(epochMillis).toLocalDate(), today).toInt()
    }

    fun hourOf(epochMillis: Long): Int = toLocalDateTime(epochMillis).hour

    fun minuteOf(epochMillis: Long): Int = toLocalDateTime(epochMillis).minute
}
