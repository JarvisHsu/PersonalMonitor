package com.personalmonitor.healthtracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 时段枚举名与数据库 periodTag 之间的映射测试。
 *
 * periodTag 以枚举 name 落库（VitalsForm / EditRecordDialog 写入 `period.name`），
 * 读取统一走 fromName / labelOf，所以 null、未知名字和大小写都必须安全地返回 null。
 */
class MeasurementPeriodTest {
    @Test
    fun `fromName 对 null 返回 null`() {
        assertNull(MeasurementPeriod.fromName(null))
    }

    @Test
    fun `fromName 对未知名字返回 null`() {
        assertNull(MeasurementPeriod.fromName("UNKNOWN"))
        assertNull(MeasurementPeriod.fromName(""))
        assertNull(MeasurementPeriod.fromName("WAKE_UP"))
        assertNull(MeasurementPeriod.fromName("睡醒"))
    }

    @Test
    fun `fromName 区分大小写`() {
        assertNull(MeasurementPeriod.fromName("wake"))
        assertEquals(MeasurementPeriod.WAKE, MeasurementPeriod.fromName("WAKE"))
    }

    @Test
    fun `fromName 能解析所有枚举名`() {
        MeasurementPeriod.entries.forEach { period ->
            assertEquals(period, MeasurementPeriod.fromName(period.name))
        }
    }

    @Test
    fun `labelOf 返回中文标签`() {
        assertEquals("睡醒", MeasurementPeriod.labelOf("WAKE"))
        assertEquals("上午", MeasurementPeriod.labelOf("MORNING"))
        assertEquals("午饭后", MeasurementPeriod.labelOf("AFTER_LUNCH"))
        assertEquals("下午", MeasurementPeriod.labelOf("AFTERNOON"))
        assertEquals("晚饭后", MeasurementPeriod.labelOf("AFTER_DINNER"))
        assertEquals("睡前", MeasurementPeriod.labelOf("BEFORE_SLEEP"))
    }

    @Test
    fun `labelOf 对 null 和未知名字返回 null`() {
        assertNull(MeasurementPeriod.labelOf(null))
        assertNull(MeasurementPeriod.labelOf("NOT_A_PERIOD"))
    }
}
