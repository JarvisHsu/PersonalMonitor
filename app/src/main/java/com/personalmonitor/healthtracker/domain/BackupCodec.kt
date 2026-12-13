package com.personalmonitor.healthtracker.domain

import com.personalmonitor.healthtracker.data.ProfileEntity
import com.personalmonitor.healthtracker.data.VitalsRecordEntity
import org.json.JSONArray
import org.json.JSONObject

object BackupCodec {
    const val VERSION = 1

    fun encode(
        profile: ProfileEntity?,
        records: List<VitalsRecordEntity>,
        now: Long = System.currentTimeMillis(),
    ): String {
        val root = JSONObject()
        root.put("app", "personal-monitor")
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
            record.weightKg?.let { item.put("weightKg", it) }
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
        val version = root.optInt("version", 0)
        if (version <= 0) {
            return BackupResult.Failure("备份文件缺少版本信息，可能不是本应用导出的")
        }
        if (version > VERSION) {
            return BackupResult.Failure("备份文件版本（v$version）高于当前应用支持的版本（v$VERSION），请先升级应用")
        }
        val profileJson = root.optJSONObject("profile")
        val profile =
            if (profileJson != null) {
                val name = profileJson.optString("name")
                val heightCm = profileJson.optDouble("heightCm", 0.0)
                if (name.isBlank() || heightCm <= 0.0) {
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
            val periodTag = item.optString("periodTag")
            records.add(
                VitalsRecordEntity(
                    measuredAt = measuredAt,
                    systolic = item.optIntOrNull("systolic"),
                    diastolic = item.optIntOrNull("diastolic"),
                    pulse = item.optIntOrNull("pulse"),
                    weightKg = item.optDoubleOrNull("weightKg"),
                    createdAt = item.optLong("createdAt", measuredAt),
                    periodTag = periodTag.takeIf { it.isNotBlank() },
                ),
            )
        }
        return BackupResult.Success(BackupPayload(profile, records, root.optLong("exportedAt", 0L)))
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

    private fun JSONObject.optIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return optInt(key)
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return optDouble(key)
    }
}

data class BackupPayload(
    val profile: ProfileEntity?,
    val records: List<VitalsRecordEntity>,
    val exportedAt: Long,
)

sealed interface BackupResult {
    data class Success(
        val payload: BackupPayload,
    ) : BackupResult

    data class Failure(
        val message: String,
    ) : BackupResult
}
