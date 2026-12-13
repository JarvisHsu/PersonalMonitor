package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import com.personalmonitor.healthtracker.domain.llm.ParsedRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * 批量导入两步流程的测试：先把 [ParsedRecord] 转成实体，再按量程规则分区。
 *
 * 注意：当前实现没有「按批大小切块」的 API —— [RecordBatchImporter.partition] 是
 * 「合法 / 非法」分区（返回 [BatchPartition]），不是分批；原先需求里的「余数批」无从测试。
 */
class RecordBatchImporterTest {
    private val at = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 6, 15, 9, 5))

    private fun record(
        measuredAt: Long = at,
        systolic: Int? = null,
        diastolic: Int? = null,
        pulse: Int? = null,
        weightKg: Double? = null,
    ): VitalsRecordEntity =
        VitalsRecordEntity(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            createdAt = 0L,
        )

    private fun parsed(
        measuredAt: Long? = at,
        systolic: Int? = null,
        diastolic: Int? = null,
        pulse: Int? = null,
        weightKg: Double? = null,
        invalidReason: String? = null,
        duplicate: Boolean = false,
    ): ParsedRecord =
        ParsedRecord(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            invalidReason = invalidReason,
            duplicate = duplicate,
        )

    // ---- partition：合法 / 非法分区 ----

    @Test
    fun `空列表分区结果为空`() {
        assertEquals(BatchPartition(emptyList(), emptyList()), RecordBatchImporter.partition(emptyList()))
    }

    @Test
    fun `合法记录全部进入 accepted`() {
        val first = record(systolic = 120, diastolic = 80)
        val second = record(measuredAt = at + 60_000L, pulse = 72)
        val result = RecordBatchImporter.partition(listOf(first, second))
        assertEquals(listOf(first, second), result.accepted)
        assertEquals(emptyList<String>(), result.rejected)
    }

    @Test
    fun `非法记录进入 rejected 并附上格式化时间`() {
        val result = RecordBatchImporter.partition(listOf(record(pulse = 500)))
        assertEquals(listOf("2026-06-15 09:05：脉搏需在 30~220 次/分之间"), result.rejected)
    }

    @Test
    fun `全空指标记录被拒绝`() {
        val result = RecordBatchImporter.partition(listOf(record()))
        assertEquals(listOf("2026-06-15 09:05：至少填写一项指标"), result.rejected)
    }

    @Test
    fun `量程越界记录在分区时被拒绝`() {
        val result = RecordBatchImporter.partition(listOf(record(systolic = 300)))
        assertEquals(listOf("2026-06-15 09:05：高压需在 60~260 mmHg 之间"), result.rejected)
    }

    @Test
    fun `混合输入按原顺序分别归类`() {
        val firstValid = record(systolic = 120, diastolic = 80)
        val invalidHigh = record(measuredAt = at + 60_000L, systolic = 300)
        val secondValid = record(measuredAt = at + 120_000L, pulse = 72)
        val invalidLow = record(measuredAt = at + 180_000L, diastolic = 20)
        val result =
            RecordBatchImporter.partition(listOf(firstValid, invalidHigh, secondValid, invalidLow))
        assertEquals(listOf(firstValid, secondValid), result.accepted)
        assertEquals(
            listOf(
                "2026-06-15 09:06：高压需在 60~260 mmHg 之间",
                "2026-06-15 09:08：低压需在 30~160 mmHg 之间",
            ),
            result.rejected,
        )
    }

    // ---- fromParsed：解析记录转实体 ----

    @Test
    fun `空解析列表返回空实体列表`() {
        assertEquals(
            emptyList<VitalsRecordEntity>(),
            RecordBatchImporter.fromParsed(emptyList(), now = 0L),
        )
    }

    @Test
    fun `合法解析记录映射为实体`() {
        val entities =
            RecordBatchImporter.fromParsed(
                listOf(parsed(systolic = 120, diastolic = 80, pulse = 72, weightKg = 60.0)),
                now = 1_700_000_000_000L,
            )
        assertEquals(
            listOf(
                VitalsRecordEntity(
                    measuredAt = at,
                    systolic = 120,
                    diastolic = 80,
                    pulse = 72,
                    weightKg = 60.0,
                    createdAt = 1_700_000_000_000L,
                ),
            ),
            entities,
        )
    }

    @Test
    fun `多条解析记录保持输入顺序`() {
        val entities =
            RecordBatchImporter.fromParsed(
                listOf(
                    parsed(systolic = 120, diastolic = 80),
                    parsed(measuredAt = at + 60_000L, pulse = 72),
                ),
                now = 0L,
            )
        assertEquals(listOf(at, at + 60_000L), entities.map { it.measuredAt })
    }

    @Test
    fun `带无效原因的解析记录被过滤`() {
        val entities =
            RecordBatchImporter.fromParsed(
                listOf(
                    parsed(systolic = 120, invalidReason = "日期时间无法识别：昨天"),
                    parsed(systolic = 130, diastolic = 80),
                ),
                now = 0L,
            )
        assertEquals(1, entities.size)
        assertEquals(130, entities.first().systolic)
    }

    @Test
    fun `标记为重复的解析记录被过滤`() {
        val entities =
            RecordBatchImporter.fromParsed(listOf(parsed(systolic = 120, duplicate = true)), now = 0L)
        assertEquals(emptyList<VitalsRecordEntity>(), entities)
    }

    @Test
    fun `缺少测量时间的解析记录被过滤`() {
        val entities =
            RecordBatchImporter.fromParsed(listOf(parsed(measuredAt = null, systolic = 120)), now = 0L)
        assertEquals(emptyList<VitalsRecordEntity>(), entities)
    }

    @Test
    fun `fromParsed 只按合法性与时间过滤 量程留给分区`() {
        val entities = RecordBatchImporter.fromParsed(listOf(parsed(systolic = 300)), now = 0L)
        assertEquals(1, entities.size)
    }
}
