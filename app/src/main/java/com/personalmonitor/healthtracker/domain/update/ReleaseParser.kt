package com.personalmonitor.healthtracker.domain.update

import org.json.JSONObject

/** GitHub Release 里本项目真正需要的那几个字段。 */
data class ReleaseInfo(
    val versionName: String,
    val versionCode: Int?,
    val sha256: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val notes: String,
)

sealed interface ReleaseParseResult {
    data class Success(
        val info: ReleaseInfo,
    ) : ReleaseParseResult

    data class Failure(
        val reason: String,
    ) : ReleaseParseResult
}

/**
 * 解析 GitHub `releases/latest` 的 JSON。
 *
 * 约定（发布流程必须遵守）：release body 里写 `versionCode N` 与 `SHA-256：<64 位十六进制>`，
 * assets 里放至少一个 `.apk`。缺少 SHA-256 时**拒绝**而不是跳过校验——没有摘要就无法
 * 证明下载到的是我们发布的包。
 */
object ReleaseParser {
    private val VERSION_CODE_PATTERN =
        Regex("""\bversionCode\b\s*[:：=]?\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val LABELED_SHA_PATTERN =
        Regex("""(?i)SHA-?\s*256\s*[:：=]?\s*`?([0-9a-f]{64})`?""")
    private val BARE_SHA_PATTERN = Regex("""\b[0-9a-fA-F]{64}\b""")

    fun parse(json: String): ReleaseParseResult {
        if (json.isBlank()) return ReleaseParseResult.Failure("发布信息为空")
        val root =
            runCatching { JSONObject(json) }.getOrNull()
                ?: return ReleaseParseResult.Failure("发布信息不是有效 JSON")
        if (root.has("message") && !root.has("tag_name")) {
            return ReleaseParseResult.Failure("GitHub 返回错误：" + root.optString("message"))
        }
        val tag = root.optString("tag_name").trim()
        if (tag.isEmpty()) return ReleaseParseResult.Failure("发布信息缺少 tag_name")
        val versionName = normalizeVersionName(tag)
        if (UpdateVersion.parseVersionName(versionName) == null) {
            return ReleaseParseResult.Failure("发布版本号无法识别：$tag")
        }
        val body = root.optString("body")
        val sha256 =
            extractSha256(body)
                ?: return ReleaseParseResult.Failure("发布说明缺少 SHA-256")
        val asset =
            findApkAsset(root)
                ?: return ReleaseParseResult.Failure("发布里没有 APK 安装包")
        val downloadUrl = asset.optString("browser_download_url").trim()
        if (!downloadUrl.startsWith("https://")) {
            return ReleaseParseResult.Failure("下载地址不是 HTTPS")
        }
        return ReleaseParseResult.Success(
            ReleaseInfo(
                versionName = versionName,
                versionCode = extractVersionCode(body),
                sha256 = sha256,
                downloadUrl = downloadUrl,
                sizeBytes = asset.optLong("size", 0L).coerceAtLeast(0L),
                notes = body.take(MAX_NOTES_CHARS),
            ),
        )
    }

    /** release body 里的 `versionCode 20`；没写就返回 null，调用方退回语义化比较。 */
    fun extractVersionCode(body: String?): Int? =
        VERSION_CODE_PATTERN
            .find(body.orEmpty())
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()

    /**
     * 优先取 `SHA-256` 标签后的摘要；没有标签时，只有正文里恰好出现一个 64 位
     * 十六进制串才认为它是摘要（多个候选时无法判断哪个才是，宁可拒绝）。
     */
    fun extractSha256(body: String?): String? {
        val text = body.orEmpty()
        val labeled = LABELED_SHA_PATTERN.find(text)?.groupValues?.get(1)
        if (labeled != null) return labeled.lowercase()
        val bare =
            BARE_SHA_PATTERN
                .findAll(text)
                .map { it.value.lowercase() }
                .distinct()
                .toList()
        return if (bare.size == 1) bare.first() else null
    }

    fun normalizeVersionName(tag: String): String {
        val trimmed = tag.trim()
        return if (trimmed.startsWith("v") || trimmed.startsWith("V")) trimmed.substring(1) else trimmed
    }

    private fun findApkAsset(root: JSONObject): JSONObject? {
        val assets = root.optJSONArray("assets") ?: return null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            if (asset.optString("name").endsWith(".apk", ignoreCase = true)) return asset
        }
        return null
    }

    private const val MAX_NOTES_CHARS = 4_000
}

/**
 * [ReleaseInfo] 与 SharedPreferences 之间的 JSON 编解码。
 *
 * 只保存检查结果，不保存任何设备信息；下载前仍会重新校验 SHA-256 与签名。
 */
object ReleaseInfoCodec {
    fun encode(info: ReleaseInfo): String =
        JSONObject()
            .put("versionName", info.versionName)
            .put("versionCode", info.versionCode ?: JSONObject.NULL)
            .put("sha256", info.sha256)
            .put("downloadUrl", info.downloadUrl)
            .put("sizeBytes", info.sizeBytes)
            .put("notes", info.notes)
            .toString()

    fun decode(text: String?): ReleaseInfo? {
        if (text.isNullOrBlank()) return null
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val versionName = root.optString("versionName").trim()
        val sha256 = root.optString("sha256").trim()
        val downloadUrl = root.optString("downloadUrl").trim()
        if (versionName.isEmpty() || !UpdateIntegrity.isSha256Hex(sha256)) return null
        if (!downloadUrl.startsWith("https://")) return null
        val versionCode = if (root.isNull("versionCode")) null else root.optInt("versionCode").takeIf { it > 0 }
        return ReleaseInfo(
            versionName = versionName,
            versionCode = versionCode,
            sha256 = sha256.lowercase(),
            downloadUrl = downloadUrl,
            sizeBytes = root.optLong("sizeBytes", 0L).coerceAtLeast(0L),
            notes = root.optString("notes"),
        )
    }
}
