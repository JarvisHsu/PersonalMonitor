package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.json.JSONArray
import org.json.JSONObject

object BackupCodec {
    const val VERSION = 1
    const val APP_ID = "personal-monitor"

    fun encode(
        profile: ProfileEntity?,
        records: List<VitalsRecordEntity>,
        now: Long = System.currentTimeMillis(),
    ): String {
        val root = JSONObject()
        root.put("app", APP_ID)
        root.put("version", VERSION)
        root.put("exportedAt", now)
        if (profile != null) {
            root.put(
                "profile",
                JSONObject().put("name", profile.name).put("heightCm", profile.heightCm),
            )
        }
        val array = JSONArray()
        for (record in records.sortedBy { it.measuredAt }) {
            val item = JSONObject()
            item.put("measuredAt", record.measuredAt)
            item.put("createdAt", record.createdAt)
            record.systolic?.let { item.put("systolic", it) }
            record.diastolic?.let { item.put("diastolic", it) }
            record.pulse?.let { item.put("pulse", it) }
            // JSON 不允许 NaN / Infinity，一条脏体重会让整个导出抛异常；非有限值按缺失处理
            record.weightKg?.takeIf { it.isFinite() }?.let { item.put("weightKg", it) }
            record.periodTag?.let { item.put("periodTag", it) }
            array.put(item)
        }
        root.put("records", array)
        return root.toString(2)
    }

    fun decode(text: String): BackupResult {
        if (text.isBlank()) {
            return BackupResult.Failure("备份文件内容为空")
        }
        val root =
            runCatching { JSONObject(text) }.getOrNull()
                ?: return BackupResult.Failure("文件不是有效的备份格式")
        if (root.optString("app") != APP_ID) {
            return BackupResult.Failure("这不是本应用导出的备份文件")
        }
        val version = root.optInt("version", 0)
        if (version <= 0) {
            return BackupResult.Failure("备份文件缺少版本信息，可能不是本应用导出的")
        }
        if (version > VERSION) {
            return BackupResult.Failure("备份文件版本（v$version）高于当前应用支持的版本（v$VERSION），请先升级应用")
        }
        var profileDropped = false
        val profileJson = root.optJSONObject("profile")
        val profile =
            if (profileJson != null) {
                val name = profileJson.optString("name")
                val heightCm = profileJson.optDouble("heightCm", 0.0)
                if (name.isBlank() || !heightCm.isFinite() || heightCm <= 0.0) {
                    profileDropped = true
                    null
                } else {
                    ProfileEntity(name = name, heightCm = heightCm)
                }
            } else {
                null
            }
        val recordsJson =
            root.optJSONArray("records")
                ?: return BackupResult.Failure("备份文件里没有记录列表")
        val records = ArrayList<VitalsRecordEntity>()
        for (i in 0 until recordsJson.length()) {
            val item = recordsJson.optJSONObject(i) ?: continue
            val measuredAt = item.optLong("measuredAt", 0L)
            if (measuredAt <= 0L) continue
            val record =
                VitalsRecordEntity(
                    measuredAt = measuredAt,
                    systolic =
                        item.validInt(
                            "systolic",
                            VitalsValidator.SYSTOLIC_MIN,
                            VitalsValidator.SYSTOLIC_MAX,
                        ),
                    diastolic =
                        item.validInt(
                            "diastolic",
                            VitalsValidator.DIASTOLIC_MIN,
                            VitalsValidator.DIASTOLIC_MAX,
                        ),
                    pulse =
                        item.validInt(
                            "pulse",
                            VitalsValidator.PULSE_MIN,
                            VitalsValidator.PULSE_MAX,
                        ),
                    weightKg =
                        item.validDouble(
                            "weightKg",
                            VitalsValidator.WEIGHT_MIN,
                            VitalsValidator.WEIGHT_MAX,
                        ),
                    createdAt = item.optLong("createdAt", measuredAt),
                    periodTag = item.optString("periodTag").takeIf { it.isNotBlank() },
                )
            // 没有任何指标的记录（只有测量时间/时段标签）不进列表，也不参与聚合
            if (!record.hasAnyValue()) continue
            records.add(record)
        }
        return BackupResult.Success(
            BackupPayload(
                profile = profile,
                records = records,
                exportedAt = root.optLong("exportedAt", 0L),
                profileDropped = profileDropped,
            ),
        )
    }

    fun merge(
        existing: List<VitalsRecordEntity>,
        incoming: List<VitalsRecordEntity>,
    ): MergeResult {
        val result = RecordDeduplicator.dedupe(existing, incoming)
        return MergeResult(result.unique, result.duplicatesSkipped)
    }

    fun identityKey(record: VitalsRecordEntity): String = RecordDeduplicator.identityKey(record)

    data class MergeResult(
        val added: List<VitalsRecordEntity>,
        val skipped: Int,
    )

    fun defaultFileName(now: Long = System.currentTimeMillis()): String =
        "血压体重记录备份_" + TimeUtils.formatDate(now).replace("-", "") + ".json"

    /** 只收数字类型且在合法量程内的整数；字符串 / 越界 / 小数一律按缺失处理。 */
    private fun JSONObject.validInt(
        key: String,
        min: Int,
        max: Int,
    ): Int? {
        if (!has(key) || isNull(key)) return null
        val number = opt(key) as? Number ?: return null
        val value = number.toDouble()
        if (!value.isFinite() || value < min || value > max || value != Math.rint(value)) return null
        return value.toInt()
    }

    /** 只收数字类型且有限、在合法量程内的数值。 */
    private fun JSONObject.validDouble(
        key: String,
        min: Double,
        max: Double,
    ): Double? {
        if (!has(key) || isNull(key)) return null
        val number = opt(key) as? Number ?: return null
        val value = number.toDouble()
        return value.takeIf { it.isFinite() && it >= min && it <= max }
    }
}

data class BackupPayload(
    val profile: ProfileEntity?,
    val records: List<VitalsRecordEntity>,
    val exportedAt: Long,
    /** 备份里有 profile 字段但内容无效（姓名空白 / 身高非法）时为 true，界面据此提示「档案未恢复」。 */
    val profileDropped: Boolean = false,
)

sealed interface BackupResult {
    data class Success(
        val payload: BackupPayload,
    ) : BackupResult

    data class Failure(
        val message: String,
    ) : BackupResult
}
