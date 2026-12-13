package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 导入判重规则测试。
 *
 * 判重键是「测量时间 + 4 项指标」拼成的字符串，`id`、`createdAt`、`periodTag` 都不参与。
 * 用例同时锁住 `duplicatesSkipped` 计数与 [RecordDeduplicator.Result] 的结构。
 */
class RecordDeduplicatorTest {
    private fun record(
        measuredAt: Long = 1_000L,
        systolic: Int? = 120,
        diastolic: Int? = 80,
        pulse: Int? = null,
        weightKg: Double? = null,
        id: Long = 0L,
        createdAt: Long = 0L,
        periodTag: String? = null,
    ): VitalsRecordEntity =
        VitalsRecordEntity(
            id = id,
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            createdAt = createdAt,
            periodTag = periodTag,
        )

    private fun dedupe(
        existing: List<VitalsRecordEntity>,
        incoming: List<VitalsRecordEntity>,
    ): RecordDeduplicator.Result = RecordDeduplicator.dedupe(existing, incoming)

    @Test
    fun `完全相同的记录被判重`() {
        val result = dedupe(listOf(record()), listOf(record()))
        assertEquals(emptyList<VitalsRecordEntity>(), result.unique)
        assertEquals(1, result.duplicatesSkipped)
    }

    @Test
    fun `更换 id 与 createdAt 仍按同一记录判重`() {
        val result =
            dedupe(
                existing = listOf(record(id = 1L, createdAt = 10L)),
                incoming = listOf(record(id = 2L, createdAt = 20L)),
            )
        assertEquals(emptyList<VitalsRecordEntity>(), result.unique)
        assertEquals(1, result.duplicatesSkipped)
    }

    @Test
    fun `测量时间不同不判重`() {
        val result = dedupe(listOf(record(measuredAt = 1_000L)), listOf(record(measuredAt = 2_000L)))
        assertEquals(1, result.unique.size)
        assertEquals(0, result.duplicatesSkipped)
    }

    @Test
    fun `收缩压不同不判重`() {
        val result = dedupe(listOf(record(systolic = 120)), listOf(record(systolic = 130)))
        assertEquals(1, result.unique.size)
        assertEquals(0, result.duplicatesSkipped)
    }

    @Test
    fun `舒张压不同不判重`() {
        val result = dedupe(listOf(record(diastolic = 80)), listOf(record(diastolic = 90)))
        assertEquals(1, result.unique.size)
        assertEquals(0, result.duplicatesSkipped)
    }

    @Test
    fun `脉搏不同不判重`() {
        val result = dedupe(listOf(record(pulse = null)), listOf(record(pulse = 72)))
        assertEquals(1, result.unique.size)
        assertEquals(0, result.duplicatesSkipped)
    }

    @Test
    fun `体重不同不判重`() {
        val result = dedupe(listOf(record(weightKg = 60.0)), listOf(record(weightKg = 61.0)))
        assertEquals(1, result.unique.size)
        assertEquals(0, result.duplicatesSkipped)
    }

    @Test
    fun `时段标签不参与判重`() {
        val result = dedupe(listOf(record(periodTag = null)), listOf(record(periodTag = "MORNING")))
        assertEquals(emptyList<VitalsRecordEntity>(), result.unique)
        assertEquals(1, result.duplicatesSkipped)
    }

    @Test
    fun `existing 为空时全部保留并保持顺序`() {
        val first = record(measuredAt = 1_000L)
        val second = record(measuredAt = 2_000L)
        val result = dedupe(emptyList(), listOf(first, second))
        assertEquals(listOf(first, second), result.unique)
        assertEquals(0, result.duplicatesSkipped)
    }

    @Test
    fun `incoming 为空时不产出记录`() {
        val result = dedupe(listOf(record()), emptyList())
        assertEquals(RecordDeduplicator.Result(emptyList(), 0), result)
    }

    @Test
    fun `两个列表都为空时结果为空`() {
        assertEquals(RecordDeduplicator.Result(emptyList(), 0), dedupe(emptyList(), emptyList()))
    }

    @Test
    fun `incoming 内部重复只保留第一条`() {
        val first = record(id = 1L)
        val second = record(id = 2L)
        val result = dedupe(emptyList(), listOf(first, second))
        assertEquals(listOf(first), result.unique)
        assertEquals(1, result.duplicatesSkipped)
    }

    @Test
    fun `existing 内部的重复不重复计数`() {
        val result = dedupe(listOf(record(), record()), listOf(record(measuredAt = 2_000L)))
        assertEquals(1, result.unique.size)
        assertEquals(0, result.duplicatesSkipped)
    }

    @Test
    fun `多条混合时跳过数正确`() {
        val result =
            dedupe(
                existing = listOf(record()),
                incoming = listOf(record(), record(measuredAt = 2_000L), record(measuredAt = 2_000L)),
            )
        assertEquals(1, result.unique.size)
        assertEquals(2, result.duplicatesSkipped)
    }

    @Test
    fun `identityKey 用竖线拼接五个字段`() {
        assertEquals(
            "1000|120|80|72|60.0",
            RecordDeduplicator.identityKey(record(pulse = 72, weightKg = 60.0)),
        )
    }

    @Test
    fun `keyOf 对空值输出 null 字面量`() {
        assertEquals("null|null|null|null|null", RecordDeduplicator.keyOf(null, null, null, null, null))
    }

    @Test
    fun `时间相同且指标全空时判为重复`() {
        val empty = record(systolic = null, diastolic = null)
        val result = dedupe(listOf(empty), listOf(empty))
        assertEquals(emptyList<VitalsRecordEntity>(), result.unique)
        assertEquals(1, result.duplicatesSkipped)
    }
}
