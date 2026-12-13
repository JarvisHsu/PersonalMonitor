package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.domain.llm.LlmResponseParser
import com.personalmonitor.healthtracker.domain.llm.ParseResult
import com.personalmonitor.healthtracker.domain.llm.ParsedRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * [LlmResponseParser] 的容错解析测试。
 *
 * 模型输出是不可信文本：字段名、日期格式、血压高低顺序都可能飘。这里覆盖的是
 * 「能救回来的就救，救不回来的要给出明确 invalidReason」这条链路。所有与时间有关的
 * 断言都用固定的 [now] 构造，不依赖跑测机器的当前时间。
 */
class LlmResponseParserTest {
    // ---- 正常 JSON ----

    @Test
    fun `解析标准 JSON 记录`() {
        val content =
            """
            {"records":[
              {"datetime":"2026-03-04T08:00","systolic":128,"diastolic":82,"pulse":70,"weight":70.5}
            ]}
            """.trimIndent()

        val record = recordsOf(parse(content)).single()

        assertEquals(localMillis(2026, 3, 4, 8, 0), record.measuredAt)
        assertEquals(128, record.systolic)
        assertEquals(82, record.diastolic)
        assertEquals(70, record.pulse)
        assertEquals(70.5, record.weightKg)
        assertNull(record.invalidReason)
        assertFalse(record.swappedBloodPressure)
        assertTrue(record.isValid)
    }

    @Test
    fun `兼容 markdown 代码块与前后说明文字`() {
        val content =
            """
            好的，抽取结果如下：
            ```json
            {"records":[{"datetime":"2026-03-04 08:05","systolic":120,"diastolic":80}]}
            ```
            以上共 1 条。
            """.trimIndent()

        val record = recordsOf(parse(content)).single()

        assertEquals(localMillis(2026, 3, 4, 8, 5), record.measuredAt)
        assertEquals(120, record.systolic)
        assertEquals(80, record.diastolic)
    }

    @Test
    fun `多条记录保持数组顺序`() {
        val content =
            """
            {"records":[
              {"datetime":"2026-03-04T08:00","pulse":60},
              {"datetime":"2026-03-04T09:00","pulse":61}
            ]}
            """.trimIndent()

        val records = recordsOf(parse(content))

        assertEquals(listOf(60, 61), records.map { it.pulse })
        assertEquals(localMillis(2026, 3, 4, 9, 0), records[1].measuredAt)
    }

    // ---- 字段与顶层键容错 ----

    @Test
    fun `支持 data items 顶层别名且 records 优先`() {
        val byData = """{"data":[{"datetime":"2026-03-04T08:00","pulse":66}]}"""
        assertEquals(66, recordsOf(parse(byData)).single().pulse)

        val byItems = """{"items":[{"datetime":"2026-03-04T08:00","pulse":67}]}"""
        assertEquals(67, recordsOf(parse(byItems)).single().pulse)

        val both =
            """
            {"data":[{"datetime":"2026-03-04T08:00","pulse":11}],
             "records":[{"datetime":"2026-03-04T08:00","pulse":22}]}
            """.trimIndent()
        assertEquals(22, recordsOf(parse(both)).single().pulse)
    }

    @Test
    fun `兼容中文与英文指标别名`() {
        val chinese =
            """{"records":[{"日期":"2026年3月4日 08:00","高压":130,"低压":85,"心率":72,"体重":70.5}]}"""
        val cn = recordsOf(parse(chinese)).single()
        assertEquals(localMillis(2026, 3, 4, 8, 0), cn.measuredAt)
        assertEquals(130, cn.systolic)
        assertEquals(85, cn.diastolic)
        assertEquals(72, cn.pulse)
        assertEquals(70.5, cn.weightKg)

        val english = """{"records":[{"time":"2026-03-04T08:00","sbp":126,"dbp":84,"hr":68}]}"""
        val en = recordsOf(parse(english)).single()
        assertEquals(126, en.systolic)
        assertEquals(84, en.diastolic)
        assertEquals(68, en.pulse)
    }

    @Test
    fun `日期与时刻拆成两个字段时拼装完整日期时间`() {
        // 回归：time 键曾经排在 date 键前，模型拆字段时只拿到 "08:30" 而丢掉日期
        val combined = """{"records":[{"date":"2026-03-04","time":"08:30","pulse":66}]}"""
        assertEquals(localMillis(2026, 3, 4, 8, 30), recordsOf(parse(combined)).single().measuredAt)

        // datetime 只给日期、time 给时刻，也要拼起来
        val datetimeDateOnly = """{"records":[{"datetime":"2026-03-04","time":"08:30","pulse":66}]}"""
        assertEquals(localMillis(2026, 3, 4, 8, 30), recordsOf(parse(datetimeDateOnly)).single().measuredAt)

        // 只给日期按 08:00；只给时刻用 now 当天
        val dateOnly = """{"records":[{"date":"2026-03-04","pulse":66}]}"""
        assertEquals(localMillis(2026, 3, 4, 8, 0), recordsOf(parse(dateOnly)).single().measuredAt)

        val timeOnly = """{"records":[{"time":"08:30","pulse":66}]}"""
        assertEquals(localMillis(2026, 3, 5, 8, 30), recordsOf(parse(timeOnly)).single().measuredAt)

        // time 字段本身是完整日期时间时不能拼成两个日期
        val fullInClock = """{"records":[{"datetime":"2026-03-04T08:30","time":"09:00","pulse":66}]}"""
        assertEquals(localMillis(2026, 3, 4, 8, 30), recordsOf(parse(fullInClock)).single().measuredAt)
    }

    @Test
    fun `数字字符串会去掉单位后再解析`() {
        val content =
            """
            {"records":[
              {"datetime":"2026-03-04T08:00","systolic":"128","diastolic":"82 mmHg",
               "pulse":"70次/分","weight":"70.5kg"}
            ]}
            """.trimIndent()

        val record = recordsOf(parse(content)).single()

        assertEquals(128, record.systolic)
        assertEquals(82, record.diastolic)
        assertEquals(70, record.pulse)
        assertEquals(70.5, record.weightKg)
    }

    // ---- 缺失字段 ----

    @Test
    fun `所有指标缺失时判为无效`() {
        val missing = """{"records":[{"datetime":"2026-03-04T08:00"}]}"""
        val record = recordsOf(parse(missing)).single()
        assertNull(record.systolic)
        assertNull(record.diastolic)
        assertNull(record.pulse)
        assertNull(record.weightKg)
        assertEquals("至少填写一项指标", record.invalidReason)
        assertFalse(record.isValid)
        assertEquals(localMillis(2026, 3, 4, 8, 0), record.measuredAt)

        val nulls = """{"records":[{"datetime":"2026-03-04T08:00","systolic":null,"pulse":null}]}"""
        val nullRecord = recordsOf(parse(nulls)).single()
        assertNull(nullRecord.systolic)
        assertEquals("至少填写一项指标", nullRecord.invalidReason)
    }

    @Test
    fun `缺少日期时间时判为无效`() {
        val content = """{"records":[{"systolic":120,"diastolic":80}]}"""
        val record = recordsOf(parse(content)).single()

        assertNull(record.measuredAt)
        assertEquals("缺少日期时间", record.invalidReason)
        assertFalse(record.isValid)
    }

    @Test
    fun `日期无法识别时把原始文本带进错误文案`() {
        val content = """{"records":[{"datetime":"下周","systolic":120,"diastolic":80}]}"""
        val record = recordsOf(parse(content)).single()

        assertNull(record.measuredAt)
        assertEquals("日期时间无法识别：下周", record.invalidReason)
    }

    // ---- 血压高低值纠正 ----

    @Test
    fun `77 与 129 写反时自动纠正`() {
        val content = """{"records":[{"datetime":"2026-03-04T08:00","systolic":77,"diastolic":129}]}"""
        val record = recordsOf(parse(content)).single()

        assertEquals(129, record.systolic)
        assertEquals(77, record.diastolic)
        assertTrue(record.swappedBloodPressure)
        assertNull(record.invalidReason)
        assertTrue(record.isValid)
    }

    @Test
    fun `正常顺序不改值也不标记`() {
        val content = """{"records":[{"datetime":"2026-03-04T08:00","systolic":128,"diastolic":82}]}"""
        val record = recordsOf(parse(content)).single()

        assertEquals(128, record.systolic)
        assertEquals(82, record.diastolic)
        assertFalse(record.swappedBloodPressure)
    }

    @Test
    fun `相等或交换后仍越界时不纠正`() {
        val equal = """{"records":[{"datetime":"2026-03-04T08:00","systolic":100,"diastolic":100}]}"""
        val equalRecord = recordsOf(parse(equal)).single()
        assertFalse(equalRecord.swappedBloodPressure)
        assertEquals("高压必须大于低压", equalRecord.invalidReason)

        // 20/200：交换后舒张压 20 低于下限，无法纠正，报原始收缩压越界
        val outOfRange = """{"records":[{"datetime":"2026-03-04T08:00","systolic":20,"diastolic":200}]}"""
        val outRecord = recordsOf(parse(outOfRange)).single()
        assertFalse(outRecord.swappedBloodPressure)
        assertEquals(20, outRecord.systolic)
        assertEquals(200, outRecord.diastolic)
        assertEquals("高压需在 60~260 mmHg 之间", outRecord.invalidReason)
    }

    @Test
    fun `单项越界走校验错误文案`() {
        val content = """{"records":[{"datetime":"2026-03-04T08:00","systolic":300,"diastolic":80}]}"""
        val record = recordsOf(parse(content)).single()

        assertEquals("高压需在 60~260 mmHg 之间", record.invalidReason)
        assertFalse(record.isValid)
    }

    // ---- 时间解析 ----

    @Test
    fun `带时区的 ISO 时间按绝对时刻解析`() {
        assertEquals(
            Instant.parse("2026-03-04T00:00:00Z").toEpochMilli(),
            LlmResponseParser.parseDateTime("2026-03-04T08:00:00+08:00", now),
        )
        assertEquals(
            Instant.parse("2026-03-04T08:00:00Z").toEpochMilli(),
            LlmResponseParser.parseDateTime("2026-03-04T08:00:00Z", now),
        )
    }

    @Test
    fun `本地时间格式按本地时区解析`() {
        val expected = localMillis(2026, 3, 4, 8, 5)

        assertEquals(expected, LlmResponseParser.parseDateTime("2026-03-04T08:05", now))
        assertEquals(expected, LlmResponseParser.parseDateTime("2026-03-04 08:05", now))
        assertEquals(expected, LlmResponseParser.parseDateTime("2026/03/04 08:05", now))
        assertEquals(expected, LlmResponseParser.parseDateTime("2026.03.04 08:05", now))
        assertEquals(
            localMillis(2026, 3, 4, 8, 5, 30),
            LlmResponseParser.parseDateTime("2026-03-04 08:05:30", now),
        )
    }

    @Test
    fun `只有日期时补 08 点`() {
        // 提示词规则 3：只有日期没有时刻，时刻统一填 08:00，而不是 now 的时分
        val expected = localMillis(2026, 3, 4, 8, 0)

        assertEquals(expected, LlmResponseParser.parseDateTime("2026-03-04", now))
        assertEquals(expected, LlmResponseParser.parseDateTime("20260304", now))
        assertEquals(expected, LlmResponseParser.parseDateTime("2026/03/04", now))
    }

    @Test
    fun `中文日期与短日期格式`() {
        assertEquals(localMillis(2026, 3, 4, 8, 0), LlmResponseParser.parseDateTime("3月4日 08:00", now))
        assertEquals(
            localMillis(2025, 12, 31, 22, 30),
            LlmResponseParser.parseDateTime("2025年12月31日 22:30", now),
        )
        assertEquals(localMillis(2026, 3, 4, 8, 0), LlmResponseParser.parseDateTime("3月4日", now))
        assertEquals(localMillis(2026, 3, 4, 8, 0), LlmResponseParser.parseDateTime("3/4 08:00", now))
        assertEquals(localMillis(2026, 3, 4, 8, 0), LlmResponseParser.parseDateTime("3-4", now))
    }

    @Test
    fun `相对日期与纯时刻按提示词规则换算`() {
        assertEquals(localMillis(2026, 3, 5, 8, 0), LlmResponseParser.parseDateTime("今天 08:00", now))
        assertEquals(localMillis(2026, 3, 4, 8, 0), LlmResponseParser.parseDateTime("昨天 08:00", now))
        assertEquals(localMillis(2026, 3, 3, 8, 0), LlmResponseParser.parseDateTime("前天 08:00", now))
        assertEquals(localMillis(2026, 3, 5, 8, 0), LlmResponseParser.parseDateTime("08:00", now))

        // 走到解析入口时能直接入库，不再被标成「日期时间无法识别」
        val content = """{"records":[{"datetime":"今天 08:00","systolic":120,"diastolic":80}]}"""
        val record = recordsOf(parse(content)).single()
        assertTrue(record.isValid)
        assertEquals(localMillis(2026, 3, 5, 8, 0), record.measuredAt)
    }

    // ---- 失败分支 ----

    @Test
    fun `非法输入返回 Failure`() {
        assertEquals("模型返回内容为空", failureOf(parse("")))
        assertEquals("模型返回内容为空", failureOf(parse("   \n\t ")))
        assertEquals("模型返回格式无法识别，请重试或更换模型", failureOf(parse("抱歉，这段文本我认不出来。")))
        assertEquals("模型返回格式无法识别，请重试或更换模型", failureOf(parse("""{"records":[""")))
        assertEquals("模型返回格式无法识别，请重试或更换模型", failureOf(parse("[]")))
        assertEquals("模型返回结果中没有找到记录列表", failureOf(parse("{}")))
        assertEquals("模型返回结果中没有找到记录列表", failureOf(parse("""{"records":"oops"}""")))
        assertEquals("未从文本中识别出任何记录", failureOf(parse("""{"records":[]}""")))
        assertEquals("未从文本中识别出任何记录", failureOf(parse("""{"records":[1,"x",null]}""")))
    }

    // ---- 工具 ----

    private fun parse(content: String): ParseResult = LlmResponseParser.parse(content, now)

    private fun recordsOf(result: ParseResult): List<ParsedRecord> =
        when (result) {
            is ParseResult.Success -> result.records
            is ParseResult.Failure -> throw AssertionError("期望解析成功，实际失败：${result.message}")
        }

    private fun failureOf(result: ParseResult): String =
        when (result) {
            is ParseResult.Failure -> result.message
            is ParseResult.Success -> throw AssertionError("期望解析失败，实际成功：${result.records}")
        }

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, minute, second)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private companion object {
        /** 固定「现在」：2026-03-05 10:30 本地时间。 */
        val now: Long = TimeUtils.toEpochMillis(LocalDateTime.of(2026, 3, 5, 10, 30))
    }
}
