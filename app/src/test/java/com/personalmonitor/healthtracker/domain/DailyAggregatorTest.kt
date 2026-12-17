package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 按天 / 周 / 月聚合的边界测试。
 *
 * 所有时间戳都先经 [TimeUtils.toEpochMillis] 按本机时区生成，再交给聚合器，
 * 因此期望值与跑测机器的默认时区无关；分组键的字符串格式也一并锁住。
 */
class DailyAggregatorTest {
    private fun local(
        month: Int,
        day: Int,
        hour: Int = 12,
        minute: Int = 0,
        second: Int = 0,
    ): Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, month, day, hour, minute, second))

    private fun record(
        measuredAt: Long,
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
            createdAt = measuredAt,
        )

    // ---- 分组键 ----

    @Test
    fun `空输入返回空列表`() {
        DailyAggregator.Grouping.entries.forEach { grouping ->
            assertTrue(DailyAggregator.aggregate(emptyList(), grouping).isEmpty())
        }
    }

    @Test
    fun `按天键忽略同一天内的时刻`() {
        val firstSecond = local(3, 15, 0, 0, 0)
        val lastSecond = local(3, 15, 23, 59, 59)
        assertEquals(
            DailyAggregator.groupKey(firstSecond, DailyAggregator.Grouping.DAY),
            DailyAggregator.groupKey(lastSecond, DailyAggregator.Grouping.DAY),
        )
    }

    @Test
    fun `按天分组在本地午夜切换`() {
        val lastSecond = local(3, 15, 23, 59, 59)
        val firstSecond = local(3, 16, 0, 0, 0)
        assertEquals("2026-03-15", DailyAggregator.groupKey(lastSecond, DailyAggregator.Grouping.DAY))
        assertEquals("2026-03-16", DailyAggregator.groupKey(firstSecond, DailyAggregator.Grouping.DAY))
        val records = listOf(record(lastSecond, systolic = 120), record(firstSecond, systolic = 120))
        assertEquals(2, DailyAggregator.aggregate(records).size)
    }

    @Test
    fun `按周分组以周一为键并跨周切换`() {
        // 2026-03-15 是周日，2026-03-16 是下一个周一
        val sundayNight = local(3, 15, 23, 59, 59)
        val mondayStart = local(3, 16, 0, 0, 0)
        assertEquals("W2026-03-09", DailyAggregator.groupKey(sundayNight, DailyAggregator.Grouping.WEEK))
        assertEquals("W2026-03-16", DailyAggregator.groupKey(mondayStart, DailyAggregator.Grouping.WEEK))
        val records = listOf(record(sundayNight, systolic = 120), record(mondayStart, systolic = 120))
        assertEquals(2, DailyAggregator.aggregate(records, DailyAggregator.Grouping.WEEK).size)
    }

    @Test
    fun `按月分组补零并在月份边界切换`() {
        val januaryEnd = local(1, 31, 23, 59, 59)
        val februaryStart = local(2, 1, 0, 0, 0)
        assertEquals("2026-01", DailyAggregator.groupKey(januaryEnd, DailyAggregator.Grouping.MONTH))
        assertEquals("2026-02", DailyAggregator.groupKey(februaryStart, DailyAggregator.Grouping.MONTH))
        val records = listOf(record(januaryEnd, systolic = 120), record(februaryStart, systolic = 120))
        assertEquals(2, DailyAggregator.aggregate(records, DailyAggregator.Grouping.MONTH).size)
    }

    // ---- 聚合结果 ----

    @Test
    fun `默认分组是按天`() {
        val records =
            listOf(
                record(local(3, 10, 8), systolic = 120),
                record(local(3, 10, 20), systolic = 130),
                record(local(3, 11, 8), systolic = 125),
            )
        val byDefault = DailyAggregator.aggregate(records)
        assertEquals(DailyAggregator.aggregate(records, DailyAggregator.Grouping.DAY), byDefault)
        assertEquals(2, byDefault.size)
    }

    @Test
    fun `同一天的多条记录合并为一条`() {
        val records =
            listOf(
                record(local(3, 10, 8), systolic = 120),
                record(local(3, 10, 12), systolic = 130),
                record(local(3, 10, 21), systolic = 140),
            )
        assertEquals(1, DailyAggregator.aggregate(records).size)
    }

    @Test
    fun `同一周的不同天合并为一组`() {
        val records =
            listOf(
                record(local(3, 9, 8), systolic = 120),
                record(local(3, 15, 8), systolic = 125),
            )
        assertEquals(1, DailyAggregator.aggregate(records, DailyAggregator.Grouping.WEEK).size)
    }

    @Test
    fun `同一月的不同天合并为一组`() {
        val records =
            listOf(
                record(local(3, 10, 8), systolic = 120),
                record(local(3, 20, 8), systolic = 125),
            )
        assertEquals(1, DailyAggregator.aggregate(records, DailyAggregator.Grouping.MONTH).size)
    }

    @Test
    fun `聚合结果按分组键升序`() {
        val records =
            listOf(
                record(local(3, 15, 8), systolic = 130),
                record(local(3, 10, 8), systolic = 120),
                record(local(3, 12, 8), systolic = 125),
            )
        val dates = DailyAggregator.aggregate(records).map { TimeUtils.formatDate(it.measuredAt) }
        assertEquals(listOf("2026-03-10", "2026-03-12", "2026-03-15"), dates)
    }

    // ---- 代表值 ----

    @Test
    fun `代表记录取收缩压最高的一条`() {
        val normal = record(local(3, 10, 8), systolic = 120, diastolic = 80)
        val highest = record(local(3, 10, 9), systolic = 150, diastolic = 95)
        val middle = record(local(3, 10, 10), systolic = 130, diastolic = 85)
        assertEquals(highest, DailyAggregator.pickRepresentative(listOf(normal, highest, middle)))
    }

    @Test
    fun `收缩压相同时取舒张压较高者`() {
        val lower = record(local(3, 10, 8), systolic = 130, diastolic = 80)
        val higher = record(local(3, 10, 9), systolic = 130, diastolic = 95)
        val missing = record(local(3, 10, 10), systolic = 130, diastolic = null)
        assertEquals(higher, DailyAggregator.pickRepresentative(listOf(lower, missing, higher)))
    }

    @Test
    fun `收缩压与舒张压都相同时取最晚测量`() {
        val morning = record(local(3, 10, 8), systolic = 130, diastolic = 85)
        val evening = record(local(3, 10, 20), systolic = 130, diastolic = 85)
        assertEquals(evening, DailyAggregator.pickRepresentative(listOf(evening, morning)))
    }

    @Test
    fun `没有收缩压时取最晚测量`() {
        val morning = record(local(3, 10, 8), pulse = 70)
        val evening = record(local(3, 10, 20), weightKg = 60.0)
        assertEquals(evening, DailyAggregator.pickRepresentative(listOf(morning, evening)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `空列表挑选代表记录抛异常`() {
        DailyAggregator.pickRepresentative(emptyList())
    }

    @Test
    fun `聚合时按代表值规则挑选`() {
        val morning = record(local(3, 10, 8), systolic = 130, diastolic = 85)
        val evening = record(local(3, 10, 20), systolic = 145, diastolic = 95)
        assertEquals(evening, DailyAggregator.aggregate(listOf(morning, evening)).single())
    }

    // ---- 按指标保留（回归：只有体重的记录曾被代表值规则丢掉）----

    @Test
    fun `同日血压与体重分开记录时聚合结果同时保留两项`() {
        val bloodPressure = record(local(3, 10, 8), systolic = 126, diastolic = 84, pulse = 72)
        val weightOnly = record(local(3, 10, 20), weightKg = 70.2)

        val merged = DailyAggregator.aggregate(listOf(bloodPressure, weightOnly)).single()

        assertEquals(126, merged.systolic)
        assertEquals(84, merged.diastolic)
        assertEquals(72, merged.pulse)
        assertEquals(70.2, merged.weightKg!!, 1.0E-9)
    }

    @Test
    fun `同一天多条体重记录取最晚测量的一条`() {
        val morningWeight = record(local(3, 10, 7), weightKg = 70.0)
        val bloodPressure = record(local(3, 10, 8), systolic = 120, diastolic = 80)
        val eveningWeight = record(local(3, 10, 21), weightKg = 70.6)

        val merged = DailyAggregator.aggregate(listOf(morningWeight, bloodPressure, eveningWeight)).single()

        assertEquals(70.6, merged.weightKg!!, 1.0E-9)
    }

    @Test
    fun `同一天多条脉搏记录取最晚测量的一条`() {
        val morning = record(local(3, 10, 8), systolic = 120, diastolic = 80, pulse = 70)
        val evening = record(local(3, 10, 20), weightKg = 70.5, pulse = 75)

        val merged = DailyAggregator.aggregate(listOf(morning, evening)).single()

        assertEquals(75, merged.pulse)
        assertEquals(70.5, merged.weightKg!!, 1.0E-9)
    }

    @Test
    fun `只有脉搏的记录不会被聚合丢弃`() {
        val pulseOnly = record(local(3, 10, 8), pulse = 68)
        val bloodPressure = record(local(3, 11, 8), systolic = 120, diastolic = 80)

        val merged = DailyAggregator.aggregate(listOf(pulseOnly, bloodPressure))

        assertEquals(2, merged.size)
        assertEquals(68, merged.first().pulse)
    }

    @Test
    fun `按周聚合也会保留只有体重的记录`() {
        // 2026-03-09 是周一，3-15 是周日；3-16 进入下一周
        val week1BloodPressure = record(local(3, 10, 8), systolic = 126, diastolic = 84)
        val week1Weight = record(local(3, 10, 20), weightKg = 70.2)
        val week2Weight = record(local(3, 17, 8), weightKg = 70.0)

        val merged =
            DailyAggregator.aggregate(
                listOf(week1BloodPressure, week1Weight, week2Weight),
                DailyAggregator.Grouping.WEEK,
            )

        assertEquals(2, merged.size)
        assertEquals(126, merged[0].systolic)
        assertEquals(70.2, merged[0].weightKg!!, 1.0E-9)
        assertEquals(70.0, merged[1].weightKg!!, 1.0E-9)
    }

    @Test
    fun `bucketLabel 取桶归属日期，与桶内时刻无关`() {
        val sundayNight = local(3, 15, 23, 59)
        val mondayMorning = local(3, 16, 8)

        assertEquals("03-15", DailyAggregator.bucketLabel(sundayNight, DailyAggregator.Grouping.DAY))
        assertEquals("03-16", DailyAggregator.bucketLabel(mondayMorning, DailyAggregator.Grouping.DAY))
        // 按周：同一周的任意时刻都取该周周一的日期
        assertEquals("03-09", DailyAggregator.bucketLabel(sundayNight, DailyAggregator.Grouping.WEEK))
        assertEquals("03-16", DailyAggregator.bucketLabel(local(3, 17, 9), DailyAggregator.Grouping.WEEK))
        // 按月：yyyy-MM
        assertEquals("2026-03", DailyAggregator.bucketLabel(sundayNight, DailyAggregator.Grouping.MONTH))
    }
}
