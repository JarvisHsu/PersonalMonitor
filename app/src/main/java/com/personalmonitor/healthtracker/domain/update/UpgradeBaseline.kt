package com.personalmonitor.healthtracker.domain.update

import com.personalmonitor.healthtracker.domain.TimeUtils
import org.json.JSONObject

/**
 * 升级前的数据基线：条数、历史区间端点、各指标非空计数。
 *
 * 只用于「升级后是否丢数据」的对比，不包含任何具体读数，落在 SharedPreferences。
 */
data class DataBaseline(
    val recordCount: Int,
    val earliestMeasuredAt: Long?,
    val latestMeasuredAt: Long?,
    val systolicCount: Int,
    val diastolicCount: Int,
    val pulseCount: Int,
    val weightCount: Int,
    val capturedAt: Long = 0L,
    val appVersionName: String = "",
    val appVersionCode: Int = 0,
)

enum class BaselineIssue {
    RECORD_COUNT_DECREASED,
    TIME_RANGE_CHANGED,
    METRIC_COUNT_DECREASED,
}

sealed interface BaselineCheck {
    data object Healthy : BaselineCheck

    data class Anomaly(
        val issues: List<BaselineIssue>,
    ) : BaselineCheck
}

/**
 * 升级后数据校验：条数不得减少，历史区间端点不得变化，各指标非空计数不得减少。
 *
 * 纯函数；[compare] 只回答「有没有问题」，文案由 [describe] 生成，便于测试与复用。
 */
object UpgradeBaselineCheck {
    const val ANOMALY_MESSAGE: String = "升级后数据校验异常，可恢复升级前备份"

    fun compare(
        baseline: DataBaseline,
        current: DataBaseline,
    ): BaselineCheck {
        // 升级前就没有记录：没有可丢的数据，不要用一条空基线吓用户。
        if (baseline.recordCount == 0) return BaselineCheck.Healthy
        val issues = mutableListOf<BaselineIssue>()
        if (current.recordCount < baseline.recordCount) {
            issues.add(BaselineIssue.RECORD_COUNT_DECREASED)
        }
        if (current.earliestMeasuredAt != baseline.earliestMeasuredAt ||
            current.latestMeasuredAt != baseline.latestMeasuredAt
        ) {
            issues.add(BaselineIssue.TIME_RANGE_CHANGED)
        }
        if (current.systolicCount < baseline.systolicCount ||
            current.diastolicCount < baseline.diastolicCount ||
            current.pulseCount < baseline.pulseCount ||
            current.weightCount < baseline.weightCount
        ) {
            issues.add(BaselineIssue.METRIC_COUNT_DECREASED)
        }
        return if (issues.isEmpty()) BaselineCheck.Healthy else BaselineCheck.Anomaly(issues)
    }

    fun describe(
        baseline: DataBaseline,
        current: DataBaseline,
        issues: List<BaselineIssue>,
    ): String {
        val lines = mutableListOf<String>()
        if (issues.contains(BaselineIssue.RECORD_COUNT_DECREASED)) {
            lines.add("记录条数：升级前 ${baseline.recordCount} 条，现在 ${current.recordCount} 条")
        }
        if (issues.contains(BaselineIssue.TIME_RANGE_CHANGED)) {
            lines.add("历史区间：${rangeText(baseline)} → ${rangeText(current)}")
        }
        if (issues.contains(BaselineIssue.METRIC_COUNT_DECREASED)) {
            lines.add("指标非空条数：${metricText(baseline)} → ${metricText(current)}")
        }
        return lines.joinToString("\n")
    }

    private fun rangeText(baseline: DataBaseline): String {
        val earliest = baseline.earliestMeasuredAt ?: return "无记录"
        val latest = baseline.latestMeasuredAt ?: earliest
        return TimeUtils.formatDate(earliest) + " ~ " + TimeUtils.formatDate(latest)
    }

    private fun metricText(baseline: DataBaseline): String =
        "血压 ${baseline.systolicCount}·${baseline.diastolicCount} / 脉搏 ${baseline.pulseCount} / 体重 ${baseline.weightCount}"
}

/** [DataBaseline] 的 SharedPreferences 持久化格式（org.json，可直接单测）。 */
object BaselineCodec {
    fun encode(baseline: DataBaseline): String =
        JSONObject()
            .put("recordCount", baseline.recordCount)
            .put("earliestMeasuredAt", baseline.earliestMeasuredAt ?: JSONObject.NULL)
            .put("latestMeasuredAt", baseline.latestMeasuredAt ?: JSONObject.NULL)
            .put("systolicCount", baseline.systolicCount)
            .put("diastolicCount", baseline.diastolicCount)
            .put("pulseCount", baseline.pulseCount)
            .put("weightCount", baseline.weightCount)
            .put("capturedAt", baseline.capturedAt)
            .put("appVersionName", baseline.appVersionName)
            .put("appVersionCode", baseline.appVersionCode)
            .toString()

    fun decode(text: String?): DataBaseline? {
        if (text.isNullOrBlank()) return null
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (!root.has("recordCount")) return null
        return DataBaseline(
            recordCount = root.optInt("recordCount", 0).coerceAtLeast(0),
            earliestMeasuredAt = root.optionalLong("earliestMeasuredAt"),
            latestMeasuredAt = root.optionalLong("latestMeasuredAt"),
            systolicCount = root.optInt("systolicCount", 0).coerceAtLeast(0),
            diastolicCount = root.optInt("diastolicCount", 0).coerceAtLeast(0),
            pulseCount = root.optInt("pulseCount", 0).coerceAtLeast(0),
            weightCount = root.optInt("weightCount", 0).coerceAtLeast(0),
            capturedAt = root.optLong("capturedAt", 0L),
            appVersionName = root.optString("appVersionName"),
            appVersionCode = root.optInt("appVersionCode", 0),
        )
    }

    private fun JSONObject.optionalLong(key: String): Long? = if (has(key) && !isNull(key)) optLong(key) else null
}
