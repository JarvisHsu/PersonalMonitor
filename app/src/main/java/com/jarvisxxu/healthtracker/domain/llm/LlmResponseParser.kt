package com.jarvisxxu.healthtracker.domain.llm

import com.jarvisxxu.healthtracker.domain.TimeUtils
import com.jarvisxxu.healthtracker.domain.VitalsValidator
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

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

    private val TIME_KEYS = listOf("datetime", "measuredAt", "measured_at", "time", "date", "时间", "日期")

    private val DATE_TIME_FORMATS =
        listOf(
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy/MM/dd HH:mm",
            "yyyy.MM.dd HH:mm",
            "yyyy-MM-dd",
            "yyyy/MM/dd",
            "yyyy.MM.dd",
            "yyyyMMdd",
        )

    private val CHINESE_DATE =
        Regex(
            "(?:(\\d{4})\\s*年)?\\s*(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]?\\s*(?:(\\d{1,2})\\s*[:：点时]\\s*(\\d{1,2})?\\s*分?)?",
        )

    private val SHORT_DATE =
        Regex(
            "(\\d{1,2})\\s*[-/]\\s*(\\d{1,2})\\s*(?:(\\d{1,2})\\s*[:：]\\s*(\\d{1,2}))?",
        )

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
        var rawTime: String? = null
        for (key in TIME_KEYS) {
            if (item.has(key) && !item.isNull(key)) {
                val value = item.optString(key)
                if (value.isNotBlank()) {
                    rawTime = value
                    break
                }
            }
        }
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
                rawTime.isNullOrBlank() -> "缺少日期时间"
                measuredAt == null -> "日期时间无法识别：$rawTime"
                else ->
                    when (val result = VitalsValidator.validate(systolic, diastolic, pulse, weightKg)) {
                        is VitalsValidator.Result.Error -> result.message
                        is VitalsValidator.Result.Ok -> null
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
            runCatching { LocalDateTime.parse(text, DateTimeFormatter.ofPattern(pattern)) }.getOrNull()?.let {
                return TimeUtils.toEpochMillis(it)
            }
            runCatching { LocalDate.parse(text, DateTimeFormatter.ofPattern(pattern)) }.getOrNull()?.let { date ->
                return TimeUtils.toEpochMillis(LocalDateTime.of(date, LocalTime.of(current.hour, current.minute)))
            }
        }
        val chinese = CHINESE_DATE.find(text)
        if (chinese != null) {
            val (yearText, monthText, dayText, hourText, minuteText) = chinese.destructured
            val year = yearText.toIntOrNull() ?: current.year
            val month = monthText.toIntOrNull()
            val day = dayText.toIntOrNull()
            if (month != null && day != null && month in 1..12 && day in 1..31) {
                val hour = hourText.toIntOrNull() ?: current.hour
                val minute = minuteText.toIntOrNull() ?: current.minute
                return runCatching {
                    TimeUtils.toEpochMillis(
                        LocalDateTime.of(year, month, day, hour.coerceIn(0, 23), minute.coerceIn(0, 59)),
                    )
                }.getOrNull()
            }
        }
        val short = SHORT_DATE.find(text)
        if (short != null) {
            val (monthText, dayText, hourText, minuteText) = short.destructured
            val month = monthText.toIntOrNull()
            val day = dayText.toIntOrNull()
            if (month != null && day != null && month in 1..12 && day in 1..31) {
                val hour = hourText.toIntOrNull() ?: current.hour
                val minute = minuteText.toIntOrNull() ?: current.minute
                return runCatching {
                    TimeUtils.toEpochMillis(
                        LocalDateTime.of(
                            current.year,
                            month,
                            day,
                            hour.coerceIn(0, 23),
                            minute.coerceIn(0, 59),
                        ),
                    )
                }.getOrNull()
            }
        }
        return null
    }
}
