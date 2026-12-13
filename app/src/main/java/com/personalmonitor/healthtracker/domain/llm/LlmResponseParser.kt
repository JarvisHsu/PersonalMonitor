package com.personalmonitor.healthtracker.domain.llm

import com.personalmonitor.healthtracker.domain.TimeUtils
import com.personalmonitor.healthtracker.domain.VitalsValidator
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/**
 * 模型返回的一条指标记录。`invalidReason` 非空或 `duplicate` 为真时不可直接入库。
 */
data class ParsedRecord(
    val measuredAt: Long?,
    val systolic: Int?,
    val diastolic: Int?,
    val pulse: Int?,
    val weightKg: Double?,
    val invalidReason: String? = null,
    val swappedBloodPressure: Boolean = false,
    val duplicate: Boolean = false,
) {
    val isValid: Boolean
        get() = invalidReason == null && !duplicate
}

sealed interface ParseResult {
    data class Success(
        val records: List<ParsedRecord>,
    ) : ParseResult

    data class Failure(
        val message: String,
    ) : ParseResult
}

/**
 * 把模型返回的 JSON/文本解析成 [ParsedRecord]，对字段名与日期格式做容错。
 */
object LlmResponseParser {
    private val RECORD_ARRAY_KEYS = listOf("records", "data", "items", "list", "result")

    private val SYSTOLIC_KEYS = listOf("systolic", "sbp", "high", "高压", "收缩压")

    private val DIASTOLIC_KEYS = listOf("diastolic", "dbp", "low", "低压", "舒张压")

    private val PULSE_KEYS = listOf("pulse", "heartRate", "heart_rate", "hr", "脉搏", "心率")

    private val WEIGHT_KEYS = listOf("weight", "weightKg", "weight_kg", "体重", "kg")

    /** 可能同时携带日期与时刻的字段。 */
    private val DATETIME_KEYS = listOf("datetime", "measuredAt", "measured_at")

    /** 只携带日期（或完整日期时间）的字段。 */
    private val DATE_KEYS = listOf("date", "日期")

    /** 只携带时刻（或完整日期时间）的字段。 */
    private val CLOCK_KEYS = listOf("time", "时间")

    // 用 uuuu 而不是 yyyy：`withResolverStyle(STRICT)` 下 yyyy 需要额外的纪元字段。
    private val DATE_TIME_FORMATS =
        listOf(
            "uuuu-MM-dd'T'HH:mm:ss",
            "uuuu-MM-dd'T'HH:mm",
            "uuuu-MM-dd HH:mm:ss",
            "uuuu-MM-dd HH:mm",
            "uuuu/MM/dd HH:mm:ss",
            "uuuu/MM/dd HH:mm",
            "uuuu.MM.dd HH:mm",
            "uuuu-MM-dd",
            "uuuu/MM/dd",
            "uuuu.MM.dd",
            "uuuuMMdd",
        )

    /** 规则 3：只有日期没有时刻时统一补 08:00。 */
    private val DEFAULT_TIME = LocalTime.of(8, 0)

    /** 带年份的完整日期：2026-03-04、2026/3/4、2026.3.4、2026年3月4日。 */
    private val FULL_DATE = Regex("(\\d{4})\\s*[-/.年]\\s*(\\d{1,2})\\s*[-/.月]\\s*(\\d{1,2})\\s*[日号]?")

    /** 不带年份的中文日期：3月4日、3月4。 */
    private val MONTH_DAY = Regex("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]?")

    /** 短日期：3-4、03/04。 */
    private val SHORT_DATE = Regex("(?<!\\d)(\\d{1,2})\\s*[-/]\\s*(\\d{1,2})")

    /** 紧凑日期：20260304。 */
    private val COMPACT_DATE = Regex("(?<!\\d)(\\d{4})(\\d{2})(\\d{2})(?!\\d)")

    /** 规则 9 的相对日期词；「大前天」必须排在「前天」前面。 */
    private val RELATIVE_DATE = Regex("大前天|前天|昨天|昨日|今天|今日")

    /**
     * 规则 10 的时段映射。列表顺序有意义：长词要排在它的前缀词前面（如「午饭后」先于「午饭」）。
     * 「睡醒」「早上」提示词只给了 07:00-08:00 的区间，这里拆成 07:00 与 08:00。
     * 「晚上」提示词未单列，取晚饭后 19:00 与睡前 22:00 之间的 20:00，给「昨天晚上」这类说法兜底。
     */
    private val PERIOD_TIMES =
        listOf(
            "睡醒" to LocalTime.of(7, 0),
            "刚醒" to LocalTime.of(7, 0),
            "早上" to LocalTime.of(8, 0),
            "早晨" to LocalTime.of(8, 0),
            "清晨" to LocalTime.of(8, 0),
            "上午" to LocalTime.of(10, 0),
            "中午" to LocalTime.of(12, 0),
            "午饭后" to LocalTime.of(13, 0),
            "午饭" to LocalTime.of(13, 0),
            "下午" to LocalTime.of(15, 0),
            "傍晚" to LocalTime.of(18, 0),
            "晚饭后" to LocalTime.of(19, 0),
            "晚上" to LocalTime.of(20, 0),
            "睡前" to LocalTime.of(22, 0),
        )

    /** 显式时刻：08:30、8：30。 */
    private val CLOCK_COLON = Regex("(?<!\\d)(\\d{1,2})\\s*[:：]\\s*(\\d{1,2})(?!\\d)")

    /** 显式时刻：8点30分、8点半、8点、3 点。 */
    private val CLOCK_DIAN = Regex("(?<!\\d)(\\d{1,2})\\s*[点时](?:\\s*(半)|\\s*(\\d{1,2})\\s*分?)?")

    fun parse(
        content: String,
        now: Long = System.currentTimeMillis(),
    ): ParseResult {
        if (content.isBlank()) {
            return ParseResult.Failure("模型返回内容为空")
        }
        val jsonText =
            extractJsonObject(content)
                ?: return ParseResult.Failure("模型返回格式无法识别，请重试或更换模型")
        val root =
            runCatching { JSONObject(jsonText) }.getOrNull()
                ?: return ParseResult.Failure("模型返回格式无法识别，请重试或更换模型")
        val array =
            findRecordArray(root)
                ?: return ParseResult.Failure("模型返回结果中没有找到记录列表")
        val records = ArrayList<ParsedRecord>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item != null) {
                records.add(parseItem(item, now))
            }
        }
        if (records.isEmpty()) {
            return ParseResult.Failure("未从文本中识别出任何记录")
        }
        return ParseResult.Success(records)
    }

    private fun extractJsonObject(content: String): String? {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) {
            return null
        }
        return content.substring(start, end + 1)
    }

    private fun findRecordArray(root: JSONObject): JSONArray? {
        for (key in RECORD_ARRAY_KEYS) {
            val value = root.opt(key)
            if (value is JSONArray) {
                return value
            }
        }
        return null
    }

    private fun parseItem(
        item: JSONObject,
        now: Long,
    ): ParsedRecord {
        val rawTime = resolveDateTimeText(item)
        val measuredAt = parseDateTime(rawTime, now)
        val systolicRaw = numberFrom(item, SYSTOLIC_KEYS)?.let { Math.round(it).toInt() }
        val diastolicRaw = numberFrom(item, DIASTOLIC_KEYS)?.let { Math.round(it).toInt() }
        val pulse = numberFrom(item, PULSE_KEYS)?.let { Math.round(it).toInt() }
        val weightKg = numberFrom(item, WEIGHT_KEYS)
        val swapped =
            systolicRaw != null &&
                diastolicRaw != null &&
                systolicRaw < diastolicRaw &&
                VitalsValidator.validate(diastolicRaw, systolicRaw, pulse, weightKg) is VitalsValidator.Result.Ok
        val systolic = if (swapped) diastolicRaw else systolicRaw
        val diastolic = if (swapped) systolicRaw else diastolicRaw
        val invalidReason =
            when {
                rawTime.isNullOrBlank() -> {
                    "缺少日期时间"
                }

                measuredAt == null -> {
                    "日期时间无法识别：$rawTime"
                }

                else -> {
                    when (val result = VitalsValidator.validate(systolic, diastolic, pulse, weightKg)) {
                        is VitalsValidator.Result.Error -> result.message
                        is VitalsValidator.Result.Ok -> null
                    }
                }
            }
        return ParsedRecord(
            measuredAt = measuredAt,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            weightKg = weightKg,
            invalidReason = invalidReason,
            swappedBloodPressure = swapped,
        )
    }

    /**
     * 模型可能把日期与时刻拆成 `date` / `time` 两个字段。旧实现按固定键顺序只取第一个非空值，
     * `time` 排在 `date` 前时会只拿到 "08:30" 而丢掉日期；这里改成显式拼装。
     */
    private fun resolveDateTimeText(item: JSONObject): String? {
        val dateText = firstText(item, DATETIME_KEYS) ?: firstText(item, DATE_KEYS)
        val clockText = firstText(item, CLOCK_KEYS)
        if (dateText == null) {
            return clockText
        }
        if (clockText == null) {
            return dateText
        }
        val combined =
            when {
                hasClock(dateText) -> dateText
                hasDate(clockText) -> clockText
                else -> "$dateText $clockText"
            }
        return combined
    }

    private fun firstText(
        item: JSONObject,
        keys: List<String>,
    ): String? {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) {
                continue
            }
            val value = item.optString(key).trim()
            if (value.isNotEmpty()) {
                return value
            }
        }
        return null
    }

    private fun hasDate(text: String): Boolean =
        RELATIVE_DATE.containsMatchIn(text) ||
            FULL_DATE.containsMatchIn(text) ||
            MONTH_DAY.containsMatchIn(text) ||
            COMPACT_DATE.containsMatchIn(text) ||
            SHORT_DATE.containsMatchIn(text)

    private fun hasClock(text: String): Boolean = CLOCK_COLON.containsMatchIn(text) || CLOCK_DIAN.containsMatchIn(text)

    private fun numberFrom(
        item: JSONObject,
        keys: List<String>,
    ): Double? {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) {
                continue
            }
            val raw = item.opt(key)
            val value =
                when (raw) {
                    is Number -> raw.toDouble()
                    is String -> raw.trim().filter { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull()
                    else -> null
                }
            if (value != null && !value.isNaN()) {
                return value
            }
        }
        return null
    }

    fun parseDateTime(
        raw: String?,
        now: Long,
    ): Long? {
        if (raw.isNullOrBlank()) {
            return null
        }
        val text = raw.trim()
        val current = TimeUtils.toLocalDateTime(now)
        runCatching { OffsetDateTime.parse(text) }.getOrNull()?.let { return it.toInstant().toEpochMilli() }
        runCatching { Instant.parse(text) }.getOrNull()?.let { return it.toEpochMilli() }
        for (pattern in DATE_TIME_FORMATS) {
            // STRICT：2 月 30 日这类不存在的日期必须返回 null，而不是被 SMART 模式滚动到 2 月 28 日
            val formatter = DateTimeFormatter.ofPattern(pattern).withResolverStyle(ResolverStyle.STRICT)
            runCatching { LocalDateTime.parse(text, formatter) }.getOrNull()?.let {
                return TimeUtils.toEpochMillis(it)
            }
            runCatching { LocalDate.parse(text, formatter) }.getOrNull()?.let { date ->
                return TimeUtils.toEpochMillis(LocalDateTime.of(date, DEFAULT_TIME))
            }
        }
        return parseFlexibleDateTime(text, current)
    }

    /**
     * 绝对格式认不出时的兜底：相对日期（规则 9）、中文/短日期、纯时刻，以及时段词估算（规则 10）。
     *
     * 日期取文本里第一个能认出来的日期，认不出才落到 [current] 的当天；时刻优先用显式时分，
     * 其次用时段默认值，都没有时补 [DEFAULT_TIME]。日期或时刻非法时返回 null，不抛异常。
     */
    private fun parseFlexibleDateTime(
        text: String,
        current: LocalDateTime,
    ): Long? {
        val today = current.toLocalDate()
        val relative = RELATIVE_DATE.find(text)
        val full = FULL_DATE.find(text)
        val monthDay = MONTH_DAY.find(text)
        val compact = COMPACT_DATE.find(text)
        val short = SHORT_DATE.find(text)
        val dateMatched = relative != null || full != null || monthDay != null || compact != null || short != null
        val explicit = explicitClockOf(text)
        val period = PERIOD_TIMES.firstOrNull { (word, _) -> text.contains(word) }?.second
        if (!dateMatched && explicit == null && period == null) {
            return null
        }
        val date =
            when {
                relative != null -> today.minusDays(relativeDaysAgo(relative.value))
                full != null -> dateOrNull(full.groupValues[1], full.groupValues[2], full.groupValues[3])
                monthDay != null -> dateOrNull(today.year, monthDay.groupValues[1], monthDay.groupValues[2])
                compact != null -> dateOrNull(compact.groupValues[1], compact.groupValues[2], compact.groupValues[3])
                short != null -> dateOrNull(today.year, short.groupValues[1], short.groupValues[2])
                else -> today
            }
        if (date == null) {
            return null
        }
        val time =
            when {
                explicit != null -> timeOrNull(explicit, period)
                period != null -> period
                else -> DEFAULT_TIME
            }
        if (time == null) {
            return null
        }
        return runCatching { TimeUtils.toEpochMillis(LocalDateTime.of(date, time)) }.getOrNull()
    }

    /** 规则 9：今天 = 0 天前，昨天 = 1 天前，前天 = 2 天前，大前天 = 3 天前。 */
    private fun relativeDaysAgo(word: String): Long =
        when (word) {
            "大前天" -> 3L
            "前天" -> 2L
            "昨天", "昨日" -> 1L
            else -> 0L
        }

    private fun dateOrNull(
        year: Int,
        monthText: String,
        dayText: String,
    ): LocalDate? {
        val month = monthText.toIntOrNull() ?: return null
        val day = dayText.toIntOrNull() ?: return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    private fun dateOrNull(
        yearText: String,
        monthText: String,
        dayText: String,
    ): LocalDate? {
        val year = yearText.toIntOrNull() ?: return null
        return dateOrNull(year, monthText, dayText)
    }

    private fun explicitClockOf(text: String): Clock? {
        CLOCK_COLON.find(text)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].toIntOrNull() ?: return null
            return Clock(hour, minute)
        }
        CLOCK_DIAN.find(text)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute =
                when {
                    match.groupValues[2].isNotEmpty() -> 30
                    match.groupValues[3].isNotEmpty() -> match.groupValues[3].toIntOrNull() ?: return null
                    else -> 0
                }
            return Clock(hour, minute)
        }
        return null
    }

    /**
     * 显式小时按时段词换算成 24 小时制：`下午 3 点` 的 3 点补成 15 点，`晚上 9 点` 补成 21 点。
     * 0 点不补，避免 `晚上 0:30` 被算成 12:30；越界时分返回 null。
     */
    private fun timeOrNull(
        clock: Clock,
        period: LocalTime?,
    ): LocalTime? {
        val hour =
            if (clock.hour in 1..11 && period != null && period.hour >= 12) {
                clock.hour + 12
            } else {
                clock.hour
            }
        if (hour !in 0..23 || clock.minute !in 0..59) {
            return null
        }
        return LocalTime.of(hour, clock.minute)
    }

    private data class Clock(
        val hour: Int,
        val minute: Int,
    )
}
